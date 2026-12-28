# @projectName DuskMVX.scripts.tests
# @author Lzq
# @date Created by Lzq on 2026/12/28 09:30
# @version 2.11.5
# @description 验证已确认限流的有限退避与其它构建失败的退出码。
"""离线复现持续集成的 Maven Central 429 故障。"""

import unittest
from pathlib import Path
from unittest.mock import Mock

from scripts import gradle_ci_retry as retry

CENTRAL = "https://repo.maven.apache.org/maven2/group/artifact/version/file.jar"
FAILURE = f"""FAILURE: Build failed with an exception.

* What went wrong:
Execution failed for task ':dusk:testDebugUnitTest'.
> Could not resolve all files for configuration ':dusk:debugUnitTestRuntimeClasspath'.
   > Could not download file.jar
      > Could not get resource '{CENTRAL}'.
         > Could not GET '{CENTRAL}'.
            > Received status code 429 from server: Too Many Requests

* Try:
> Run with --info or --debug option to get more log output.
"""


class GradleRetryTest(unittest.TestCase):
    def test_plain_console_is_default_for_dependency_report(self):
        root = Path(__file__).resolve().parents[2]
        args = ["-p", "scripts/fixtures/consumer-runtime-observe", "dependencies",
                "--configuration", "debugRuntimeClasspath", "--no-daemon"]
        command = retry.gradle_command(root, args)
        self.assertEqual([(root / "gradlew").as_posix(), "--console=plain", *args], command[1:])

    def test_explicit_console_option_is_forwarded_once(self):
        root = Path(__file__).resolve().parents[2]
        for console in (["--console=plain"], ["--console", "verbose"], ["--console"]):
            with self.subTest(console=console):
                args = ["dependencies", *console]
                self.assertEqual([(root / "gradlew").as_posix(), *args], retry.gradle_command(root, args)[1:])

    def test_console_argument_after_option_terminator_keeps_default(self):
        root = Path(__file__).resolve().parents[2]
        args = ["--", "task", "--console=plain"]
        self.assertEqual([(root / "gradlew").as_posix(), "--console=plain", *args], retry.gradle_command(root, args)[1:])

    def test_actual_gradle_format_and_inline_status(self):
        self.assertTrue(retry.is_central_rate_limit(FAILURE.splitlines()))
        inline = FAILURE.replace(".\n            > Received status code", ". Received status code")
        self.assertTrue(retry.is_central_rate_limit(inline.replace("repo.maven.apache.org", "repo1.maven.org").splitlines()))

    def test_other_http_errors_mirrors_and_mixed_failures_are_final(self):
        other = (
            FAILURE.replace("429", "503"),
            FAILURE.replace("repo.maven.apache.org", "repo.maven.apache.org.invalid"),
            FAILURE.replace("repo.maven.apache.org", "dl.google.com"),
            FAILURE.replace("429", "4290"),
            FAILURE.replace("* Try:", "   > Could not find dependency\n* Try:"),
            FAILURE + "\n* What went wrong:\nExecution failed for task ':dusk:lintDebug'.\n> Lint found errors\n",
            "Test FAILED with AssertionError\n" + CENTRAL + "\nReceived status code 429 from server",
        )
        for log in other:
            with self.subTest(log=log):
                runner, sleep = Mock(return_value=(17, log.splitlines())), Mock()
                self.assertEqual(17, retry.run(["gradlew"], runner, sleep))
                runner.assert_called_once()
                sleep.assert_not_called()

    def test_retries_twice_and_propagates_last_exit_code(self):
        runner = Mock(side_effect=[(1, FAILURE.splitlines()), (2, FAILURE.splitlines()), (17, FAILURE.splitlines())])
        sleep = Mock()
        command = ["gradlew", ":dusk:testDebugUnitTest", "--stacktrace"]
        self.assertEqual(17, retry.run(command, runner, sleep))
        self.assertEqual([15, 45], [call.args[0] for call in sleep.call_args_list])
        self.assertEqual([(command,)] * 3, [call.args for call in runner.call_args_list])

    def test_one_retry_recovers_and_success_never_retries(self):
        runner = Mock(side_effect=[(1, FAILURE.splitlines()), (0, FAILURE.splitlines())])
        sleep = Mock()
        self.assertEqual(0, retry.run(["gradlew"], runner, sleep))
        self.assertEqual(2, runner.call_count)
        sleep.assert_called_once_with(15)
