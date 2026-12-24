# @projectName DuskMVX.scripts.tests
# @author Lzq
# @date Created by Lzq on 2026/12/24 13:10
# @version 2.11.0
# @description 验证回收站助手的正常、幂等、失败保留与 Windows 强制回收脚本
"""确认临时目录和文件进入系统回收站，回收不可用时保留原路径而不永久删除。"""
import base64
import os
from pathlib import Path
import re
import unittest
from unittest import mock
from urllib.parse import quote

from scripts import recycle as recycle_module
from scripts.recycle import RecycledTemporaryDirectory, recycle
from scripts.tests.recycle_case import RecycledTestCase


class RecycleTest(unittest.TestCase):
    def test_directory_and_file_are_recycled(self):
        with RecycledTemporaryDirectory(prefix="duskmvx-recycle-") as directory:
            base = Path(directory)
            nested = base / "nested"
            nested.mkdir()
            (nested / "report.txt").write_text("证据", encoding="utf-8")
            recycle(nested)
            self.assertFalse(nested.exists())

            single = base / "single.txt"
            single.write_text("证据", encoding="utf-8")
            recycle(single)
            self.assertFalse(single.exists())

    def test_missing_path_is_idempotent(self):
        with RecycledTemporaryDirectory(prefix="duskmvx-recycle-") as directory:
            missing = Path(directory) / "missing"
            recycle(missing)
            recycle(missing)
            self.assertFalse(missing.exists())

    def test_unavailable_recycle_bin_keeps_original_path(self):
        with RecycledTemporaryDirectory(prefix="duskmvx-recycle-") as directory:
            target = Path(directory) / "keep.txt"
            target.write_text("保留", encoding="utf-8")
            with mock.patch.object(recycle_module, "_platform", return_value="windows"), \
                    mock.patch.object(recycle_module.shutil, "which", return_value=None):
                with self.assertRaises(OSError):
                    recycle(target)
            self.assertTrue(target.exists())
            self.assertEqual("保留", target.read_text(encoding="utf-8"))

    def test_recycled_temporary_directory_cleanup_removes_path(self):
        temporary = RecycledTemporaryDirectory(prefix="duskmvx-recycle-")
        path = Path(temporary.name)
        self.assertTrue(path.is_dir())

        temporary.cleanup()
        temporary.cleanup()

        self.assertFalse(path.exists())


class RecycledCaseTest(unittest.TestCase):
    def test_case_directories_are_isolated_and_staging_is_recycled_after_class(self):
        """类级暂存只回收一次：用例目录各自独占，类结束后整棵暂存树进入回收站。"""
        observed = {}

        class SampleCase(RecycledTestCase):
            def setUp(self):
                self.first = self.temporary_directory("duskmvx-staging-check-")

            def test_first(self):
                self.assertTrue(self.first.is_dir())
                observed["staging"] = Path(self.staging.name)
                observed["first"] = self.first

            def test_second(self):
                observed["second"] = self.first

        result = unittest.TestResult()
        unittest.TestLoader().loadTestsFromTestCase(SampleCase).run(result)

        self.assertTrue(result.wasSuccessful(), result.errors + result.failures)
        self.assertEqual(2, result.testsRun)
        self.assertNotEqual(observed["first"], observed["second"])
        self.assertTrue(observed["first"].is_relative_to(observed["staging"]))
        self.assertFalse(observed["staging"].exists())


class LinuxFallbackTest(unittest.TestCase):
    def test_missing_recycle_tools_move_to_xdg_trash_with_restore_info(self):
        """没有 gio 与 trash-put 时移入 XDG 回收站目录并写入恢复信息，不做永久删除。"""
        with RecycledTemporaryDirectory(prefix="duskmvx-recycle-") as directory:
            data = Path(directory) / "data"
            target = Path(directory) / "keep"
            target.mkdir()
            (target / "report.txt").write_text("证据", encoding="utf-8")
            with mock.patch.dict(os.environ, {"XDG_DATA_HOME": str(data)}), \
                    mock.patch.object(recycle_module, '_platform', return_value='linux'), \
                    mock.patch.object(recycle_module.shutil, 'which', return_value=None):
                recycle(target)
                recycle(target)

            files = list((data / "Trash/files").iterdir())
            infos = list((data / "Trash/info").iterdir())
            self.assertFalse(target.exists())
            self.assertEqual(["report.txt"], [path.name for path in files[0].iterdir()])
            self.assertEqual(files[0].name + ".trashinfo", infos[0].name)
            self.assertIn("Path=" + quote(str(target.absolute())), infos[0].read_text(encoding="utf-8"))
            self.assertIn("[Trash Info]", infos[0].read_text(encoding="utf-8"))
            self.assertTrue((files[0] / "report.txt").is_file())


class WindowsRecycleScriptTest(unittest.TestCase):
    """Windows 经 IFileOperation 强制送入系统回收站；SendToRecycleBin 在 SSH 等非交互会话会被静默降级为永久删除。"""

    def setUp(self):
        # 用例自身的文件作为目标：回收入口被替换成桩，任何情况下都不会真的删除。
        self.target = Path(__file__).resolve()
        patches = [mock.patch.object(recycle_module, '_platform', return_value='windows'),
                   mock.patch.object(recycle_module.shutil, 'which', return_value='C:/shell/powershell.exe')]
        for item in patches:
            item.start()
            self.addCleanup(item.stop)

    def recycle_with_result(self, code):
        """以指定退出码运行回收入口，返回入口收到的命令列表。"""
        commands = []

        def fake_run(command):
            commands.append(command)
            return code

        with mock.patch.object(recycle_module, '_run_quiet', side_effect=fake_run):
            with self.assertRaisesRegex(OSError, '系统回收站不可用'):
                recycle(self.target)
        self.assertTrue(self.target.is_file())
        return commands

    def test_script_requires_recycle_bin_and_never_uses_silent_delete(self):
        commands = self.recycle_with_result(0)

        self.assertEqual(['powershell', 'pwsh'], [command[0] for command in commands])
        script = base64.b64decode(commands[0][-1]).decode('utf-16-le')
        self.assertEqual(['-NoProfile', '-NonInteractive', '-EncodedCommand'], commands[0][1:4])
        # FOFX_RECYCLEONDELETE 与 FOFX_EARLYFAILURE：只送回收站，遇到错误即停止。
        self.assertIn('SetOperationFlags(0x20000000u | 0x00080000u | 0x00100000u | 0x0400u | 0x0010u | 0x0004u)', script)
        self.assertIn('operation.PerformOperations();', script)
        self.assertIn("[DuskStrictRecycle]::Send('" + str(self.target).replace("'", "''") + "')", script)
        for forbidden in ('SendToRecycleBin', 'Microsoft.VisualBasic', 'Remove-Item', 'DeleteDirectory', 'DeleteFile'):
            self.assertNotIn(forbidden, script)
        # 兼容 Windows PowerShell 5.1 自带的 C# 5 编译器。
        self.assertNotIn('out var', script)
        self.assertNotIn('$"', script)

    def test_path_with_quotes_is_passed_as_literal(self):
        target = Path("/dusk/O'Brien build's/candidate-repository")
        command = recycle_module.windows_recycle_command('powershell', target)
        script = base64.b64decode(command[-1]).decode('utf-16-le')
        lines = script.splitlines()
        self.assertEqual("'@", lines[-4])
        self.assertEqual("[DuskStrictRecycle]::Send('/dusk/O''Brien build''s/candidate-repository')", lines[-3])
        self.assertEqual("if (Test-Path -LiteralPath '/dusk/O''Brien build''s/candidate-repository') { exit 4 }", lines[-2])
        self.assertEqual("exit 0", lines[-1])

    def test_failing_recycle_entrance_keeps_original_path(self):
        commands = self.recycle_with_result(1)

        # 两个候选入口各尝试一次，都失败后才报错。
        self.assertEqual(['powershell', 'pwsh'], [command[0] for command in commands])


class WindowsSourceParityTest(unittest.TestCase):
    def test_gradle_helper_embeds_the_same_strict_recycle_source(self):
        """buildSrc 与 scripts 两处内嵌同一份强制回收实现，任一处改动都必须同步。"""
        helper = Path(__file__).resolve().parents[2] / "buildSrc/src/main/java/BuildRecycle.kt"
        match = re.search(r'private val windowsRecycleSource = """(.*?)\n"""', helper.read_text(encoding="utf-8"), re.S)

        self.assertIsNotNone(match, "BuildRecycle.kt 中未找到内嵌的回收实现")
        self.assertEqual(recycle_module.WINDOWS_RECYCLE_SOURCE.strip(), match.group(1).strip())


if __name__ == "__main__":
    unittest.main()
