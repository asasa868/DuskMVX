#!/usr/bin/env python3
"""核对状态任务前置交付物、真实测试结果和框架零改动边界。"""

import argparse
import hashlib
import json
from pathlib import Path
import subprocess
import xml.etree.ElementTree as ElementTree


BASELINE = "29d49fc03a790bdebf1431bcbe57cccb7c1406bf"
CASE_PACKAGE = "com.lzq.dusk.statetask."
SCENARIO_ROOT = "examples/modules/app/src/main/java/com/lzq/dusk/statetask/"
TEST_ROOT = "examples/modules/app/src/test/java/com/lzq/dusk/statetask/"
CODE_FILES = [
    "examples/modules/app/build.gradle",
    "examples/modules/app/src/main/AndroidManifest.xml",
    *[SCENARIO_ROOT + name + ".kt" for name in (
        "ScenarioRepository", "SearchScenario", "RefreshScenario", "ParallelScenario", "StateTaskScenariosActivity",
    )],
    *[TEST_ROOT + name + ".kt" for name in ("StateTaskLegacyBehaviorTest", "StateTaskScenariosPageTest")],
]
DOC_FILES = [
    "docs/state-task-semantics.zh-CN.md",
    "docs/state-effect-task-strategy-design.zh-CN.md",
    "docs/state-task-1.3-prework-verification.zh-CN.md",
]
GAP_TESTS = {
    "searchSlowAOverwritesFastBWhileInputStillB",
    "refreshRepeatedClickStartsTwoRealCollections",
    "parallelFirstSuccessEndsGlobalLoadingWhileOtherRegionStillPending",
    "parallelRegionErrorIsBusinessOwnedAndGlobalErrorCanBeOverwritten",
    "parallelSourceCancellationIsNeutralButResetsGlobalLoadingWithSiblingRunning",
    "searchNewPageDoesNotReplayPreviouslyDisplayedResult",
    "searchControlsDisplayStaleAAfterFastB",
    "refreshControlsRenderSecondRealRequestAfterDoubleClick",
    "parallelControlsExposeEarlyGlobalSuccessAndNeutralSourceCancellation",
    "parallelErrorControlDisplaysOnlyRightRegionError",
}
REGRESSION_CLASSES = {
    "com.lzq.dawn.mvi.view.v.BaseMviViewModelTest",
    "com.lzq.dawn.mvvm.vm.MvvmCancellationTest",
    "com.lzq.dawn.lifecycle.PageLifecycleTest",
}


def check(condition, message):
    """条件不成立立即失败，不把缺失报告视为空集合通过。"""
    if not condition:
        raise AssertionError(message)


def digest(path):
    """计算证据文件的内容摘要。"""
    return hashlib.sha256(path.read_bytes()).hexdigest()


def read_tests(directory):
    """读取真实测试报告，并拒绝失败、错误或跳过的用例。"""
    files = sorted(directory.glob("TEST-*.xml"))
    check(bool(files), "缺少真实测试报告：" + str(directory))
    suites = {}
    for path in files:
        suite = ElementTree.parse(path).getroot()
        check(int(suite.attrib["tests"]) > 0, "测试集合为空：" + str(path))
        for key in ("failures", "errors", "skipped"):
            check(int(suite.attrib.get(key, "0")) == 0, "测试未全部通过：" + str(path))
        cases = suite.findall("testcase")
        check(len(cases) == int(suite.attrib["tests"]), "测试计数与报告不一致：" + str(path))
        suites[suite.attrib["name"]] = {
            "tests": len(cases),
            "names": [case.attrib["name"] for case in cases],
            "xml": str(path),
            "sha256": digest(path),
        }
    return suites


def main():
    """执行产物、源码身份、测试集合和兼容边界门禁。"""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--case-report", type=Path, required=True)
    parser.add_argument("--regression-report", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    root = Path(__file__).resolve().parent.parent
    for relative in CODE_FILES + DOC_FILES:
        path = root / relative
        check(path.is_file() and path.stat().st_size > 0, "交付物缺失：" + relative)

    protected = subprocess.check_output([
        "git", "status", "--porcelain", "--untracked-files=all", "--",
        "dawn", "gradle", "gradle.properties", "build.gradle.kts", "settings.gradle.kts",
        "gradlew", "gradlew.local", "scripts/wbuild.py", "scripts/Invoke-Wbuild.ps1",
    ], cwd=root, text=True)
    check(not protected.strip(), "框架或发布、转发配置被改动：" + protected)
    check(subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=root, text=True).strip() == BASELINE,
          "本轮基线已变化，需重新确认范围")
    subprocess.run(["git", "diff", "--cached", "--exit-code"], cwd=root, check=True, capture_output=True)
    subprocess.run(["git", "diff", "--check"], cwd=root, check=True, capture_output=True)

    manifest = json.loads((args.case_report / "source-manifest.json").read_text(encoding="utf-8"))
    for relative in CODE_FILES:
        check(manifest["files"].get(relative) == digest(root / relative), "实跑后源码发生变化：" + relative)
    check("--no-daemon" in manifest["buildArguments"], "案例构建未禁用常驻构建进程")
    regression_manifest = json.loads((args.regression_report / "source-manifest.json").read_text(encoding="utf-8"))
    check("--no-daemon" in regression_manifest["buildArguments"], "回归构建未禁用常驻构建进程")
    for relative, hash_value in regression_manifest["files"].items():
        if relative.startswith(("dawn/src/", "dawn/api/")):
            check((root / relative).is_file() and digest(root / relative) == hash_value,
                  "框架回归后源码发生变化：" + relative)

    cases = read_tests(args.case_report / "examples/modules/app/build/test-results/testDebugUnitTest")
    check(set(cases) == {CASE_PACKAGE + "StateTaskLegacyBehaviorTest", CASE_PACKAGE + "StateTaskScenariosPageTest"},
          "案例测试类不完整或混入其他集合")
    case_names = {name for suite in cases.values() for name in suite["names"]}
    check(GAP_TESTS <= case_names, "缺少具体缺口对照测试")
    check(sum(suite["tests"] for suite in cases.values()) == 15, "本轮案例测试数量不符合预期")
    regressions = read_tests(args.regression_report / "dawn/build/test-results/testDebugUnitTest")
    check(set(regressions) == REGRESSION_CLASSES, "旧模型回归测试类不完整")
    api = args.regression_report / "dawn/build/abi/generated/dawn.api"
    check(api.is_file(), "缺少本轮实际生成的公开接口快照")
    check(api.read_text(encoding="utf-8").replace("\r\n", "\n") ==
          (root / "dawn/api/dawn.api").read_text(encoding="utf-8").replace("\r\n", "\n"),
          "本轮生成的公开接口与基线不同")
    apk_files = sorted((args.case_report / "examples/modules/app/build/outputs/apk/debug").glob("*.apk"))
    check(bool(apk_files) and all(path.stat().st_size > 0 for path in apk_files), "缺少本轮主示例安装包")

    result = {
        "passed": True,
        "baseline": BASELINE,
        "caseTests": cases,
        "regressionTests": regressions,
        "gapTests": sorted(GAP_TESTS),
        "artifacts": {str(path): digest(path) for path in apk_files + [api]},
        "deliverables": {relative: digest(root / relative) for relative in CODE_FILES + DOC_FILES},
        "notRun": ["设备安装与截图", "全量框架和独立消费者回归", "新接口实现及其竞争测试", "数据库协作方案"],
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"passed": True, "caseTests": sum(suite["tests"] for suite in cases.values()),
                      "regressionTests": sum(suite["tests"] for suite in regressions.values()),
                      "output": str(args.output)}, ensure_ascii=False))


if __name__ == "__main__":
    main()
