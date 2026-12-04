#!/usr/bin/env python3
"""核对状态任务实现、完整测试集合、接口增量和旧类文件身份。"""

import argparse
import hashlib
import json
from pathlib import Path
import struct
import subprocess
import xml.etree.ElementTree as ElementTree
import zipfile


BASELINE = "29d49fc03a790bdebf1431bcbe57cccb7c1406bf"
NEW_PACKAGE = "dawn/src/main/java/com/lzq/dawn/page/"
EXPECTED_CONSUMERS = {
    "com.lzq.dusk.statetask.StateTaskLegacyBehaviorTest": 11,
    "com.lzq.dusk.statetask.StateTaskScenariosPageTest": 4,
    "com.lzq.dusk.statetask.ManagedScenariosTest": 11,
    "com.lzq.dusk.statetask.ManagedScenariosPageTest": 5,
    "com.lzq.dusk.statetask.CachedBannersIntegrationTest": 10,
}
EXPECTED_DEVICE_TESTS = {
    "com.lzq.dusk.statetask.StateTaskEmulatorTest": 9,
    "com.lzq.dusk.statetask.CachedBannersDeviceTest": 3,
}


def require(condition, message):
    """缺失证据或断言不成立时立即失败。"""
    if not condition:
        raise AssertionError(message)


def sha(path):
    """计算文件内容摘要。"""
    return hashlib.sha256(path.read_bytes()).hexdigest()


def suites(directory):
    """读取非空真实结果，不接受失败、错误、跳过或空测试集合。"""
    paths = sorted(directory.glob("TEST-*.xml"))
    require(bool(paths), "没有原始测试结果：" + str(directory))
    result = {}
    for path in paths:
        suite = ElementTree.parse(path).getroot()
        for key in ("failures", "errors", "skipped"):
            require(int(suite.attrib.get(key, 0)) == 0, "测试未全部通过：" + str(path))
        count = int(suite.attrib["tests"])
        require(count > 0 and count == len(suite.findall("testcase")), "空集合或计数不符：" + str(path))
        result[suite.attrib["name"]] = {"tests": count, "xml": str(path), "sha256": sha(path)}
    return result


def device_suites(directory):
    """读取设备原始报告，逐项检查断言结果并拒绝重复执行充数。"""
    paths = sorted(directory.rglob("TEST-*.xml"))
    require(bool(paths), "没有设备原始测试结果：" + str(directory))
    counts = {}
    names = set()
    reports = {}
    for path in paths:
        suite = ElementTree.parse(path).getroot()
        for node in (item for item in suite.iter() if item.tag in ("testsuite", "testsuites")):
            for key in ("failures", "errors", "skipped"):
                require(int(node.attrib.get(key, 0)) == 0, "设备测试未全部通过：" + str(path))
        cases = list(suite.iter("testcase"))
        require(bool(cases), "设备测试集合为空：" + str(path))
        require(int(suite.attrib["tests"]) == len(cases), "设备报告计数不符：" + str(path))
        devices = {item.attrib.get("value") for item in suite.iter("property")
                   if item.attrib.get("name") == "device"}
        require(devices == {"emulator-5556"}, "设备报告来自其他设备：" + str(devices))
        for case in cases:
            require(not any(case.find(tag) is not None for tag in ("failure", "error", "skipped")),
                    "设备用例未通过：" + str(path))
            name = (case.attrib["classname"], case.attrib["name"])
            require(name not in names, "重复设备用例：" + str(name))
            names.add(name)
            counts[name[0]] = counts.get(name[0], 0) + 1
        reports[str(path)] = {"tests": len(cases), "sha256": sha(path)}
    require(counts == EXPECTED_DEVICE_TESTS, "设备测试集合不符：" + str(counts))
    return {"classes": counts, "reports": reports, "tests": sum(counts.values()),
            "cases": [".".join(name) for name in sorted(names)]}


def main():
    """检查最终源文件与归档身份后生成机器可读证据。"""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--framework-report", type=Path, required=True)
    parser.add_argument("--consumer-report", type=Path, required=True)
    parser.add_argument("--baseline-report", type=Path, required=True)
    parser.add_argument("--device-report", type=Path, required=True)
    parser.add_argument("--device-screenshots", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    root = Path(__file__).resolve().parent.parent

    def git(*arguments):
        return subprocess.check_output(["git", *arguments], cwd=root, text=True)

    require(git("rev-parse", "HEAD").strip() == BASELINE, "实现期间基线发生变化")
    require(not git("diff", "--name-only", BASELINE, "--", "dawn/src/main").strip(), "旧生产源码被改动")
    require(not git("diff", "--name-only", BASELINE, "--", "dawn/src/test").strip(), "既有框架测试被改动")
    new_sources = git("ls-files", "--others", "--exclude-standard", "--", "dawn/src/main").splitlines()
    require(all(path.startswith(NEW_PACKAGE) for path in new_sources), "新增框架文件越出可选入口包")
    protected = ["gradle.properties", "gradle", "buildSrc", "build.gradle.kts", "settings.gradle.kts",
                 "gradlew", "gradlew.local", "scripts/wbuild.py", "scripts/Invoke-Wbuild.ps1"]
    require(not git("diff", "--name-only", BASELINE, "--", *protected).strip(), "版本、发布或转发配置被改动")
    require(not git("diff", "--cached", "--name-only").strip(), "存在未授权的暂存")
    subprocess.run(["git", "diff", "--check"], cwd=root, check=True, capture_output=True)

    library_files = sorted((root / NEW_PACKAGE).glob("*.kt"))
    library_tests = sorted((root / "dawn/src/test/java/com/lzq/dawn/page").glob("*Test.*"))
    consumer_files = sorted((root / "examples/modules/app/src/main/java/com/lzq/dusk/statetask").glob("*.kt"))
    consumer_tests = sorted((root / "examples/modules/app/src/test/java/com/lzq/dusk/statetask").glob("*Test.kt"))
    device_tests = sorted((root / "examples/modules/app/src/androidTest/java/com/lzq/dusk/statetask").glob("*Test.kt"))
    require(len(library_files) == 3 and len(library_tests) == 2, "核心入口或测试交付物不完整")
    require(len(consumer_files) == 9 and len(consumer_tests) == 5, "消费者场景或测试交付物不完整")
    require(len(device_tests) == 2, "设备测试交付物不完整")
    consumer_config = [root / "examples/modules/app/build.gradle", root / "examples/modules/app/src/main/AndroidManifest.xml"]
    frozen = json.loads((args.baseline_report / "source-manifest.json").read_text(encoding="utf-8"))["files"]
    frozen_names = ("ScenarioRepository.kt", "SearchScenario.kt", "RefreshScenario.kt", "ParallelScenario.kt",
                    "StateTaskScenariosActivity.kt", "StateTaskLegacyBehaviorTest.kt", "StateTaskScenariosPageTest.kt")
    for path in consumer_files + consumer_tests:
        if path.name in frozen_names:
            require(frozen.get(path.relative_to(root).as_posix()) == sha(path), "旧消费者对照被改动：" + path.name)
    identities = [(args.framework_report, library_files + library_tests),
                  (args.consumer_report, library_files + consumer_files + consumer_tests + consumer_config),
                  (args.device_report, library_files + consumer_files + device_tests + consumer_config)]
    for report, paths in identities:
        manifest = json.loads((report / "source-manifest.json").read_text(encoding="utf-8"))
        require("--no-daemon" in manifest["buildArguments"], "未禁用常驻构建进程")
        for path in paths:
            relative = path.relative_to(root).as_posix()
            require(manifest["files"].get(relative) == sha(path), "实际执行后源码发生变化：" + relative)

    framework = suites(args.framework_report / "dawn/build/test-results/testDebugUnitTest")
    require(framework.get("com.lzq.dawn.page.PageControllerTest", {}).get("tests") == 38, "核心行为测试不完整")
    require(framework.get("com.lzq.dawn.page.PageControllerJavaTest", {}).get("tests") == 1, "缺少真实跨语言测试")
    for name in ("com.lzq.dawn.mvi.view.v.BaseMviViewModelTest", "com.lzq.dawn.mvvm.vm.MvvmCancellationTest",
                 "com.lzq.dawn.lifecycle.PageLifecycleTest"):
        require(name in framework, "缺少旧模型回归：" + name)
    consumers = suites(args.consumer_report / "examples/modules/app/build/test-results/testDebugUnitTest")
    require({name: value["tests"] for name, value in consumers.items()} == EXPECTED_CONSUMERS, "消费者测试集合不符")
    device = device_suites(args.device_report / "examples/modules/app/build/outputs/androidTest-results/connected")
    device_manifest = json.loads((args.device_report / "source-manifest.json").read_text(encoding="utf-8"))
    require(":examples:modules:app:connectedDebugAndroidTest" in device_manifest["buildArguments"],
            "设备报告未记录实际仪器测试任务")
    require("-Pandroid.injected.device.serial=emulator-5556" in device_manifest["buildArguments"],
            "设备执行未限定本轮模拟器")
    require("-PstateTaskSandbox=true" in device_manifest["buildArguments"], "设备验证未启用隔离包")

    api = args.framework_report / "dawn/build/abi/generated/dawn.api"
    golden = root / "dawn/api/dawn.api"
    require(api.read_bytes() == golden.read_bytes(), "接口基线不等于本轮实际生成结果")
    old_api = git("show", BASELINE + ":dawn/api/dawn.api")
    new_api = golden.read_text(encoding="utf-8")
    require(all(block in new_api for block in old_api.split("\n\n") if block.strip()), "旧接口块被删除或修改")
    headers = lambda text: {line for line in text.splitlines() if line.startswith("public ") and line.endswith("{")}
    added = sorted(headers(new_api) - headers(old_api))
    require(len(added) == 10 and all("com/lzq/dawn/page/" in line for line in added), "新增接口类型超出契约")

    before_path = args.baseline_report / "dawn/build/abi/dawn-classes.jar"
    after_path = args.framework_report / "dawn/build/abi/dawn-classes.jar"
    with zipfile.ZipFile(before_path) as before, zipfile.ZipFile(after_path) as after:
        old_classes = [name for name in before.namelist() if name.endswith(".class")]
        require(bool(old_classes), "旧类文件集合为空")
        require(all(name in after.namelist() and before.read(name) == after.read(name) for name in old_classes),
                "旧类文件缺失或字节发生变化")
    apks = sorted((args.consumer_report / "examples/modules/app/build/outputs/apk/debug").glob("*.apk"))
    require(len(apks) == 1 and apks[0].stat().st_size > 0, "缺少实际安装包")
    test_apks = sorted((args.device_report / "examples/modules/app/build/outputs/apk/androidTest/debug").glob("*.apk"))
    require(len(test_apks) == 1 and test_apks[0].stat().st_size > 0, "缺少实际设备测试包")
    identity_path = args.device_screenshots.parent / "final-execution-identity.json"
    identity = json.loads(identity_path.read_text(encoding="utf-8-sig"))
    require(identity["snapshot"] == args.device_report.name and identity["serial"] == "emulator-5556",
            "截图执行快照或设备不符")
    require(identity["android"] == "14" and identity["abi"] == "x86_64", "设备环境记录不符")
    require(identity["mainApkSha256"].lower() == sha(apks[0]) and
            identity["testApkSha256"].lower() == sha(test_apks[0]), "截图安装包不是最终构建产物")
    expected_images = {"managed-search-b", "managed-refresh", "managed-parallel", "managed-left-cancelled",
                       "managed-region-error", "managed-recreated", "legacy-search-overwritten",
                       "legacy-duplicate-refresh", "legacy-loading-ended-early"}
    images = sorted(args.device_screenshots.glob("*.png"))
    require({path.stem for path in images} == expected_images, "设备截图集合不完整")
    image_evidence = {}
    for path in images:
        data = path.read_bytes()
        require(data.startswith(b"\x89PNG\r\n\x1a\n") and len(data) > 24, "截图不是有效图片：" + str(path))
        width, height = struct.unpack(">II", data[16:24])
        require(width > 0 and height > 0, "截图尺寸为空：" + str(path))
        image_evidence[str(path)] = {"sha256": sha(path), "width": width, "height": height}
    docs = [root / ("docs/" + name) for name in (
        "state-task-semantics.zh-CN.md", "state-effect-task-strategy-design.zh-CN.md",
        "state-task-1.3-prework-verification.zh-CN.md", "state-task-1.3-implementation.zh-CN.md",
        "state-task-1.3-implementation-verification.zh-CN.md",
    )]
    require(all(path.is_file() and path.stat().st_size > 0 for path in docs), "交付文档不完整")
    files = library_files + library_tests + consumer_files + consumer_tests + device_tests + consumer_config + docs + [Path(__file__).resolve()]
    result = {"passed": True, "baseline": BASELINE, "framework": framework, "consumers": consumers,
              "device": device,
              "deviceIdentity": identity,
              "deviceScreenshots": image_evidence,
              "totalTests": sum(item["tests"] for item in list(framework.values()) + list(consumers.values())) + device["tests"],
              "addedTypes": added, "unchangedOldClassFiles": len(old_classes),
              "artifacts": {str(path): sha(path) for path in apks + test_apks + [api, after_path]},
              "files": {path.relative_to(root).as_posix(): sha(path) for path in files},
              "independentReviewCompleted": False, "oldConsumerWithoutRecompileRun": False}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"passed": True, "totalTests": result["totalTests"], "addedTypes": len(added),
                      "deviceTests": device["tests"],
                      "unchangedOldClassFiles": len(old_classes), "output": str(args.output)}, ensure_ascii=False))


if __name__ == "__main__":
    main()
