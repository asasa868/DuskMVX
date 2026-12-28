# @projectName DuskMVX
# @author Lzq
# @date Created by Lzq on 2026/12/15 00:04
# @version 2.6.0
# @description 核对双制品、示例包、冷启动首帧和匿名常驻内存预算。
"""从实际产物与两组原始采样计算预算，缺失证据时拒绝通过。"""

import argparse
import hashlib
import json
import math
import shutil
import statistics
import xml.etree.ElementTree as ET
from io import BytesIO
from pathlib import Path
from zipfile import ZipFile


BENCHMARK = "com.example.duskmvx.wanandroid.benchmark.StartupBenchmark"
CASES = {"startupJitOnly", "startupWithBaselineProfile"}
LIMITS = json.loads(Path(__file__).with_name("performance_budget.json").read_text())
EVIDENCE_FILES = ("benchmarkData.json", "TEST-startup.xml", "app-release.apk", "benchmark-target.apk")


def check(name, value, limit):
    print(f"{name} = {value} / {limit}")
    if not 0 < value <= limit:
        raise ValueError(f"{name} 超出预算或数据无效")


def samples(metrics, name):
    runs = metrics[name]["runs"]
    if len(runs) != 5 or not all(type(n) in (int, float) and math.isfinite(n) and n > 0 for n in runs):
        raise ValueError(f"{name} 必须包含五个有效样本")
    return runs


def startup(data, suite):
    cases = list(suite.iter("testcase"))
    if (len(cases) != len(CASES) or {case.get("name") for case in cases} != CASES
            or any(case.get("classname") != BENCHMARK for case in cases)
            or any(item.tag in ("failure", "error", "skipped") or
                   any(int(item.get(key, 0)) for key in ("failures", "errors", "skipped"))
                   for item in suite.iter())):
        raise ValueError("启动基准 JUnit 不完整或未通过")
    rows = data["benchmarks"]
    if len(rows) != len(CASES) or {row["name"] for row in rows} != CASES:
        raise ValueError("缺少基准组或存在重复组")
    for row in rows:
        if row["className"] != BENCHMARK:
            raise ValueError("基准类不匹配")
        name, metrics = row["name"], row["metrics"]
        check(name + ".medianMs", statistics.median(samples(metrics, "timeToInitialDisplayMs")), LIMITS[name])
        check(name + ".peakRssAnonKb", max(samples(metrics, "memoryRssAnonMaxKb")), LIMITS["peakRssAnonKb"])


def library(path, key):
    check(key, path.stat().st_size, LIMITS[key])
    with ZipFile(path) as aar, ZipFile(BytesIO(aar.read("classes.jar"))) as jar:
        if key == "mainAarBytes":
            runtime_stubs(jar)
            # 公开面板签名保留。发布变体不得引用抓包界面或心跳调度代码。
            for entry, forbidden in {
                "telemetry/jank/DebugAlerts": (b"ScheduledExecutorService", b"android/os/Handler", b"dusk.main.stall"),
                "debug/panel/DuskDebugPanelKt": (b"com/lzq/dusk/debug/DuskDebug", b"androidx/compose/material3/"),
            }.items():
                code = jar.read("com/lzq/dusk/" + entry + ".class")
                if any(marker in code for marker in forbidden):
                    raise ValueError(f"发布制品包含调试实现 {entry}")


def runtime_stubs(jar):
    """逐一校验新空入口，历史兼容壳继续由既有规则约束。"""
    root = "com/lzq/dusk/"
    required = ("debug/panel/DuskRuntimePanelKt.class", "storage/plugin/RuntimeLocalData.class")
    forbidden = (
        b"com/lzq/dusk/debug/DuskDebug", b"com/lzq/dusk/debug/plugin/DebugRuntime",
        b"com/lzq/dusk/debug/observe/", b"telemetry/jank/DebugPerformance",
        b"androidx/compose/material", b"androidx/compose/foundation/",
        b"androidx/compose/ui/node/", b"androidx/compose/ui/platform/",
        b"android/view/", b"android/app/", b"android/content/Context",
        b"java/io/", b"java/nio/file/", b"java/lang/Thread", b"java/util/concurrent/",
        b"kotlinx/coroutines/", b"android/os/Handler", b"android/os/StatFs",
        b"androidx/room/", b"androidx/datastore/", b"android/database/",
        b"okhttp3/", b"java/net/", b"java/lang/reflect/",
    )
    names = set(jar.namelist())
    if any(root + entry not in names for entry in required):
        raise ValueError("发布制品缺少运行观测空入口")
    for name in sorted(names):
        if not name.startswith(root) or not name.endswith(".class"):
            continue
        relative = name[len(root):]
        if relative.startswith(("debug/observe/", "telemetry/jank/RuntimePerformance",
                                "storage/plugin/RuntimeLocalDataSnapshot",
                                "storage/plugin/RuntimeDatabaseSnapshot",
                                "storage/plugin/RuntimeTableSnapshot",
                                "storage/plugin/RuntimeStore", "storage/plugin/LocalDataLoadState",
                                "storage/plugin/LocalDataFailure")):
            raise ValueError(f"发布制品包含真实观测类型 {relative}")
        if relative.startswith(("debug/panel/DuskRuntimePanelKt", "storage/plugin/RuntimeLocalData")):
            code = jar.read(name)
            if any(marker in code for marker in forbidden):
                raise ValueError(f"发布观测空入口引用运行能力 {relative}")


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def check_release_apk(apk):
    check("releaseApkBytes", apk.stat().st_size, LIMITS["releaseApkBytes"])
    with ZipFile(apk) as archive:
        if not archive.read("assets/dexopt/baseline.prof"):
            raise ValueError("Release APK 未打包 Baseline Profile")


def evidence_payload(root, commit, libraries):
    return {"schema": 1, "commit": commit,
            "libraries": {name: digest(path) for name, path in libraries.items()},
            "files": {name: digest(root / name) for name in EVIDENCE_FILES}}


def verify_evidence(root, commit, libraries):
    """重新运行原始报告预算，并核对归档前记录的 APK 和双库摘要。"""
    expected = evidence_payload(root, commit, libraries)
    if json.loads((root / "evidence.json").read_text(encoding="utf-8")) != expected:
        raise ValueError("性能证据的提交、候选 AAR 或原始文件摘要不匹配")
    for module, key in (("dusk", "mainAarBytes"), ("ui", "uiAarBytes")):
        library(libraries[module], key)
    check_release_apk(root / "app-release.apk")
    with ZipFile(root / "benchmark-target.apk") as archive:
        if not archive.read("AndroidManifest.xml") or not archive.read("classes.dex"):
            raise ValueError("被测 APK 缺少清单或代码")
    startup(json.loads((root / "benchmarkData.json").read_text(encoding="utf-8-sig")),
            ET.parse(root / "TEST-startup.xml").getroot())
    return expected


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--library-root", type=Path, default=Path("."))
    parser.add_argument("--example-root", type=Path, default=Path("."))
    parser.add_argument("--reports", type=Path)
    parser.add_argument("--record", type=Path)
    parser.add_argument("--commit")
    parser.add_argument("--benchmark-apk", type=Path)
    args = parser.parse_args()
    libraries = {name: args.library_root / module / f"build/outputs/aar/{module}-release.aar"
                 for name, module in (("dusk", "dusk"), ("ui", "dusk-ui"))}
    for module, key in (("dusk", "mainAarBytes"), ("ui", "uiAarBytes")):
        library(libraries[module], key)
    example = args.example_root / "examples/wanandroid"
    apk = example / "app/build/outputs/apk/release/app-release.apk"
    check_release_apk(apk)
    reports = args.reports or example / "benchmark/build/outputs"
    benchmark, = reports.rglob("*benchmarkData.json")
    junit, = reports.rglob("TEST-*.xml")
    startup(json.loads(benchmark.read_text(encoding="utf-8-sig")), ET.parse(junit).getroot())
    if args.record:
        if not args.commit or not args.benchmark_apk:
            parser.error("记录证据需要提交和被测 APK")
        args.record.mkdir(parents=True, exist_ok=False)
        for source, name in zip((benchmark, junit, apk, args.benchmark_apk), EVIDENCE_FILES):
            shutil.copyfile(source, args.record / name)
        summary = evidence_payload(args.record, args.commit, libraries)
        (args.record / "evidence.json").write_text(json.dumps(summary, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
