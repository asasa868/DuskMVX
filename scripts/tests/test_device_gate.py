# @projectName DuskMVX.scripts.tests
# @author Lzq
# @date Created by Lzq on 2026/12/27
# @version 2.11.3
# @description 分轮设备门禁与报告完整性回归。

from collections import Counter
from pathlib import Path
import os
import re
import signal
import subprocess
import sys
import unittest
from unittest.mock import MagicMock, call, patch

from scripts import device_gate as gate


def record(method, code, count=1):
    return (f"INSTRUMENTATION_STATUS: class=ExampleTest\n"
            f"INSTRUMENTATION_STATUS: numtests={count}\n"
            f"INSTRUMENTATION_STATUS: test={method}\n"
            f"INSTRUMENTATION_STATUS_CODE: {code}\n")


class DeviceGateTest(unittest.TestCase):
    expected = {"ExampleTest#sample"}
    end = "OK (1 test)\nINSTRUMENTATION_CODE: -1\n"
    success = record("sample", 1) + record("sample", 0) + end

    def test_adb_decodes_actual_utf8_child_output_under_legacy_locale(self):
        child = [sys.executable, "-B", "-c",
                 "import sys;sys.stdout.buffer.write(bytes.fromhex('e69aaee58589e99885e8afbb')+b'\\n')"]
        check_output = subprocess.check_output
        def run_child(command, **options):
            self.assertEqual(["adb", "shell", "dumpsys", "activity", "processes"], command)
            return check_output(child, **options)
        with patch.object(gate.subprocess, "check_output", side_effect=run_child), \
                patch.object(gate.subprocess, "_text_encoding", return_value="cp936", create=True):
            self.assertEqual("暮光阅读", gate.adb("shell", "dumpsys", "activity", "processes"))

    def test_adb_keeps_strict_decoding_and_process_errors(self):
        for error in (UnicodeDecodeError("utf-8", b"\xff", 0, 1, "invalid"),
                      subprocess.CalledProcessError(7, ["adb"]),
                      subprocess.TimeoutExpired(["adb"], 120)):
            with self.subTest(error=type(error).__name__), \
                    patch.object(gate.subprocess, "check_output", side_effect=error) as child:
                with self.assertRaises(type(error)) as caught:
                    gate.adb("get-state")
                self.assertIs(error, caught.exception)
                self.assertEqual("utf-8", child.call_args.kwargs["encoding"])
                self.assertEqual("strict", child.call_args.kwargs["errors"])

    def test_only_permission_rounds_reinstall_main_and_motion_reuse_last_pair(self):
        apks = (Path("app.apk"), Path("test.apk"))
        order = []
        with patch.object(gate, "reinstall", side_effect=lambda *args: order.append(args)), \
                patch.object(gate, "prepare", side_effect=lambda name, sdk: order.append(name)), \
                patch.object(gate.subprocess, "check_output", return_value=b"31"), \
                patch.object(gate.subprocess, "run") as runner, \
                patch.object(gate, "normal_motion") as motion, \
                patch.object(gate, "report", return_value=(gate.ET.Element("testsuite"), [])), \
                patch.object(gate.ET.ElementTree, "write"), patch("builtins.print"):
            gate.run(MagicMock(), apks, "device")
        expected = []
        for case in gate.PERMISSIONS:
            expected.extend([(apks, "device"), case.split("#")[1]])
        self.assertEqual(expected + ["main", "normal-motion"], order)
        self.assertEqual(6, runner.call_count)
        motion.assert_called_once_with()
        for invocation, (_, _, selector) in zip(runner.call_args_list, gate.rounds(gate.required_cases())):
            self.assertEqual(["adb", "shell", "am", "instrument", "-w", "-r", "-e", *selector, gate.RUNNER],
                             invocation.args[0])

    def test_emulator_uninstalls_only_the_exact_pair_before_installing(self):
        packages = "\n".join("package:" + gate.PACKAGE + suffix for suffix in ("", ".test", ".extra"))
        with patch.object(gate, "adb", side_effect=[packages, "Success", "Success", "Success", "Success"]) as adb, \
                patch("builtins.print"):
            gate.reinstall((Path("app.apk"), Path("test.apk")), None)
        self.assertEqual([
            call("shell", "pm", "list", "packages", gate.PACKAGE),
            call("uninstall", gate.PACKAGE + ".test"), call("uninstall", gate.PACKAGE),
            call("install", "-r", "-g", "app.apk"), call("install", "-r", "-g", "test.apk"),
        ], adb.call_args_list)

    def test_missing_apk_or_existing_package_prevents_uninstall(self):
        with patch.object(Path, "is_file", side_effect=[True, False]), patch.object(gate, "adb") as adb:
            with self.assertRaises(FileNotFoundError):
                gate.main(Path("reports"), Path("apk"), None)
            adb.assert_not_called()
        with patch.object(Path, "is_file", return_value=True), \
                patch.object(gate, "adb", side_effect=["emulator-5554", "package:" + gate.PACKAGE]) as adb:
            with self.assertRaisesRegex(SystemExit, "已有示例包"):
                gate.main(Path("reports"), Path("apk"), None)
            self.assertEqual(2, adb.call_count)

    def test_partial_install_fails_before_instrumentation_and_is_cleaned_up(self):
        replies = ["emulator-5554", "", "", "Success", "Failure", "", "",
                   "ACTIVITY MANAGER RUNNING PROCESSES", "ACTIVITY MANAGER RUNNING PROCESSES", "PID NAME\n1 init",
                   "package:" + gate.PACKAGE, "Success"]
        with patch.object(Path, "is_file", return_value=True), patch.object(Path, "mkdir"), \
                patch.object(gate, "adb", side_effect=replies) as adb, patch("builtins.print"), \
                patch.object(gate.subprocess, "check_output", return_value=b"37"), \
                patch.object(gate.subprocess, "run") as runner:
            with self.assertRaisesRegex(RuntimeError, "安装失败"):
                gate.main(Path("reports"), Path("apk"), None)
            runner.assert_not_called()
            self.assertEqual(call("uninstall", gate.PACKAGE), adb.call_args)

    def test_real_main_confirms_stop_before_uninstall_on_success_and_failure(self):
        for error in (None, ValueError("用例失败"), subprocess.TimeoutExpired("仪表化", 2700),
                      KeyboardInterrupt("主入口中断")):
            order = []
            def run(*args):
                order.append("run")
                if error is not None:
                    raise error
            with self.subTest(error=error), patch.object(Path, "is_file", return_value=True), \
                    patch.object(gate, "adb", return_value="emulator-5554"), \
                    patch.object(gate, "installed_packages", return_value=[]), \
                    patch.object(gate, "run", side_effect=run), \
                    patch.object(gate, "stop_instrumentation", side_effect=lambda: order.append("stop")), \
                    patch.object(gate, "uninstall", side_effect=lambda: order.append("uninstall")):
                if error is None:
                    gate.main(Path("reports"), Path("apk"), None)
                else:
                    with self.assertRaises(type(error)) as caught:
                        gate.main(Path("reports"), Path("apk"), None)
                    self.assertIs(error, caught.exception)
            self.assertEqual(["run", "stop", "uninstall"], order)

    def test_real_main_stop_failure_never_uninstalls_and_preserves_original_error(self):
        for original in (None, subprocess.TimeoutExpired("原始仪表化超时", 2700)):
            with self.subTest(original=original), patch.object(Path, "is_file", return_value=True), \
                    patch.object(gate, "adb", return_value="emulator-5554"), \
                    patch.object(gate, "installed_packages", return_value=[]), \
                    patch.object(gate, "run", side_effect=original), \
                    patch.object(gate, "stop_instrumentation", side_effect=RuntimeError("停止未确认")), \
                    patch.object(gate, "uninstall") as uninstall:
                with self.assertRaisesRegex(RuntimeError, "停止未确认") as caught:
                    gate.main(Path("reports"), Path("apk"), None)
                self.assertIs(original, caught.exception.__context__)
                uninstall.assert_not_called()

    def test_real_main_uninstall_error_propagates_after_stop_confirmation(self):
        with patch.object(Path, "is_file", return_value=True), \
                patch.object(gate, "adb", return_value="emulator-5554"), \
                patch.object(gate, "installed_packages", return_value=[]), patch.object(gate, "run"), \
                patch.object(gate, "stop_instrumentation") as stop, \
                patch.object(gate, "uninstall", side_effect=OSError("卸载失败")):
            with self.assertRaisesRegex(OSError, "卸载失败"):
                gate.main(Path("reports"), Path("apk"), None)
            stop.assert_called_once_with()

    def test_real_main_and_run_timeout_with_live_device_stops_later_rounds_and_retains_package(self):
        cases = gate.required_cases()
        def adb(*args):
            if args == ("get-serialno",):
                return "emulator-5554"
            if args[:4] == ("shell", "dumpsys", "activity", "processes"):
                return "ACTIVITY MANAGER RUNNING PROCESSES\n" + gate.PACKAGE
            if args == ("shell", "ps", "-A", "-o", "PID,NAME"):
                return "PID NAME\n42 " + gate.PACKAGE + ":worker"
            return ""
        written = []
        def write(tree, *args, **kwargs):
            written.append([(node.attrib.copy(), node.text) for node in tree.getroot().findall("error")])
        with patch.object(Path, "is_file", return_value=True), patch.object(Path, "mkdir"), \
                patch.object(Path, "open"), patch.object(Path, "exists", return_value=False), \
                patch.object(gate, "required_cases", return_value=cases), \
                patch.object(gate, "adb", side_effect=adb), \
                patch.object(gate, "installed_packages", return_value=[]), \
                patch.object(gate, "reinstall"), patch.object(gate, "prepare"), \
                patch.object(gate.subprocess, "check_output", return_value=b"37"), \
                patch.object(gate.subprocess, "run", side_effect=subprocess.TimeoutExpired("原始超时", 2700)) as runner, \
                patch.object(gate, "uninstall") as uninstall, \
                patch.object(gate.ET.ElementTree, "write", new=write):
            with self.assertRaisesRegex(RuntimeError, "仪表化停止确认失败") as caught:
                gate.main(Path("reports"), Path("apk"), None)
            runner.assert_called_once()
            uninstall.assert_not_called()
            self.assertEqual(1, len(written))
            self.assertIn("原始超时", str(written[0]))
            self.assertIn("仪表化停止确认失败", str(written[0]))
            self.assertIn("worker", str(caught.exception))

    def test_oppo_notification_requires_matching_owner_title_and_focus(self):
        owner = "com.oplus.notificationmanager"
        source = (f'<hierarchy><node package="{owner}" text="通知"/><node package="{owner}" '
                  'resource-id="android:id/button1" enabled="true" bounds="[10,20][50,60]"/></hierarchy>')
        for package, title, focus, accepted in ((owner, "通知", owner, True), (owner, "其他", owner, False),
                                                ("其他", "通知", owner, False), (owner, "通知", "其他", False)):
            with self.subTest(package=package, title=title, focus=focus), patch("builtins.print"), \
                    patch.object(gate, "adb", side_effect=[source, "mCurrentFocus=" + focus, ""]) as adb:
                self.assertEqual(accepted, gate.confirm_oppo_dialog(package, title, "android:id/button1"))
                self.assertEqual(accepted, call("shell", "input", "tap", "30", "40") in adb.call_args_list)

    def test_inventory_matches_both_source_sets_and_exact_partition(self):
        root = Path(gate.__file__).resolve().parents[1] / "examples/wanandroid/app/src"
        declared = []
        for source in ("androidTest", "media28AndroidTest"):
            for path in (root / source / "java").rglob("*.kt"):
                text = path.read_text(encoding="utf-8")
                methods = re.findall(r"@Test\s+fun\s+(\w+)", text)
                self.assertEqual(len(methods), text.count("@Test"), path)
                if methods:
                    package = re.search(r"^package ([\w.]+)", text, re.MULTILINE)[1]
                    declared.extend(f"{package}.{path.stem}#{method}" for method in methods)
        cases = gate.required_cases()
        self.assertEqual(Counter(declared), Counter(cases | {gate.LIVE + "#realPrimaryPagesReaderAndAuthenticatedMenus"}))
        rounds = list(gate.rounds(cases))
        self.assertEqual(6, len(rounds))
        self.assertEqual(Counter(cases), Counter(case for _, batch, _ in rounds for case in batch))
        self.assertEqual(("notClass", ",".join((gate.LIVE, *gate.PERMISSIONS, gate.MOTION))), rounds[-2][2])
        self.assertEqual(("normal-motion", {gate.MOTION}, ("class", gate.MOTION)), rounds[-1])
        for _, batch, selector in rounds[:4] + rounds[-1:]:
            self.assertEqual(("class",), selector[:1])
            self.assertEqual({selector[1]}, batch)

    def test_required_inventory_keeps_additional_cases_and_ignores_comments(self):
        names = [case.removeprefix(gate.PACKAGE + ".") for case in gate.PERMISSIONS]
        names.append("ExampleTest#sample")
        source = "# 用例清单\n\n" + "\n".join(names) + "\n"
        with patch.object(Path, "read_text", return_value=source):
            self.assertEqual({gate.PACKAGE + "." + name for name in names}, gate.required_cases())

    def test_required_inventory_rejects_duplicate_missing_permission_and_live_case(self):
        names = [case.removeprefix(gate.PACKAGE + ".") for case in gate.PERMISSIONS]
        names.append("ExampleTest#sample")
        invalid = ([], names + [names[-1]], names[1:],
                   names + ["LiveNetworkDeviceTest#realPrimaryPagesReaderAndAuthenticatedMenus"])
        for entries in invalid:
            with self.subTest(entries=entries), patch.object(Path, "read_text", return_value="\n".join(entries)):
                with self.assertRaisesRegex(ValueError, "必跑清单重复、缺失或混入真实账号用例"):
                    gate.required_cases()
        with patch.object(Path, "read_text", side_effect=FileNotFoundError("用例清单缺失")):
            with self.assertRaises(FileNotFoundError):
                gate.required_cases()

    def test_normal_motion_restores_each_scale_after_success_or_body_failure(self):
        for fails in (False, True):
            values = dict(zip(gate.ANIMATION_KEYS, ("0", "0.5", "1.0")))
            original = values.copy()
            def settings(*args):
                if args[2] == "get":
                    return values[args[4]]
                values[args[4]] = args[5]
                return ""
            with self.subTest(fails=fails), patch.object(gate, "adb", side_effect=settings), \
                    patch.object(gate, "stop_instrumentation"):
                def exercise():
                    with gate.normal_motion():
                        self.assertEqual({"1"}, set(values.values()))
                        if fails:
                            raise ValueError("用例失败")
                if fails:
                    with self.assertRaisesRegex(ValueError, "用例失败"):
                        exercise()
                else:
                    exercise()
            self.assertEqual(original, values)

    def test_normal_motion_rejects_unknown_initial_state_without_writes(self):
        for invalid in ("null", "", "NaN", "-1"):
            with self.subTest(value=invalid), patch.object(gate, "adb", return_value=invalid) as adb:
                with self.assertRaisesRegex(RuntimeError, "动画前置值缺失或非法"):
                    with gate.normal_motion():
                        self.fail("非法动画前置不得运行用例")
                self.assertTrue(all(call.args[2] == "get" for call in adb.call_args_list))

    def test_normal_motion_setup_failure_restores_values_and_never_runs_body(self):
        values = dict.fromkeys(gate.ANIMATION_KEYS, "0.0")
        def settings(*args):
            if args[2] == "get":
                return values[args[4]]
            if args[4] == gate.ANIMATION_KEYS[1] and args[5] == "1":
                raise OSError("启用失败")
            values[args[4]] = args[5]
            return ""
        with patch.object(gate, "adb", side_effect=settings), patch.object(gate, "stop_instrumentation"):
            with self.assertRaisesRegex(OSError, "启用失败"):
                with gate.normal_motion():
                    self.fail("动画启用失败不得运行用例")
        self.assertEqual({"0.0"}, set(values.values()))

    def test_normal_motion_restore_failure_is_fatal_and_other_keys_are_still_restored(self):
        values = dict.fromkeys(gate.ANIMATION_KEYS, "0")
        writes = []
        def settings(*args):
            if args[2] == "get":
                return values[args[4]]
            writes.append((args[4], args[5]))
            if args[4] == gate.ANIMATION_KEYS[0] and args[5] == "0":
                raise OSError("恢复失败")
            values[args[4]] = args[5]
            return ""
        with patch.object(gate, "adb", side_effect=settings), patch.object(gate, "stop_instrumentation"):
            with self.assertRaisesRegex(RuntimeError, "动画前置恢复失败"):
                with gate.normal_motion():
                    pass
        self.assertTrue(all((key, "0") in writes for key in gate.ANIMATION_KEYS))
        self.assertEqual(["1", "0", "0"], list(values.values()))

    def test_restore_interruption_does_not_skip_other_keys_and_remains_fatal(self):
        restored = []
        def settings(*args):
            if args[5] == "0":
                restored.append(args[4])
                if args[4] == gate.ANIMATION_KEYS[0]:
                    raise KeyboardInterrupt("恢复时再次中断")
            return ""
        values = dict.fromkeys(gate.ANIMATION_KEYS, "0")
        def observed(*args):
            if args[2] == "get":
                return values[args[4]]
            result = settings(*args)
            values[args[4]] = args[5]
            return result
        with patch.object(gate, "adb", side_effect=observed), patch.object(gate, "stop_instrumentation"):
            with self.assertRaisesRegex(RuntimeError, "KeyboardInterrupt"):
                with gate.normal_motion():
                    pass
        self.assertEqual(list(gate.ANIMATION_KEYS), restored)
        self.assertEqual(["1", "0", "0"], list(values.values()))

    def test_motion_stops_device_before_restoring_on_success_timeout_and_interrupt(self):
        for error in (None, subprocess.TimeoutExpired("adb", 2700), KeyboardInterrupt("中断")):
            values = dict.fromkeys(gate.ANIMATION_KEYS, "0")
            alive = [True]
            def settings(*args):
                if args[2] == "get":
                    return values[args[4]]
                if args[5] == "0":
                    self.assertFalse(alive[0], "必须先确认设备停止再恢复")
                values[args[4]] = args[5]
                return ""
            with self.subTest(error=error), patch.object(gate, "adb", side_effect=settings), \
                    patch.object(gate, "stop_instrumentation", side_effect=lambda: alive.__setitem__(0, False)):
                try:
                    with gate.normal_motion():
                        if error:
                            raise error
                except BaseException as caught:
                    self.assertIs(caught, error)
            self.assertEqual({"0"}, set(values.values()))
            self.assertFalse(alive[0])

    def test_stop_confirmation_failure_still_restores_all_scales_and_blocks(self):
        values = dict.fromkeys(gate.ANIMATION_KEYS, "0")
        def settings(*args):
            if args[2] == "get":
                return values[args[4]]
            values[args[4]] = args[5]
            return ""
        with patch.object(gate, "adb", side_effect=settings), \
                patch.object(gate, "stop_instrumentation", side_effect=RuntimeError("进程仍存活")):
            with self.assertRaisesRegex(RuntimeError, "停止未确认，设备须保持隔离") as error:
                with gate.normal_motion():
                    pass
        self.assertIn("进程仍存活", str(error.exception))
        self.assertEqual({"0"}, set(values.values()))

    def test_sixth_round_timeout_stops_device_restores_and_keeps_error_xml(self):
        values = dict.fromkeys(gate.ANIMATION_KEYS, "0")
        alive = [False]
        invocations = []
        written = []
        directory = MagicMock()
        def settings(*args):
            if args[2] == "get":
                return values[args[4]]
            if args[5] == "0":
                self.assertFalse(alive[0])
            values[args[4]] = args[5]
            return ""
        def runner(*args, **kwargs):
            invocations.append(args[0])
            if len(invocations) == 6:
                alive[0] = True
                raise subprocess.TimeoutExpired("第六轮设备仍存活", 2700)
            return subprocess.CompletedProcess(args[0], 0)
        def write(tree, *args, **kwargs):
            root = tree.getroot()
            written.append((root.attrib.copy(), [(node.attrib.copy(), node.text) for node in root.findall("error")]))
        with patch.object(gate, "adb", side_effect=settings), patch.object(gate, "reinstall"), \
                patch.object(gate, "prepare"), patch.object(gate.subprocess, "check_output", return_value=b"37"), \
                patch.object(gate.subprocess, "run", side_effect=runner), \
                patch.object(gate, "stop_instrumentation", side_effect=lambda: alive.__setitem__(0, False)), \
                patch.object(gate, "report", side_effect=lambda *args: (gate.ET.Element("testsuite"), [])), \
                patch.object(gate.ET.ElementTree, "write", new=write):
            with self.assertRaisesRegex(subprocess.TimeoutExpired, "第六轮设备仍存活"):
                gate.run(directory, (Path("app.apk"), Path("test.apk")), None)
        self.assertEqual(6, len(invocations))
        self.assertEqual(6, len(written))
        self.assertIn("TimeoutExpired", str(written[-1]))
        self.assertIn("第六轮设备仍存活", str(written[-1]))
        self.assertEqual("1", written[-1][0]["errors"])
        self.assertEqual({"0"}, set(values.values()))
        self.assertFalse(alive[0])

    def test_interrupt_during_cleanup_is_deferred_until_every_scale_restored(self):
        values = dict.fromkeys(gate.ANIMATION_KEYS, "0")
        def settings(*args):
            if args[2] == "get":
                return values[args[4]]
            if args[5] == "0":
                signal.raise_signal(signal.SIGINT)
                signal.raise_signal(signal.SIGTERM)
            values[args[4]] = args[5]
            return ""
        with patch.object(gate, "adb", side_effect=settings), patch.object(gate, "stop_instrumentation"):
            with self.assertRaisesRegex(KeyboardInterrupt, "收尾期间"):
                with gate.normal_motion():
                    pass
        self.assertEqual({"0"}, set(values.values()))

    def test_timeout_and_stop_failure_abort_later_rounds_and_keep_both_errors(self):
        written = []
        def write(tree, *args, **kwargs):
            written.append([(node.attrib.copy(), node.text) for node in tree.getroot().findall("error")])
        with patch.object(gate, "reinstall"), patch.object(gate, "prepare"), \
                patch.object(gate.subprocess, "check_output", return_value=b"37"), \
                patch.object(gate.subprocess, "run", side_effect=subprocess.TimeoutExpired("本轮超时", 2700)) as runner, \
                patch.object(gate, "stop_instrumentation", side_effect=RuntimeError("停止未确认")), \
                patch.object(gate, "report", return_value=(gate.ET.Element("testsuite"), [])), \
                patch.object(gate.ET.ElementTree, "write", new=write):
            with self.assertRaisesRegex(RuntimeError, "停止未确认"):
                gate.run(MagicMock(), (Path("app.apk"), Path("test.apk")), None)
        runner.assert_called_once()
        self.assertEqual(1, len(written))
        self.assertIn("本轮超时", str(written))
        self.assertIn("停止未确认", str(written))

    def test_stop_only_exact_packages_and_rejects_live_malformed_or_missing_state(self):
        header = "ACTIVITY MANAGER RUNNING PROCESSES (dumpsys activity processes)"
        healthy = "PID NAME\n1 init\n2 " + gate.PACKAGE + ".extra"
        for active, processes, fails in ((header, healthy, False), ("", healthy, True),
                                         (header + gate.PACKAGE, healthy, True),
                                         ("Unknown command: instrumentation", healthy, True),
                                         (header, "", True), (header, "PID NAME\nbad", True),
                                         (header, "PID NAME\n2 " + gate.PACKAGE + ":worker", True),
                                         (header, "PID NAME\n2 " + gate.PACKAGE + ".test", True)):
            with self.subTest(active=active, processes=processes), \
                    patch.object(gate, "adb", side_effect=["", "", active, active, processes]) as adb:
                if fails:
                    with self.assertRaisesRegex(RuntimeError, "仪表化停止确认失败"):
                        gate.stop_instrumentation()
                else:
                    gate.stop_instrumentation()
                self.assertEqual([call("shell", "am", "force-stop", gate.PACKAGE + ".test"),
                                  call("shell", "am", "force-stop", gate.PACKAGE)], adb.call_args_list[:2])
                self.assertEqual([call("shell", "dumpsys", "activity", "processes", gate.PACKAGE + ".test"),
                                  call("shell", "dumpsys", "activity", "processes", gate.PACKAGE),
                                  call("shell", "ps", "-A", "-o", "PID,NAME")], adb.call_args_list[2:])

    def test_stop_filtered_queries_accept_external_home_and_independently_reject_each_source(self):
        header = "ACTIVITY MANAGER RUNNING PROCESSES (dumpsys activity processes)\n"
        empty = header + "mHomeProcess: ProcessRecord{abc 200:com.android.launcher/u0a1}"
        healthy = "PID NAME\n1 init\n200 com.android.launcher"
        for first, second, processes, fails in (
                (empty, empty, healthy, False),
                (header + gate.PACKAGE + ".test", empty, healthy, True),
                (empty, header + gate.PACKAGE, healthy, True),
                ("Unknown command: processes", empty, healthy, True),
                (empty, "Unknown command: processes", healthy, True),
                ("", empty, healthy, True), (empty, "", healthy, True),
                (empty, empty, healthy + "\n300 " + gate.PACKAGE + ":isolated", True),
                (empty, empty, healthy + "\n300 " + gate.PACKAGE + ".test:worker", True),
                (empty, empty, healthy + "\n300 " + gate.PACKAGE + ".extra", False),
                (empty, header + gate.PACKAGE + ".extra", healthy, True)):
            with self.subTest(first=first, second=second, processes=processes), \
                    patch.object(gate, "adb", side_effect=["", "", first, second, processes]) as adb:
                if fails:
                    with self.assertRaisesRegex(RuntimeError, "仪表化停止确认失败"):
                        gate.stop_instrumentation()
                else:
                    gate.stop_instrumentation()
                self.assertEqual(5, adb.call_count)

    def test_stop_attempts_second_package_and_reports_transport_failure(self):
        with patch.object(gate, "adb", side_effect=[OSError("停止断连"), "", OSError("读取断连")]) as adb:
            with self.assertRaisesRegex(RuntimeError, "停止断连.*读取断连"):
                gate.stop_instrumentation()
        self.assertIn(call("shell", "am", "force-stop", gate.PACKAGE), adb.call_args_list)

    def test_process_signals_restore_handlers_and_defer_repeated_cleanup_interruptions(self):
        previous = {number: signal.getsignal(number) for number in (signal.SIGINT, signal.SIGTERM)}
        for number in previous:
            with self.subTest(number=number):
                with self.assertRaises(KeyboardInterrupt):
                    with gate.handled_interruptions():
                        signal.raise_signal(number)
                completed = []
                with self.assertRaises(KeyboardInterrupt):
                    with gate.handled_interruptions(defer=True):
                        signal.raise_signal(number)
                        signal.raise_signal(number)
                        completed.append(True)
                self.assertEqual([True], completed)
                self.assertEqual(previous, {item: signal.getsignal(item) for item in previous})

    def test_actual_child_sigterm_restores_mock_device_and_exits_nonzero(self):
        source = '''
import os, signal
from unittest.mock import patch
from scripts import device_gate as gate
values = dict.fromkeys(gate.ANIMATION_KEYS, "0")
def adb(*args):
    if args[2] == "get":
        return values[args[4]]
    values[args[4]] = args[5]
    print(args[4], args[5], flush=True)
    return ""
with patch.object(gate, "adb", side_effect=adb), patch.object(gate, "stop_instrumentation", side_effect=lambda: print("STOPPED", flush=True)):
    with gate.normal_motion():
        signal.raise_signal(signal.SIGTERM)
'''
        result = subprocess.run([sys.executable, "-B", "-c", source], capture_output=True,
                                text=True, encoding="utf-8", timeout=10,
                                env={**os.environ, "PYTHONIOENCODING": "utf-8"})
        self.assertNotEqual(0, result.returncode)
        self.assertIn("KeyboardInterrupt", result.stderr)
        stopped = result.stdout.index("STOPPED")
        for key in gate.ANIMATION_KEYS:
            self.assertGreater(result.stdout.index(key + " 0"), stopped)

    def test_permissions_are_prepared_outside_runner(self):
        for sdk in (31, 37):
            for name, _, _ in gate.rounds(gate.required_cases()):
                with self.subTest(sdk=sdk, name=name), patch.object(gate.subprocess, "check_output") as pm:
                    gate.prepare(name, sdk)
                    granted = set()
                    flags = set()
                    for call in pm.call_args_list:
                        adb, shell, command, action, package, permission, *args = call.args[0]
                        self.assertEqual(["adb", "shell", "pm", gate.PACKAGE], [adb, shell, command, package])
                        if action == "grant":
                            granted.add(permission)
                        elif action == "revoke":
                            granted.remove(permission)
                        else:
                            self.assertEqual("clear-permission-flags", action)
                            self.assertEqual(["user-set", "user-fixed"], args)
                            flags.add(permission)
                    self.assertEqual(sdk >= 33, "android.permission.POST_NOTIFICATIONS" in granted)
                    self.assertEqual(name in ("main", "cameraOnlyGrantRequestsAudioAndReportsDenial"),
                                     "android.permission.CAMERA" in granted)
                    self.assertEqual(name == "main", "android.permission.RECORD_AUDIO" in granted)
                    self.assertEqual(2 if sdk >= 33 else 0, len(flags))

    def test_success_requires_terminal_status_and_matching_case(self):
        suite, problems = gate.report("main", self.success, self.expected, 0)
        self.assertEqual([], problems)
        self.assertEqual("sample", suite.find("testcase").get("name"))
        self.assertEqual(["1", "0", "0", "0"], [suite.get(k) for k in ("tests", "failures", "errors", "skipped")])

    def test_permission_timeout_includes_window_and_button_in_xml_and_console(self):
        case = gate.PERMISSIONS[0]
        owner, method = case.split("#")
        detail = "系统权限弹窗按钮未出现：可见窗口和权限节点：[com.google.android.permissioncontroller, 文本=不允许]"
        raw = (record(method, 1) + "INSTRUMENTATION_STATUS: stack=" + detail + "\n" + record(method, -2))
        suite, problems = gate.report(method, raw.replace("ExampleTest", owner), {case}, 0)
        self.assertEqual("1", suite.get("failures"))
        self.assertEqual(detail, suite.find("testcase/failure").get("message"))
        self.assertIn(detail, "\n".join(problems))

    def test_failure_error_ignored_and_assumption_are_fatal(self):
        for code, key in ((-1, "errors"), (-2, "failures"), (-3, "skipped"), (-4, "skipped"), (9, "errors")):
            with self.subTest(code=code):
                raw = record("sample", 1) + record("sample", code) + self.end
                suite, problems = gate.report("main", raw, self.expected, 0)
                self.assertTrue(problems)
                self.assertEqual("1", suite.get(key))

    def test_empty_missing_truncated_crashed_and_swapped_are_fatal(self):
        for raw in ("", self.end, record("sample", 1) + self.end, self.success.replace("sample", "other"),
                    self.success.replace("numtests=1", "numtests=2"), self.success.replace("-1", "0"),
                    "INSTRUMENTATION_RESULT: shortMsg=Process crashed.\n" + self.success):
            with self.subTest(raw=raw):
                suite, problems = gate.report("main", raw, self.expected, 0)
                self.assertTrue(problems)
                self.assertEqual("1", suite.get("errors"))
        self.assertTrue(gate.report("main", self.success, self.expected, 1)[1])

    def test_duplicate_cannot_replace_another_method(self):
        raw = (record("sample", 1, 2) + record("sample", 0, 2)) * 2 + self.end.replace("1 test", "2 tests")
        _, problems = gate.report("main", raw, self.expected | {"ExampleTest#missing"}, 0)
        self.assertIn("ExampleTest#missing", str(problems))
        self.assertIn("ExampleTest#sample", str(problems))
