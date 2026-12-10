#!/usr/bin/env bash
# 在 CI 模拟器上执行 DuskMVX 设备回归。
#
# AGP 9 的 connectedDebugAndroidTest 由 UTP 安装测试包并附带 -g 全量运行时授权，
# 且权限弹窗用例之间存在授权状态残留，因此：
# 1. 先用 notClass 执行其余设备用例并生成 Gradle 报告；
# 2. 再逐条用例卸载重装测试包、校验三项权限均未授予后单独执行，保证每条用例都从未授予状态开始。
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

permission_class=com.lzq.dawn.permission.PermissionRequesterDeviceTest
permission_tests=(
  localNetworkPermissionBypassOnLegacyAndAllowOnApi37
  localNetworkPermissionDenyOnceRationaleAndPermanentlyDeniedOnApi37
  backgroundAndDestroyedHostRejectsWithoutDialog
  inFlightDuplicateRequestReturnsIgnoredInFlight
  postNotificationsAllowDirectPath
  postNotificationsDenyOnceRationaleProceedThenAllow
  postNotificationsPermanentlyDeniedAndOpenAppDetails
)

: > device-permission-test-output.txt
: > device-permission-baseline.txt
for method in "${permission_tests[@]}"; do
  adb uninstall com.lzq.dawn.test >/dev/null 2>&1 || true
  adb install -t "$apk" >/dev/null
  adb shell dumpsys package com.lzq.dawn.test > device-permission-baseline.txt
  if grep -E 'android\.permission\.(CAMERA|POST_NOTIFICATIONS|ACCESS_LOCAL_NETWORK): granted=true' device-permission-baseline.txt; then
    echo "安装后运行时权限已被授予，弹窗用例无法从未授予状态开始：$method" >&2
    exit 1
  fi
  adb shell am instrument -w \
    -e class "$permission_class#$method" \
    com.lzq.dawn.test/androidx.test.runner.AndroidJUnitRunner | tee -a device-permission-test-output.txt || true
done

mkdir -p dawn/build/outputs/androidTest-results/connected/debug
cp device-permission-test-output.txt device-permission-baseline.txt dawn/build/outputs/androidTest-results/connected/debug/
if grep -qE 'FAILURES!!!|INSTRUMENTATION_ABORTED|INSTRUMENTATION_FAILED' device-permission-test-output.txt; then
  echo '权限弹窗设备用例执行失败' >&2
  exit 1
fi
ok_count="$(grep -c '^OK (1 test)' device-permission-test-output.txt || true)"
if [ "$ok_count" -ne "${#permission_tests[@]}" ]; then
  echo "权限弹窗设备用例未完整通过：$ok_count/${#permission_tests[@]}" >&2
  exit 1
fi
