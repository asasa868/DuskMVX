# @projectName DuskMVX.scripts
# @author Lzq
# @date Created by Lzq on 2026/12/27
# @version 2.11.3
# @description 核验安卓设备分轮执行记录与必跑清单。
"""仅供专用测试设备使用，保留每轮原始记录和测试报告。"""

import argparse
from collections import Counter
from contextlib import contextmanager, nullcontext
import os
from pathlib import Path
import re
import signal
import subprocess
import sys
import traceback
import xml.etree.ElementTree as ET

PACKAGE = "com.example.duskmvx.wanandroid"
RUNNER = PACKAGE + ".test/androidx.test.runner.AndroidJUnitRunner"
LIVE = PACKAGE + ".LiveNetworkDeviceTest"
MOTION = PACKAGE + ".CarouselImageDeviceTest#normalMotionCyclesAllImagesAndSupportsManualReturn"
ANIMATION_KEYS = ("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
CAMERA = PACKAGE + ".CameraLabDeviceTest#"
AUDIO_DENIAL = CAMERA + "cameraOnlyGrantRequestsAudioAndReportsDenial"
PERMISSIONS = (
    CAMERA + "deniedCameraPermissionCanBeRetried",
    CAMERA + "firstCameraPermissionGrantStartsPreview",
    AUDIO_DENIAL,
    CAMERA + "leavingCameraPageWhilePermissionDialogIsOpenDoesNotStartPreview",
)


def required_cases():
    """独立清单防止打包遗漏整个类或移除测试注解后仍然放行。"""
    lines = Path(__file__).with_name("device_tests.txt").read_text(encoding="utf-8").splitlines()
    cases = [PACKAGE + "." + line for line in lines if line and not line.startswith("#")]
    if (len(cases) != len(set(cases)) or not set(PERMISSIONS) < set(cases)
            or any(case.startswith(LIVE + "#") for case in cases)):
        raise ValueError("必跑清单重复、缺失或混入真实账号用例")
    return set(cases)


def rounds(cases):
    """弹窗和正常动效分轮运行，主轮保持原动画前置。"""
    for case in PERMISSIONS:
        yield case.split("#")[1], {case}, ("class", case)
    yield "main", cases.difference((*PERMISSIONS, MOTION)), ("notClass", ",".join((LIVE, *PERMISSIONS, MOTION)))
    yield "normal-motion", {MOTION}, ("class", MOTION)


def adb(*args):
    return subprocess.check_output(["adb", *args], text=True, encoding="utf-8", errors="strict", timeout=120).strip()


@contextmanager
def handled_interruptions(defer=False):
    """将可处理的终止信号转为异常，收尾期间延后报告以完成全部恢复。"""
    pending = []
    previous = {}

    def handle(number, frame):
        if defer:
            pending.append(number)
        else:
            raise KeyboardInterrupt("设备门禁收到终止信号 " + str(number))

    try:
        for number in (signal.SIGINT, signal.SIGTERM):
            previous[number] = signal.signal(number, handle)
        yield
    finally:
        for number, handler in previous.items():
            signal.signal(number, handler)
        if pending and sys.exc_info()[0] is None:
            raise KeyboardInterrupt("设备门禁收尾期间收到终止信号 " + str(pending))


def stop_instrumentation():
    """仅停止当前设备的示例双包，并核实仪表化及其所有命名子进程已退出。"""
    problems = []
    for package in (PACKAGE + ".test", PACKAGE):
        try:
            adb("shell", "am", "force-stop", package)
        except BaseException as error:
            problems.append(package + " 停止失败：" + repr(error))
    for package in (PACKAGE + ".test", PACKAGE):
        try:
            active = adb("shell", "dumpsys", "activity", "processes", package)
            if not active.startswith("ACTIVITY MANAGER RUNNING PROCESSES") or PACKAGE in active:
                problems.append("仪表化停止未确认：" + package + "：" + active)
        except BaseException as error:
            problems.append(package + " 停止状态读取失败：" + repr(error))
    try:
        processes = adb("shell", "ps", "-A", "-o", "PID,NAME").splitlines()
        if not processes or processes[0].split() != ["PID", "NAME"]:
            problems.append("进程表缺失或格式异常：" + str(processes))
        else:
            for line in processes[1:]:
                fields = line.split()
                if len(fields) != 2 or not fields[0].isdigit():
                    problems.append("进程记录格式异常：" + line)
                elif any(fields[1] == package or fields[1].startswith(package + ":")
                         for package in (PACKAGE, PACKAGE + ".test")):
                    problems.append("本任务进程仍存活：" + line)
    except BaseException as error:
        problems.append("停止状态读取失败：" + repr(error))
    if problems:
        raise RuntimeError("仪表化停止确认失败：" + "；".join(problems))
    print("本任务仪表化和双包进程已停止", flush=True)


@contextmanager
def normal_motion():
    """只为正常动效用例临时启用三类动画，离开时恢复并核对原值。"""
    with handled_interruptions():
        previous = {key: adb("shell", "settings", "get", "global", key) for key in ANIMATION_KEYS}
        if any(not re.fullmatch(r"\d+(?:\.\d+)?", value) for value in previous.values()):
            raise RuntimeError("动画前置值缺失或非法，未修改设置：" + str(previous))
        try:
            for key in ANIMATION_KEYS:
                adb("shell", "settings", "put", "global", key, "1")
            for key in ANIMATION_KEYS:
                if adb("shell", "settings", "get", "global", key) not in ("1", "1.0"):
                    raise RuntimeError("未能启用正常动画：" + key)
            yield
        finally:
            with handled_interruptions(defer=True):
                problems = []
                try:
                    stop_instrumentation()
                except BaseException as error:
                    problems.append("停止未确认，设备须保持隔离，不得采信本轮或继续采样：" + repr(error))
                for key, value in previous.items():
                    try:
                        adb("shell", "settings", "put", "global", key, value)
                        restored = adb("shell", "settings", "get", "global", key)
                        if restored != value:
                            raise RuntimeError("实际值为 " + restored)
                        print("恢复动画", key, restored, flush=True)
                    except BaseException as error:
                        problems.append(key + ": " + repr(error))
                if problems:
                    raise RuntimeError("动画前置恢复失败，原值 " + str(previous) + "：" + "；".join(problems))


def installed_packages():
    packages = adb("shell", "pm", "list", "packages", PACKAGE).splitlines()
    return [pkg for pkg in (PACKAGE + ".test", PACKAGE) if "package:" + pkg in packages]


def uninstall():
    for package in installed_packages():
        print("卸载", package, flush=True)
        if adb("uninstall", package) != "Success":
            raise RuntimeError("卸载失败 " + package)


def confirm_oppo_dialog(owner, title, button):
    """只处理当前示例的安装或首次通知确认，绝不操作运行时权限弹窗。"""
    source = adb("shell", "-tt", "uiautomator", "dump", "/dev/tty")
    if "</hierarchy>" not in source:
        return False
    tree = ET.fromstring(source.partition("</hierarchy>")[0] + "</hierarchy>")
    nodes = [node for node in tree.iter("node") if node.get("package") == owner]
    if not any(node.get("text") == title for node in nodes):
        return False
    for node in nodes:
        if node.get("resource-id") == button and node.get("enabled") == "true":
            left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
            windows = adb("shell", "dumpsys", "window").splitlines()
            if any("mCurrentFocus=" in line and owner in line for line in windows):
                adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))
                print("确认", title, flush=True)
                return True
    return False


def install_oppo(apk, prefix, title):
    remote = f"/data/local/tmp/{prefix}-{apk.name}"
    adb("push", str(apk), remote)
    command = ["adb", "shell", "pm", "install", "-r", "-g", remote]
    with subprocess.Popen(command, stdout=subprocess.PIPE, text=True) as process:
        try:
            try:
                process.wait(timeout=3)
            except subprocess.TimeoutExpired:
                confirm_oppo_dialog("com.android.packageinstaller", title,
                                    "com.android.packageinstaller:id/confirm_bottom_button_layout")
            output, _ = process.communicate(timeout=90)
        except BaseException:
            process.kill()
            raise
        if process.returncode or "Success" not in output.splitlines():
            raise RuntimeError(f"安装失败 {apk} {output}")


def reinstall(apks, prefix):
    """覆盖安装会保留数据，必须先完整卸载上轮双包。"""
    uninstall()
    for apk, title in zip(apks, ("暮光阅读", PACKAGE + ".test")):
        print("安装", apk, flush=True)
        if prefix:
            install_oppo(apk, prefix, title)
        elif "Success" not in adb("install", "-r", "-g", str(apk)).splitlines():
            raise RuntimeError(f"安装失败 {apk}")
    if prefix:
        # 首次启动先处理厂商通知窗口，避免遮挡随后用例中的相机弹窗。
        adb("shell", "am", "start", "-W", "-n", PACKAGE + "/.MainActivity")
        confirm_oppo_dialog("com.oplus.notificationmanager", "允许“暮光阅读”发送通知吗？", "android:id/button1")
        adb("shell", "am", "force-stop", PACKAGE)


def prepare(name, sdk):
    """在进程外清除授权和拒绝标志，再设置本轮初始权限。"""
    def pm(*args):
        return subprocess.check_output(["adb", "shell", "pm", *args], text=True).strip()

    # 主轮沿用最后一次安装，按本轮要求重新配置授权。
    for permission in ("android.permission.CAMERA", "android.permission.RECORD_AUDIO"):
        pm("grant", PACKAGE, permission)
        pm("revoke", PACKAGE, permission)
        if sdk >= 33:
            pm("clear-permission-flags", PACKAGE, permission, "user-set", "user-fixed")
    if sdk >= 33:
        pm("grant", PACKAGE, "android.permission.POST_NOTIFICATIONS")
    if name in ("main", AUDIO_DENIAL.split("#")[1]):
        pm("grant", PACKAGE, "android.permission.CAMERA")
    if name == "main":
        pm("grant", PACKAGE, "android.permission.RECORD_AUDIO")


def report(name, raw, expected, exit_code):
    """只有逐项开始、结束、结果和运行器终态全部一致才接受该轮。"""
    suite = ET.Element("testsuite", name=name)
    started, finished = [], []
    fields = {}
    problems = []
    for line in raw.splitlines():
        if line.startswith("INSTRUMENTATION_STATUS: "):
            key, _, value = line[len("INSTRUMENTATION_STATUS: "):].partition("=")
            fields[key] = value
        elif line.startswith("INSTRUMENTATION_STATUS_CODE: "):
            code = line.split()[-1]
            cls, test = fields.get("class", ""), fields.get("test", "")
            case = cls + "#" + test
            if fields.get("numtests") != str(len(expected)):
                problems.append("用例总数异常 " + case)
            if code == "1":
                started.append(case)
            else:
                finished.append(case)
                node = ET.SubElement(suite, "testcase", classname=cls, name=test)
                if code != "0":
                    kind = {"-2": "failure", "-3": "skipped", "-4": "skipped"}.get(code, "error")
                    message = fields.get("stack", "状态码 " + code)
                    ET.SubElement(node, kind, message=message)
                    # 权限弹窗稍后会被卸载流程关闭，直接保留当时的窗口与节点诊断。
                    detail = " " + message if case in PERMISSIONS else ""
                    problems.append(case + " " + kind + detail)
            fields = {}
    for label, actual in (("开始", started), ("结束", finished)):
        if Counter(actual) != Counter(expected):
            problems.append(f"{label}记录不符，缺少 {sorted(expected - set(actual))}，"
                            f"多出 {list((Counter(actual) - Counter(expected)).elements())}")
    summary = re.findall(r"^OK \((\d+) tests?\)$", raw, re.MULTILINE)
    if (exit_code or fields or summary != [str(len(expected))]
            or not raw.rstrip().endswith("INSTRUMENTATION_CODE: -1")
            or re.search(r"^INSTRUMENTATION_(FAILED|ABORTED|RESULT: shortMsg=)", raw, re.MULTILINE)):
        problems.append("运行器异常或未正常结束")
    if problems:
        ET.SubElement(suite, "system-err").text = "\n".join(problems)
        if not any(len(node) for node in suite.findall("testcase")):
            # 运行中断或清单不一致也要反映在报告中，避免下游仅看计数时误判。
            ET.SubElement(suite, "error", message=problems[0])
    suite.set("tests", str(len(finished)))
    for tag, attr in (("failure", "failures"), ("error", "errors"), ("skipped", "skipped")):
        suite.set(attr, str(len(suite.findall(".//" + tag))))
    return suite, problems


def run(directory, apks, prefix):
    """每轮记录单独落盘，前轮断言失败后仍收集其余轮次。"""
    cases = required_cases()
    directory.mkdir(parents=True, exist_ok=False)
    sdk = int(subprocess.check_output(["adb", "shell", "getprop", "ro.build.version.sdk"]))
    failures = []
    for name, expected, selector in rounds(cases):
        print(f"开始 {name}，应执行 {len(expected)} 条", flush=True)
        if name not in ("main", "normal-motion"):
            reinstall(apks, prefix)
        prepare(name, sdk)
        log = directory / (name + ".log")
        try:
            with handled_interruptions(), log.open("wb") as output, \
                    normal_motion() if name == "normal-motion" else nullcontext():
                result = subprocess.run(["adb", "shell", "am", "instrument", "-w", "-r", "-e", *selector, RUNNER],
                                        stdout=output, stderr=subprocess.STDOUT, timeout=2700)
        except BaseException as error:
            try:
                if name != "normal-motion":
                    with handled_interruptions(defer=True):
                        stop_instrumentation()
            finally:
                raw = log.read_text(encoding="utf-8", errors="replace") if log.exists() else ""
                suite, _ = report(name, raw, expected, 1)
                ET.SubElement(suite, "error", message=repr(error)).text = traceback.format_exc()
                suite.set("errors", str(len(suite.findall(".//error"))))
                ET.ElementTree(suite).write(directory / f"TEST-{name}.xml", encoding="utf-8", xml_declaration=True)
            raise
        suite, problems = report(name, log.read_text(encoding="utf-8", errors="replace"), expected, result.returncode)
        ET.ElementTree(suite).write(directory / f"TEST-{name}.xml", encoding="utf-8", xml_declaration=True)
        if problems:
            failures.append(name)
            print("\n".join(problems), file=sys.stderr)
    if failures:
        raise SystemExit("设备测试失败 " + ", ".join(failures))
    print(f"设备用例全部通过，共 {len(cases)} 条，零失败、零错误、零跳过")


def main(directory, apk_dir, prefix):
    apks = (apk_dir / "debug/app-debug.apk", apk_dir / "androidTest/debug/app-debug-androidTest.apk")
    for apk in apks:
        if not apk.is_file():
            raise FileNotFoundError(apk)
    serial = adb("get-serialno")
    if prefix is not None:
        if (not re.fullmatch(r"[A-Za-z0-9_-]+", prefix) or os.environ.get("ANDROID_SERIAL") != serial
                or adb("shell", "getprop", "ro.product.brand").lower() != "oppo"):
            raise SystemExit("请指定专用真机序列号和有效的安装包前缀")
    elif not serial.startswith("emulator-"):
        raise SystemExit("需要专用模拟器")
    if installed_packages():
        raise SystemExit("设备已有示例包，请使用空白设备")
    with handled_interruptions():
        try:
            run(directory, apks, prefix)
        finally:
            with handled_interruptions(defer=True):
                stop_instrumentation()
                uninstall()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path, help="新的报告目录")
    parser.add_argument("apk_dir", type=Path, help="同一构建的双包根目录")
    parser.add_argument("--oppo-prefix", help="指定真机临时安装包前缀，自动确认示例安装及首次通知")
    args = parser.parse_args()
    main(args.directory, args.apk_dir, args.oppo_prefix)
