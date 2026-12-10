#!/usr/bin/env bash
# 在 CI 模拟器上执行 DuskMVX 设备回归。
#
# AGP 9 的 connectedDebugAndroidTest 由 UTP 安装测试包并附带 -g 全量运行时授权，
# 权限弹窗用例必须从未授予状态开始，因此先用 notClass 跑其余用例并生成 Gradle 报告，
# 再卸载重装测试包、校验三项权限均未授予后单独执行权限用例。
set -euo pipefail

export PATH="${ANDROID_SDK_ROOT:-$ANDROID_HOME}/platform-tools:$PATH"

adb logcat -c >/dev/null 2>&1 || true
cleanup() {
  adb logcat -d > device-logcat.txt 2>/dev/null || true
}
trap cleanup EXIT

bash gradlew :dawn:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.notClass=com.lzq.dawn.permission.PermissionRequesterDeviceTest \
  --stacktrace

apk=dawn/build/outputs/apk/androidTest/debug/dawn-debug-androidTest.apk
test -f "$apk"
adb uninstall com.lzq.dawn.test >/dev/null 2>&1 || true
adb install -t "$apk"
adb shell dumpsys package com.lzq.dawn.test > device-permission-baseline.txt
if grep -E 'android\.permission\.(CAMERA|POST_NOTIFICATIONS|ACCESS_LOCAL_NETWORK): granted=true' device-permission-baseline.txt; then
  echo '安装后运行时权限已被授予，权限弹窗用例无法从未授予状态开始' >&2
  exit 1
fi

set +e
adb shell am instrument -w \
  -e class com.lzq.dawn.permission.PermissionRequesterDeviceTest \
  com.lzq.dawn.test/androidx.test.runner.AndroidJUnitRunner | tee device-permission-test-output.txt
set -e

mkdir -p dawn/build/outputs/androidTest-results/connected/debug
cp device-permission-test-output.txt device-permission-baseline.txt dawn/build/outputs/androidTest-results/connected/debug/
if grep -qE 'FAILURES!!!|INSTRUMENTATION_ABORTED|INSTRUMENTATION_FAILED' device-permission-test-output.txt; then
  echo '权限弹窗设备用例执行失败' >&2
  exit 1
fi
if ! grep -qE '^OK \(([7-9]|[1-9][0-9]+) tests?\)' device-permission-test-output.txt; then
  echo '权限弹窗设备用例未完整通过' >&2
  exit 1
fi
