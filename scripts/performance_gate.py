# @projectName DuskMVX
# @author Lzq
# @date Created by Lzq on 2026/12/15 00:04
# @version 2.6.0
# @description 核对双制品、示例包、冷启动首帧和匿名常驻内存预算。
"""从实际产物与两组原始采样计算预算，缺失证据时拒绝通过。"""

import argparse
import json
import math
import statistics
import xml.etree.ElementTree as ET
from io import BytesIO
from pathlib import Path
from zipfile import ZipFile


BENCHMARK = "com.example.duskmvx.wanandroid.benchmark.StartupBenchmark"
CASES = {"startupJitOnly", "startupWithBaselineProfile"}
LIMITS = json.loads(Path(__file__).with_name("performance_budget.json").read_text())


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
            # 公开面板签名保留。发布变体不得引用抓包界面或心跳调度代码。
            for entry, forbidden in {
                "telemetry/jank/DebugAlerts": (b"ScheduledExecutorService", b"android/os/Handler", b"dusk.main.stall"),
                "debug/panel/DuskDebugPanelKt": (b"com/lzq/dusk/debug/DuskDebug", b"androidx/compose/material3/"),
            }.items():
                code = jar.read("com/lzq/dusk/" + entry + ".class")
                if any(marker in code for marker in forbidden):
                    raise ValueError(f"发布制品包含调试实现 {entry}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--library-root", type=Path, default=Path("."))
    parser.add_argument("--example-root", type=Path, default=Path("."))
    parser.add_argument("--reports", type=Path)
    args = parser.parse_args()
    for module, key in (("dusk", "mainAarBytes"), ("dusk-ui", "uiAarBytes")):
        library(args.library_root / module / f"build/outputs/aar/{module}-release.aar", key)
    example = args.example_root / "examples/wanandroid"
    apk = example / "app/build/outputs/apk/release/app-release.apk"
    check("releaseApkBytes", apk.stat().st_size, LIMITS["releaseApkBytes"])
    with ZipFile(apk) as archive:
        if not archive.read("assets/dexopt/baseline.prof"):
            raise ValueError("Release APK 未打包 Baseline Profile")
    reports = args.reports or example / "benchmark/build/outputs"
    benchmark, = reports.rglob("*benchmarkData.json")
    junit, = reports.rglob("TEST-*.xml")
    startup(json.loads(benchmark.read_text(encoding="utf-8-sig")), ET.parse(junit).getroot())


if __name__ == "__main__":
    main()
