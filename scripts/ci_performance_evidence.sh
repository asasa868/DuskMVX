#!/usr/bin/env bash
# @projectName DuskMVX.scripts
# @author Lzq
# @date Created by Lzq on 2026/12/28 09:30
# @version 2.11.5
# @description 保存同次候选构建的原始性能报告、应用与双库制品摘要。
set -euo pipefail
shopt -s nullglob

if [[ "$(git rev-parse HEAD)" != "$GITHUB_SHA" ]]; then
  echo '启动基准的工作区提交与候选不一致' >&2
  exit 1
fi

python3 scripts/gradle_ci_retry.py -p examples/wanandroid :benchmark:connectedBenchmarkReleaseAndroidTest \
  -PduskStartupGate=true -PduskPublicCoordinate= --stacktrace \
  -Pandroid.testInstrumentationRunnerArguments.class=com.example.duskmvx.wanandroid.benchmark.StartupBenchmark
benchmark_apks=(examples/wanandroid/app/build/outputs/apk/benchmarkRelease/*.apk)
if (( ${#benchmark_apks[@]} != 1 )); then
  echo '启动基准必须有唯一的被测 APK' >&2
  exit 1
fi
python3 scripts/performance_gate.py --record candidate-evidence/reports/performance \
  --commit "$GITHUB_SHA" --benchmark-apk "${benchmark_apks[0]}"
