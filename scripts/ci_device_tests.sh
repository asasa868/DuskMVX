#!/usr/bin/env bash
# 发布候选使用专用模拟器。真实账号用例独立运行，其余用例逐项核对。
set -euo pipefail

export PATH="${ANDROID_SDK_ROOT:-$ANDROID_HOME}/platform-tools:$PATH"
package=com.example.duskmvx.wanandroid
outputs=examples/wanandroid/app/build/outputs
report="$outputs/androidTest-results/connected"

# 只在空白模拟器自动装卸，避免修改已有安装。
[[ "$(adb get-serialno)" == emulator-* ]] || { echo '需要专用模拟器' >&2; exit 1; }
installed=$(adb shell pm list packages "$package")
if [[ -n "$installed" ]]; then
  echo '模拟器已有示例包，请使用空白模拟器' >&2
  exit 1
fi
python3 scripts/gradle_ci_retry.py -p examples/wanandroid :app:assembleDebug :app:assembleDebugAndroidTest "$@" --stacktrace

# 分轮入口负责重装和最终卸载，即使测试失败也保留设备日志。
cleanup() {
  local result=$?
  adb logcat -d > device-logcat.txt || result=1
  exit "$result"
}
trap cleanup EXIT
python3 scripts/device_gate.py "$report" "$outputs/apk"
