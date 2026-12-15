#!/usr/bin/env bash
# 在 CI 模拟器上执行 DuskMVX 2.0 设备回归。
#
# 2.0 只有一个制品与唯一消费者工程 examples/wanandroid，设备用例集中在该工程的 app 模块。
# LiveNetworkDeviceTest 需要仓外真实账号（wan_username / wan_password）与 wanandroid.com 网络，
# 持续集成不注入任何账号，按类排除而不是削弱断言；其余用例必须全部执行且零失败、零跳过。
set -euo pipefail

export PATH="${ANDROID_SDK_ROOT:-$ANDROID_HOME}/platform-tools:$PATH"

adb logcat -c >/dev/null 2>&1 || true
cleanup() {
  adb logcat -d > device-logcat.txt 2>/dev/null || true
}
trap cleanup EXIT

# 额外 Gradle 参数由调用方传入（例如发布候选传 -PduskPublicCoordinate= 以验证当前提交源码）。
bash gradlew -p examples/wanandroid :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.notClass=com.example.duskmvx.wanandroid.LiveNetworkDeviceTest \
  "$@" --stacktrace

report=examples/wanandroid/app/build/outputs/androidTest-results/connected
test -d "$report"

python3 - "$report" <<'PY'
"""核验设备报告：每个套件都必须真实执行且零失败、零错误、零跳过。"""
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

root = Path(sys.argv[1])
files = sorted(root.rglob("TEST-*.xml"))
if not files:
    raise SystemExit("没有生成设备测试报告")
total = 0
for path in files:
    suite = ET.parse(path).getroot()
    suites = [suite] if suite.tag == "testsuite" else suite.findall("testsuite")
    if not suites:
        raise SystemExit("设备报告不包含测试套件：" + path.name)
    for item in suites:
        tests = int(item.attrib.get("tests", "0"))
        failures = int(item.attrib.get("failures", "0"))
        errors = int(item.attrib.get("errors", "0"))
        skipped = int(item.attrib.get("skipped", "0"))
        if tests <= 0 or failures or errors or skipped:
            raise SystemExit("设备用例未完整通过：" + path.name)
        total += tests
if total <= 0:
    raise SystemExit("设备用例总数为零")
print("设备用例通过：" + str(total))
PY
