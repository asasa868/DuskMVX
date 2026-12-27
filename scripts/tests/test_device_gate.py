# @projectName DuskMVX.scripts.tests
# @author Lzq
# @date Created by Lzq on 2026/12/27
# @version 2.11.3
# @description 分轮设备门禁与报告完整性回归。

from collections import Counter
from pathlib import Path
import re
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

    def test_each_permission_starts_with_a_new_pair_and_main_reuses_last_pair(self):
        apks = (Path("app.apk"), Path("test.apk"))
        order = []
        with patch.object(gate, "reinstall", side_effect=lambda *args: order.append(args)), \
                patch.object(gate, "prepare", side_effect=lambda name, sdk: order.append(name)), \
                patch.object(gate.subprocess, "check_output", return_value=b"31"), \
                patch.object(gate.subprocess, "run") as runner, \
                patch.object(gate, "report", return_value=(gate.ET.Element("testsuite"), [])), \
                patch.object(gate.ET.ElementTree, "write"), patch("builtins.print"):
            gate.run(MagicMock(), apks, "device")
        expected = []
        for case in gate.PERMISSIONS:
            expected.extend([(apks, "device"), case.split("#")[1]])
        self.assertEqual(expected + ["main"], order)
        self.assertEqual(5, runner.call_count)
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
        replies = ["emulator-5554", "", "", "Success", "Failure", "package:" + gate.PACKAGE, "Success"]
        with patch.object(Path, "is_file", return_value=True), patch.object(Path, "mkdir"), \
                patch.object(gate, "adb", side_effect=replies) as adb, patch("builtins.print"), \
                patch.object(gate.subprocess, "check_output", return_value=b"37"), \
                patch.object(gate.subprocess, "run") as runner:
            with self.assertRaisesRegex(RuntimeError, "安装失败"):
                gate.main(Path("reports"), Path("apk"), None)
            runner.assert_not_called()
            self.assertEqual(call("uninstall", gate.PACKAGE), adb.call_args)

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
        self.assertEqual(5, len(rounds))
        self.assertEqual(Counter(cases), Counter(case for _, batch, _ in rounds for case in batch))
        self.assertEqual(("notClass", ",".join((gate.LIVE, *gate.PERMISSIONS))), rounds[-1][2])
        for _, batch, selector in rounds[:-1]:
            self.assertEqual(("class",), selector[:1])
            self.assertEqual({selector[1]}, batch)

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
