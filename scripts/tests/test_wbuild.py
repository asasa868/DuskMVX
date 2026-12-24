"""构建转发边界的离线回归，不调用构建机或执行真实构建。"""
import base64
import contextlib
import importlib.util
import io
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tarfile
import unittest
from unittest import mock
import uuid

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("duskmvx_wbuild", ROOT / "scripts" / "wbuild.py")
wbuild = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(wbuild)


class EvidenceDirectory:
    """保留离线夹具供验收检查，避免测试清理永久删除文件。"""

    def __init__(self, prefix="fixture-"):
        path = ROOT / "build/reports/wbuild-script-fixtures" / (prefix + uuid.uuid4().hex)
        path.mkdir(parents=True)
        self.name = str(path)

    def __enter__(self):
        return self.name

    def __exit__(self, *_):
        return False


class SourceBoundaryTest(unittest.TestCase):
    def test_source_and_wrapper_files_are_included(self):
        for name in ("app/src/main/App.kt", "gradle/wrapper/gradle-wrapper.jar", "gradlew.local", "scripts/Invoke-Wbuild.ps1"):
            with self.subTest(name=name):
                self.assertTrue(wbuild.include_source(name))

    def test_caches_local_settings_and_signing_files_are_excluded(self):
        names = (".git/config", ".idea/misc.xml", "app/build/classes/A.class", "auto-service-ksp/bin/A.class",
                 ".gradle/cache.bin", "local.properties", ".env.production", ".ENV.production", "signing/release.jks",
                 ".claude/workflow/evidence/run/screen.png", ".claude/workflow/说明.md",
                 "examples/app/.claude/settings.json", ".codegraph/codegraph.db",
                 "signing/release.KEY", "signing/secring.gpg", "nested/.wbuild/config")
        for name in names:
            with self.subTest(name=name):
                self.assertFalse(wbuild.include_source(name))

    def test_common_secret_material_is_not_synchronized(self):
        for name in ("signing/private.pem", "credentials.properties", "Credentials.properties", "secrets.properties", "key.properties"):
            with self.subTest(name=name):
                self.assertFalse(wbuild.include_source(name))

    def test_remote_root_rejects_drive_root_relative_unc_and_parent_paths(self):
        for value in ("C:/", "C:/dev", "relative/project", "C:/dev/../other", "//server/share/project"):
            with self.subTest(value=value):
                with self.assertRaises(ValueError):
                    wbuild.validate_root(value)

    def test_remote_root_and_powershell_quoting_preserve_spaces(self):
        value = "C:/dev/Dusk workspace"
        self.assertEqual(value, wbuild.validate_root(value))
        self.assertEqual("'C:/dev/O''Brien workspace'", wbuild.ps_string("C:/dev/O'Brien workspace"))

    def test_remote_output_is_decoded_as_utf8_and_undecodable_bytes_do_not_abort(self):
        """构建机输出按 UTF-8 解码；无法解码的字节以替换符记录，不中断转发。"""
        with EvidenceDirectory(prefix="output ") as directory:
            log = Path(directory) / "session.log"
            script = Path(directory) / "emit.py"
            script.write_text(
                "import sys\n"
                "sys.stdout.buffer.write('远端快照：C:/dev/构建目录\\n'.encode('utf-8') + bytes([0xff, 0x0a]))\n",
                encoding="utf-8")

            with contextlib.redirect_stdout(io.StringIO()) as captured:
                code = wbuild.run([sys.executable, str(script)], log, dict(os.environ))

            self.assertEqual(0, code)
            self.assertIn("远端快照：C:/dev/构建目录\n", captured.getvalue())
            self.assertIn("\ufffd\n", captured.getvalue())
            self.assertIn(captured.getvalue(), log.read_text(encoding="utf-8"))


class ForwardingTest(unittest.TestCase):
    def setUp(self):
        self.directory = EvidenceDirectory(prefix="forwarding ")
        self.root = Path(self.directory.name) / "project with spaces"
        (self.root / "scripts").mkdir(parents=True)
        (self.root / "app/src/main").mkdir(parents=True)
        (self.root / "app/src/main/App.kt").write_text("源码", encoding="utf-8")
        (self.root / "local.properties").write_text("虚构本机值", encoding="utf-8")
        (self.root / "signing").mkdir()
        (self.root / "signing/release.jks").write_bytes(b"fake signing file")
        self.win = Path(self.directory.name) / "win entry"
        self.win.write_text("离线占位", encoding="utf-8")
        self.environment = mock.patch.dict(os.environ, {
            "WBUILD_WIN": str(self.win), "WBUILD_ROOT": "C:/dev/Dusk workspace",
            "WBUILD_HOST": "isolated-host", "WBUILD_LOG": str(self.root / "logs/session.log")
        })
        self.environment.start()
        self.addCleanup(self.environment.stop)
        # 测试以未设置保留天数变量为默认起点，各用例再按需显式注入。
        os.environ.pop("WBUILD_SNAPSHOT_KEEP_DAYS", None)
        patch = mock.patch.object(wbuild, "__file__", str(self.root / "scripts/wbuild.py"))
        patch.start()
        self.addCleanup(patch.stop)
        self.calls = []
        self.uploads = []
        self.remote_code = 0
        self.copy_code = 0
        self.create_code = 0
        self.prune_code = 0
        self.archive_member = "dawn/build/reports/result.txt"
        self.archive_type = tarfile.REGTYPE

    def fake_run(self, command, log, environment):
        self.calls.append(command)
        self.assertEqual(str(log), environment["WBUILD_LOG"])
        if command[0] == str(self.win):
            if "New-Item" in command[1]:
                return self.create_code
            if "-EncodedCommand" in command[1]:
                return self.prune_code
            return self.remote_code
        self.assertEqual("scp", command[0])
        if command[2].endswith("source.tgz"):
            with tarfile.open(command[2], "r:gz") as archive:
                self.uploads.append(archive.getnames())
            return 0
        if self.copy_code:
            return self.copy_code
        with tarfile.open(command[-1], "w:gz") as archive:
            payload = b"result"
            member = tarfile.TarInfo(self.archive_member)
            member.type = self.archive_type
            member.size = len(payload) if member.isfile() else 0
            archive.addfile(member, io.BytesIO(payload) if member.isfile() else None)
            api_baselines = {"dusk/api/dusk.api": ("dusk", "dusk.api"),
                             "dusk-ui/api/dusk-ui.api": ("dusk-ui", "dusk-ui.api")}
            if self.archive_member in api_baselines:
                module, baseline = api_baselines[self.archive_member]
                directory = tarfile.TarInfo(module + "/api")
                directory.type = tarfile.DIRTYPE
                archive.addfile(directory)
                extracted = tarfile.TarInfo(module + "/build/abi/generated/" + baseline)
                extracted.size = len(payload)
                archive.addfile(extracted, io.BytesIO(payload))
        return 0

    def invoke(self, arguments):
        with mock.patch.object(wbuild, "run", side_effect=self.fake_run), contextlib.redirect_stdout(io.StringIO()):
            return wbuild.main(arguments)

    def forwarded(self, execution):
        encoded = re.search(r"-ArgumentsBase64 '([^']+)'", execution).group(1)
        return json.loads(base64.b64decode(encoded))

    def test_credential_properties_are_rejected_before_network_or_log_creation(self):
        value = "FICTIONAL_REJECTED_VALUE_73a5e1"
        declarations = (
            ["-PpublishPassword=" + value], ["-Dauth.token=" + value],
            ["-PpublishUsername=" + value], ["-Papi_key=" + value],
            ["-Dsigning.passphrase=" + value], ["-Dorg.gradle.project.privateKey=" + value],
            ["-P", "publishPassword=" + value], ["-D", "auth.secret=" + value],
            ["--project-prop", "publishUsername=" + value],
            ["--system-prop=access_token=" + value],
            ["--project-prop=repository.credentials.password=" + value],
        )
        for options in declarations:
            with self.subTest(options=options), contextlib.redirect_stderr(io.StringIO()) as errors:
                self.assertEqual(2, self.invoke(["help", *options]))
                self.assertNotIn(value, errors.getvalue())
                self.assertNotIn(base64.b64encode(value.encode()).decode(), errors.getvalue())
        self.assertEqual([], self.calls)
        self.assertEqual([], self.uploads)
        self.assertFalse((self.root / "logs").exists())
        self.assertFalse((self.root / "build").exists())

    def test_rejection_preserves_existing_log_and_never_records_rejected_value(self):
        value = "FICTIONAL_REJECTED_LOG_VALUE_349f6a"
        log = self.root / "logs/session.log"
        log.parent.mkdir(parents=True)
        log.write_text("既有安全日志\n", encoding="utf-8")
        with contextlib.redirect_stderr(io.StringIO()) as errors:
            self.assertEqual(2, self.invoke(["help", "-PpublishPassword=" + value]))
        self.assertEqual("既有安全日志\n", log.read_text(encoding="utf-8"))
        self.assertNotIn(value, errors.getvalue())
        self.assertEqual([], self.calls)

    def test_credentials_require_one_explicit_well_formed_and_exactly_matching_sentinel(self):
        sentinel = "SENTINEL_DUSKMVX_TEST_26ab42cd"
        scenarios = (
            ["-PpublishPassword=" + sentinel],
            ["-PcredentialSentinel=" + sentinel, "-PpublishPassword=" + sentinel + "_different"],
            ["-PcredentialSentinel=" + sentinel, "-PpublishPassword="],
            ["-PcredentialSentinel=" + sentinel, "-PcredentialSentinel=" + sentinel],
            ["-DcredentialSentinel=" + sentinel, "-PpublishPassword=" + sentinel],
            ["-PcredentialSentinel=FICTIONAL_BUT_NOT_RESERVED", "-PpublishPassword=FICTIONAL_BUT_NOT_RESERVED"],
            ["-PcredentialSentinel="],
        )
        for options in scenarios:
            with self.subTest(options=options), contextlib.redirect_stderr(io.StringIO()):
                self.assertEqual(2, self.invoke(["help", *options]))
        self.assertEqual([], self.calls)
        self.assertFalse((self.root / "logs").exists())

    def test_explicit_fictional_sentinel_allows_matching_credential_test_values(self):
        sentinel = "SENTINEL_DUSKMVX_TEST_26ab42cd"
        arguments = [":dawn:verifyCandidate", "-PcredentialSentinel=" + sentinel,
                     "-PpublishUsername=" + sentinel, "-PpublishPassword=" + sentinel,
                     "-D", "auth.token=" + sentinel, "--project-prop", "repository.secret=" + sentinel]

        self.assertEqual(0, self.invoke(arguments))

        execution = next(call[1] for call in self.calls if call[0] == str(self.win) and "ArgumentsBase64" in call[1])
        self.assertEqual(arguments, self.forwarded(execution)["arguments"])
        self.assertEqual(1, len(self.uploads))

    def test_property_values_mentioning_credentials_keep_normal_argument_passthrough(self):
        arguments = ["help", "-Pmessage=password token secret are literal words", '-Pquoted="value with spaces"']

        self.assertEqual(0, self.invoke(arguments))

        execution = next(call[1] for call in self.calls if call[0] == str(self.win) and "ArgumentsBase64" in call[1])
        self.assertEqual(arguments, self.forwarded(execution)["arguments"])

    def test_arguments_with_spaces_quotes_and_unicode_round_trip(self):
        arguments = [":app:assembleDebug", "-Pmessage=路径 包含空格", '-Pquoted="value with spaces"', "-Powner=O'Brien"]
        self.assertEqual(0, self.invoke(arguments))
        execution = next(call[1] for call in self.calls if call[0] == str(self.win) and "ArgumentsBase64" in call[1])
        self.assertEqual(arguments, self.forwarded(execution)["arguments"])
        self.assertIn("Set-Location -LiteralPath", execution)
        self.assertIn("C:/dev/Dusk workspace/snapshots/", execution)
        self.assertNotIn("install", execution.lower())

    def test_forwarded_command_line_encodes_arguments_for_direct_java_launch(self):
        arguments = [":app:assembleDebug", "-Pmessage=路径 包含空格", '-Pquoted="value with spaces"',
                     "-Powner=O'Brien", "-Ptrailing=C:\\dir with space\\", 'a\\"b']
        self.assertEqual(0, self.invoke(arguments))
        execution = next(call[1] for call in self.calls if call[0] == str(self.win) and "ArgumentsBase64" in call[1])
        snapshot = re.search(r"-Snapshot '([^']+)'", execution).group(1)

        payload = self.forwarded(execution)

        self.assertEqual(arguments, payload["arguments"])
        self.assertEqual(
            wbuild.windows_command_line(["-jar", snapshot + "/gradle/wrapper/gradle-wrapper.jar", *arguments]),
            payload["commandLine"])
        self.assertNotIn("ArgumentsBase64", payload["commandLine"])

    def test_property_values_that_mention_install_are_forwarded_without_installing(self):
        arguments = ["help", "-Psample=:app:installDebug"]
        self.assertEqual(0, self.invoke(arguments))
        execution = next(call[1] for call in self.calls if call[0] == str(self.win) and "ArgumentsBase64" in call[1])
        self.assertEqual(arguments, self.forwarded(execution)["arguments"])

    def test_source_archive_excludes_private_files_and_symlink_targets(self):
        (self.root / ".claude/workflow/evidence/run").mkdir(parents=True)
        (self.root / ".claude/workflow/evidence/run/screen.png").write_bytes(b"fake screenshot")
        (self.root / ".codegraph").mkdir()
        (self.root / ".codegraph/codegraph.db").write_bytes(b"fake index")
        outside = Path(self.directory.name) / "outside-secret"
        outside.write_text("不可同步", encoding="utf-8")
        (self.root / "linked-secret").symlink_to(outside)
        self.assertEqual(0, self.invoke(["help"]))
        names = self.uploads[0]
        self.assertIn("app/src/main/App.kt", names)
        self.assertNotIn("local.properties", names)
        self.assertNotIn("signing/release.jks", names)
        self.assertNotIn("linked-secret", names)
        self.assertNotIn("logs/session.log", names)
        self.assertNotIn(".claude/workflow/evidence/run/screen.png", names)
        self.assertNotIn(".codegraph/codegraph.db", names)

    def test_source_archive_is_retained_and_bound_to_manifest_and_remote_hash_check(self):
        self.assertEqual(0, self.invoke(["help"]))
        artifact = next((self.root / "build/wbuild").iterdir())
        archive = artifact / "source.tgz"
        manifest = json.loads((artifact / "source-manifest.json").read_text(encoding="utf-8"))
        self.assertEqual(wbuild.hashlib.sha256(archive.read_bytes()).hexdigest(), manifest["archiveSha256"])
        with tarfile.open(archive, "r:gz") as source:
            for member in source.getmembers():
                self.assertEqual(wbuild.hashlib.sha256(source.extractfile(member).read()).hexdigest(), manifest["files"][member.name])
                self.assertFalse(member.name.startswith("build/"))
        execution = next(call[1] for call in self.calls if call[0] == str(self.win) and "ArgumentsBase64" in call[1])
        self.assertIn("Get-FileHash -LiteralPath source.tgz -Algorithm SHA256", execution)
        self.assertIn(manifest["archiveSha256"], execution)

    def test_each_run_uses_new_snapshot_and_never_reuses_stale_sources(self):
        self.assertEqual(0, self.invoke(["help"]))
        (self.root / "app/src/main/App.kt").rename(self.root / "app/src/main/Renamed.kt")
        self.assertEqual(0, self.invoke(["help"]))
        self.assertIn("app/src/main/App.kt", self.uploads[0])
        self.assertNotIn("app/src/main/App.kt", self.uploads[1])
        self.assertIn("app/src/main/Renamed.kt", self.uploads[1])
        creates = [call[1] for call in self.calls if call[0] == str(self.win) and "New-Item" in call[1]]
        self.assertEqual(2, len(set(creates)))
        self.assertTrue(all("Remove-Item" not in item and "Test-Path" in item for item in creates))

    def test_remote_failure_exit_code_is_not_overwritten_by_report_copy(self):
        self.remote_code = 37
        self.assertEqual(37, self.invoke([":dawn:testDebugUnitTest"]))
        self.assertTrue(list((self.root / "build/wbuild").glob("*/reports.tgz")))

    def test_report_transfer_failure_is_nonzero_and_never_promotes_partial_package(self):
        self.copy_code = 23
        self.assertEqual(23, self.invoke([":app:assembleDebug"]))
        self.assertFalse(list((self.root / "build/wbuild").glob("*/reports.tgz")))
        self.assertFalse(list((self.root / "build/wbuild").rglob("*.part")))

    def test_additional_module_reports_are_returned_as_verification_evidence(self):
        for module in ("examples/modules/app", "examples/modules/login", "examples/modules/main-compose", "buildSrc",
                       "examples/wanandroid/app", "examples/wanandroid/core", "examples/wanandroid/ui-modules",
                       "scripts/api-metadata", "scripts/fixtures/consumer-ui-core"):
            with self.subTest(module=module):
                self.archive_member = module + "/build/reports/result.txt"
                self.assertEqual(0, self.invoke(["help"]))
                artifacts = list((self.root / "build/wbuild").glob("*/" + self.archive_member))
                self.assertEqual(1, len(artifacts))
                self.assertEqual(b"result", artifacts[0].read_bytes())

    def test_create_failure_does_not_upload_or_execute(self):
        self.create_code = 19
        self.assertEqual(19, self.invoke(["help"]))
        self.assertEqual(1, len(self.calls))
        self.assertIn("退出码=19", (self.root / "logs/session.log").read_text(encoding="utf-8"))

    def test_dusk_artifacts_and_api_baseline_are_returned(self):
        for path in ("dusk/build/reports/result.txt", "dusk/api/dusk.api"):
            with self.subTest(path=path):
                self.archive_member = path
                self.assertEqual(0, self.invoke([":dusk:verifyCandidate"]))
                self.assertTrue(list((self.root / "build/wbuild").glob("*/" + path)))

    def test_dusk_ui_artifacts_and_api_baseline_are_returned(self):
        for path in ("dusk-ui/build/reports/result.txt", "dusk-ui/api/dusk-ui.api"):
            with self.subTest(path=path):
                self.archive_member = path
                self.assertEqual(0, self.invoke([":dusk-ui:verifyCandidate"]))
                self.assertTrue(list((self.root / "build/wbuild").glob("*/" + path)))

    def test_ui_api_update_promotes_only_verified_remote_baseline(self):
        self.archive_member = "dusk-ui/api/dusk-ui.api"
        self.assertEqual(0, self.invoke([":dusk-ui:duskApiUpdate"]))
        self.assertEqual(b"result", (self.root / "dusk-ui/api/dusk-ui.api").read_bytes())

    def test_missing_remote_ui_api_never_overwrites_existing_baseline(self):
        baseline = self.root / "dusk-ui/api/dusk-ui.api"
        baseline.parent.mkdir(parents=True)
        baseline.write_bytes(b"existing ui baseline")
        with self.assertRaises(ValueError):
            self.invoke([":dusk-ui:duskApiUpdate"])
        self.assertEqual(b"existing ui baseline", baseline.read_bytes())

    def test_starter_reports_are_returned(self):
        for path in ("examples/starter/app/build/test-results/result.xml",
                     "examples/starter/app/build/outputs/androidTest-results/connected/debug/test.xml"):
            with self.subTest(path=path):
                self.archive_member = path
                self.assertEqual(0, self.invoke(["help"]))
                self.assertTrue(list((self.root / "build/wbuild").glob("*/" + path)))

    def test_consumer_2_5_report_paths_are_returned(self):
        for path in ("scripts/fixtures/consumer-2.5/build/reports/result.txt",
                     "scripts/fixtures/consumer-2.5/build/test-results/result.xml"):
            with self.subTest(path=path):
                self.archive_member = path
                self.assertEqual(0, self.invoke(["help"]))
                self.assertTrue(list((self.root / "build/wbuild").glob("*/" + path)))

    def test_consumer_2_6_report_paths_are_returned(self):
        for path in ("scripts/fixtures/consumer-2.6/build/reports/result.txt",
                     "scripts/fixtures/consumer-2.6/build/test-results/result.xml",
                     "scripts/fixtures/consumer-2.6/build/outputs/androidTest-results/connected/debug/test.xml"):
            with self.subTest(path=path):
                self.archive_member = path
                self.assertEqual(0, self.invoke(["help"]))
                self.assertTrue(list((self.root / "build/wbuild").glob("*/" + path)))

    def test_consumer_2_7_report_paths_are_returned(self):
        for path in ("scripts/fixtures/consumer-2.7/build/reports/result.txt",
                     "scripts/fixtures/consumer-2.7/build/test-results/result.xml",
                     "scripts/fixtures/consumer-2.7/build/outputs/mapping/release/mapping.txt"):
            with self.subTest(path=path):
                self.archive_member = path
                self.assertEqual(0, self.invoke(["help"]))
                self.assertTrue(list((self.root / "build/wbuild").glob("*/" + path)))

    def test_consumer_ui_core_report_paths_are_returned(self):
        for path in ("scripts/fixtures/consumer-ui-core/build/reports/consumer-ui-core-dependencies.txt",
                     "scripts/fixtures/consumer-ui-core/build/test-results/testDebugUnitTest/TEST-fixture.xml",
                     "scripts/fixtures/consumer-ui-core/build/outputs/ui-core-screenshots/neutral-light.png"):
            with self.subTest(path=path):
                self.archive_member = path
                self.assertEqual(0, self.invoke(["help"]))
                self.assertTrue(list((self.root / "build/wbuild").glob("*/" + path)))

    def test_consumer_ui_studio_report_paths_are_returned(self):
        for suffix in ("reports/consumer-ui-studio-dependencies.txt",
                       "test-results/testDebugUnitTest/TEST-fixture.xml",
                       "outputs/ui-studio-screenshots/preview-custom-light.png",
                       "outputs/ui-studio-tokens/skin-generic.json"):
            path = "scripts/fixtures/consumer-ui-studio/build/" + suffix
            with self.subTest(path=path):
                self.archive_member = path
                self.assertEqual(0, self.invoke(["help"]))
                self.assertTrue(list((self.root / "build/wbuild").glob("*/" + path)))

    def test_ui_sources_outside_report_allowlist_are_rejected(self):
        self.archive_member = "dusk-ui/src/main/kotlin/com/lzq/dusk/ui/DuskUi.kt"
        with self.assertRaises(ValueError):
            self.invoke(["help"])
        self.assertFalse(list((self.root / "build/wbuild").glob("*/reports.tgz")))
        self.assertFalse(list((self.root / "build/wbuild").rglob("*.part")))

    def test_runtime_observe_host_reports_and_apks_are_returned(self):
        for path in ("scripts/fixtures/consumer-runtime-observe/build/reports/androidTests/connected/index.html",
                     "scripts/fixtures/consumer-runtime-observe/build/test-results/testDebugUnitTest/TEST-fixture.xml",
                     "scripts/fixtures/consumer-runtime-observe/build/outputs/apk/debug/consumer-runtime-observe-debug.apk",
                     "scripts/fixtures/consumer-runtime-observe/build/outputs/apk/release/consumer-runtime-observe-release.apk",
                     "dusk/build/outputs/runtime-host/release/consumer-runtime-observe-release.apk"):
            with self.subTest(path=path):
                self.archive_member = path
                self.assertEqual(0, self.invoke(["help"]))
                self.assertTrue(list((self.root / "build/wbuild").glob("*/" + path)))

    def test_runtime_observe_sources_are_outside_report_allowlist(self):
        self.archive_member = "scripts/fixtures/consumer-runtime-observe/src/main/AndroidManifest.xml"
        with self.assertRaises(ValueError):
            self.invoke(["help"])
        self.assertFalse(list((self.root / "build/wbuild").glob("*/reports.tgz")))

    def test_api_update_promotes_only_verified_remote_baseline(self):
        self.archive_member = "dusk/api/dusk.api"
        self.assertEqual(0, self.invoke([":dusk:duskApiUpdate"]))
        self.assertEqual(b"result", (self.root / "dusk/api/dusk.api").read_bytes())

    def test_missing_remote_api_never_overwrites_existing_baseline(self):
        baseline = self.root / "dusk/api/dusk.api"
        baseline.parent.mkdir(parents=True)
        baseline.write_bytes(b"existing baseline")
        with self.assertRaises(ValueError):
            self.invoke([":dusk:duskApiUpdate"])
        self.assertEqual(b"existing baseline", baseline.read_bytes())

    def test_jitpack_mode_is_forwarded_to_isolated_remote_build(self):
        with mock.patch.dict(os.environ, {"JITPACK": "true"}):
            self.assertEqual(0, self.invoke([":dusk:verifyCandidate"]))
        remote = next(call[1] for call in self.calls if call[0] == str(self.win) and "Invoke-Wbuild.ps1" in call[1])
        self.assertIn("$env:JITPACK='true'", remote)

    def test_report_path_traversal_is_rejected_before_extraction(self):
        self.archive_member = "../../outside.txt"
        with self.assertRaises(ValueError):
            self.invoke(["help"])
        self.assertFalse((self.root / "outside.txt").exists())
        self.assertFalse(list((self.root / "build/wbuild").glob("*/reports.tgz")))
        self.assertFalse(list((self.root / "build/wbuild").rglob("*.part")))
        self.assertIn("退出码=1", (self.root / "logs/session.log").read_text(encoding="utf-8"))

    def test_special_files_and_report_overwrites_of_local_evidence_are_rejected(self):
        for kind, name in ((tarfile.SYMTYPE, "dawn/build/link"), (tarfile.LNKTYPE, "dawn/build/link"),
                           (tarfile.CHRTYPE, "dawn/build/device"), (tarfile.REGTYPE, "source-manifest.json")):
            with self.subTest(kind=kind, name=name):
                self.archive_type = kind
                self.archive_member = name
                with self.assertRaises(ValueError):
                    self.invoke(["help"])

    def test_reused_log_keeps_previous_build_evidence(self):
        log = self.root / "logs/session.log"
        log.parent.mkdir(parents=True)
        log.write_text("前次证据\n", encoding="utf-8")
        self.assertEqual(0, self.invoke(["help"]))
        self.assertTrue(log.read_text(encoding="utf-8").startswith("前次证据\n"))

    def prune_scripts(self):
        """返回历史快照回收命令中解码后的脚本。"""
        return [base64.b64decode(command[1].rsplit(" ", 1)[1]).decode("utf-16-le")
                for command in self.calls if command[0] == str(self.win) and "-EncodedCommand" in command[1]]

    def current_snapshot(self):
        create = next(command[1] for command in self.calls if command[0] == str(self.win) and "New-Item" in command[1])
        return re.search(r"snapshots/([0-9]{8}-[0-9]{6}-[a-f0-9]{8})", create)[1]

    def test_snapshots_are_recycled_after_seven_days_by_default(self):
        with contextlib.redirect_stderr(io.StringIO()) as errors:
            self.assertEqual(0, self.invoke(["help"]))

        self.assertEqual("", errors.getvalue())
        script, = self.prune_scripts()
        self.assertIn("$cut = (Get-Date).AddDays(-7)", script)

    def test_blank_keep_days_falls_back_to_seven_days(self):
        for value in ("", "  "):
            with self.subTest(value=value):
                self.calls.clear()
                with mock.patch.dict(os.environ, {"WBUILD_SNAPSHOT_KEEP_DAYS": value}), \
                        contextlib.redirect_stderr(io.StringIO()) as errors:
                    self.assertEqual(0, self.invoke(["help"]))
                self.assertEqual("", errors.getvalue())
                script, = self.prune_scripts()
                self.assertIn("$cut = (Get-Date).AddDays(-7)", script)

    def test_explicit_positive_keep_days_override_the_default(self):
        for value, days in (("1", 1), ("3", 3), (" 30 ", 30)):
            with self.subTest(value=value):
                self.calls.clear()
                with mock.patch.dict(os.environ, {"WBUILD_SNAPSHOT_KEEP_DAYS": value}), \
                        contextlib.redirect_stderr(io.StringIO()) as errors:
                    self.assertEqual(0, self.invoke(["help"]))
                self.assertEqual("", errors.getvalue())
                script, = self.prune_scripts()
                self.assertIn("$cut = (Get-Date).AddDays(-%d)" % days, script)

    def test_off_values_disable_snapshot_recycling(self):
        for value in ("0", "off", "OFF", " false ", "No"):
            with self.subTest(value=value), \
                    mock.patch.dict(os.environ, {"WBUILD_SNAPSHOT_KEEP_DAYS": value}), \
                    contextlib.redirect_stderr(io.StringIO()) as errors:
                self.assertEqual(0, self.invoke(["help"]))
                self.assertEqual([], self.prune_scripts())
                self.assertEqual("", errors.getvalue())

    def test_invalid_keep_days_explains_and_never_recycles(self):
        for value in ("-1", "-7", "abc", "7d", "1.5", "+3", "0x10"):
            with self.subTest(value=value), \
                    mock.patch.dict(os.environ, {"WBUILD_SNAPSHOT_KEEP_DAYS": value}), \
                    contextlib.redirect_stderr(io.StringIO()) as errors:
                self.assertEqual(0, self.invoke(["help"]))
                self.assertEqual([], self.prune_scripts())
                self.assertIn("WBUILD_SNAPSHOT_KEEP_DAYS 取值无效", errors.getvalue())

    def test_old_snapshots_are_recycled_to_system_bin_with_requested_days(self):
        with mock.patch.dict(os.environ, {"WBUILD_SNAPSHOT_KEEP_DAYS": "3"}), \
                contextlib.redirect_stderr(io.StringIO()) as errors:
            self.assertEqual(0, self.invoke(["help"]))

        self.assertEqual("", errors.getvalue())
        script, = self.prune_scripts()
        self.assertIn("powershell -NoProfile -NonInteractive -EncodedCommand ", self.calls[-1][1])
        self.assertIn("$cut = (Get-Date).AddDays(-3)", script)
        # 非交互会话的进度流会以 CLIXML 形式混进构建日志，脚本必须先关闭进度输出。
        self.assertTrue(script.startswith("$ErrorActionPreference='Stop'; $ProgressPreference='SilentlyContinue';"), script[:90])
        self.assertIn("$root = 'C:/dev/Dusk workspace/snapshots'", script)
        # 本次构建的快照、命名不符的目录、重解析点与仍有近期文件的目录都不得回收。
        self.assertIn("if ($item.Name -eq '" + self.current_snapshot() + "') { continue }", script)
        self.assertIn("if ($item.Name -notmatch '^[0-9]{8}-[0-9]{6}-[a-f0-9]{8}$') { continue }", script)
        self.assertIn("if ($item.Attributes -band [IO.FileAttributes]::ReparsePoint) { continue }", script)
        self.assertIn("if ($item.LastWriteTime -ge $cut) { continue }", script)
        self.assertIn("if ($file.LastWriteTime -ge $cut) { $recent = $true; break }", script)
        # 回收前先打印核对过的实际路径，再走强制送入系统回收站的文件操作。
        self.assertLess(script.index("Write-Output ('回收快照已核对 '"), script.index("[DuskStrictRecycle]::Send($item.FullName)"))
        self.assertIn("SetOperationFlags(0x20000000u | 0x00080000u | 0x00100000u", script)
        for forbidden in ("Remove-Item", "SendToRecycleBin", "Microsoft.VisualBasic"):
            self.assertNotIn(forbidden, script)

    def test_prune_runs_only_after_a_successful_build_and_never_masks_its_result(self):
        self.remote_code = 1
        with mock.patch.dict(os.environ, {"WBUILD_SNAPSHOT_KEEP_DAYS": "3"}):
            self.assertEqual(1, self.invoke(["help"]))
            self.assertEqual([], self.prune_scripts())
            self.calls.clear()
            self.remote_code = 0
            self.prune_code = 1
            with contextlib.redirect_stderr(io.StringIO()) as errors:
                self.assertEqual(0, self.invoke(["help"]))
        self.assertEqual(1, len(self.prune_scripts()))
        self.assertIn("历史快照回收未完成", errors.getvalue())

    def test_install_tasks_are_rejected_without_remote_or_device_side_effects(self):
        for arguments in (["installDebug"], [":app:installDebug"], [":app:installRelease"],
                          ["iD"], [":app:iD"], ["inst"], [":app:inst"], [":app:instDebug"],
                          [":app:instD"], [":app:installD"], [":app:iDebug"], ["INSTALLDEBUG"],
                          ["--project-dir", ".", ":app:iD"], ["-Pmessage=1", ":app:installRelease"]):
            with self.subTest(arguments=arguments), contextlib.redirect_stderr(io.StringIO()):
                self.assertEqual(2, self.invoke(arguments))
        self.assertEqual([], self.calls)

    def test_install_guard_accepts_non_install_tasks_and_option_values(self):
        for argument in ("help", ":app:assembleDebug", ":dusk:verifyCandidate", "inspect", "init",
                         "-PinstallTask=:app:installDebug", "-x", "--tests"):
            with self.subTest(argument=argument):
                self.assertFalse(wbuild.install_task_argument(argument))
        for argument in ("installDebug", ":app:installRelease", "iD", ":app:iD", "instDebug",
                         ":app:inst", ":app:installD", ":app:iDebug", "install", "install-debug"):
            with self.subTest(argument=argument):
                self.assertTrue(wbuild.install_task_argument(argument))
        self.assertFalse(wbuild.install_task_requested(["help", "-P", "sample=:app:installDebug"]))
        self.assertFalse(wbuild.install_task_requested(["--tests", "installFixture"]))
        self.assertTrue(wbuild.install_task_requested(["help", "-P", "x=1", ":app:iD"]))


class EntryPointTest(unittest.TestCase):
    def test_consumer_report_export_matches_local_allowlist(self):
        script = (ROOT / "scripts/Invoke-Wbuild.ps1").read_text(encoding="utf-8-sig")
        exported = set(re.findall(r"'(scripts/fixtures/consumer-[^']+/build/[^']+)'", script))
        for prefix in wbuild.REPORT_PREFIXES:
            if prefix.startswith("scripts/fixtures/consumer-"):
                for suffix in ("reports", "test-results", "outputs"):
                    with self.subTest(path=prefix + suffix):
                        self.assertIn(prefix + suffix, exported)

    def run_posix_entry(self, root, arguments, environment):
        # 这些用例校验 POSIX 转发分支；Git Bash 的 Windows 原生出口另有静态断言。
        # 固定 uname，避免 Windows 在检查 CI/WBUILD_ROOT 前就提前进入原生出口。
        entry_tools = root / "posix-tools"
        entry_tools.mkdir(exist_ok=True)
        python_entry = entry_tools / "python3"
        python_entry.write_text('#!/usr/bin/env bash\nexec "$DUSK_TEST_PYTHON" "$@"\n', encoding="utf-8")
        python_entry.chmod(0o755)
        environment = dict(environment, DUSK_TEST_PYTHON=Path(sys.executable).as_posix(),
                           PATH=str(entry_tools) + os.pathsep + environment.get("PATH", ""))
        return subprocess.run(
            [shutil.which("bash") or "bash", "-c",
             'uname() { printf "%s\n" Linux; }; source "$0" "$@"',
             (root / "gradlew").as_posix(), *arguments],
            text=True, capture_output=True, env=environment,
        )

    def test_ci_local_and_jitpack_paths_use_native_entry_without_remote_tools(self):
        script = (ROOT / "gradlew").read_text(encoding="utf-8")
        self.assertIn("WBUILD_LOCAL", script)
        self.assertIn("CI", script)
        self.assertIn("JITPACK", script)
        self.assertIn('gradlew.local" "$@"', script)
        self.assertIn('scripts/wbuild.py" "$@"', script)
        self.assertIn("MINGW*|MSYS*|CYGWIN*", script)

    def test_explicit_isolated_root_keeps_jitpack_on_remote_route(self):
        with EvidenceDirectory(prefix="isolated entry ") as directory:
            root = Path(directory)
            (root / "scripts").mkdir()
            (root / "gradlew").write_text((ROOT / "gradlew").read_text(encoding="utf-8"), encoding="utf-8")
            (root / "scripts/wbuild.py").write_text("import os; print(os.environ['WBUILD_ROOT']); print(os.environ['JITPACK'])", encoding="utf-8")
            environment = dict(os.environ, WBUILD_ROOT="C:/dev/DuskMVX-v2", JITPACK="true")
            environment.pop("WBUILD_LOCAL", None)
            result = self.run_posix_entry(root, [":dusk:verifyCandidate"], environment)
            self.assertEqual(0, result.returncode, result.stderr)
            self.assertEqual(["C:/dev/DuskMVX-v2", "true"], result.stdout.splitlines())

    def test_powershell_restricts_execution_to_valid_snapshot(self):
        script = (ROOT / "scripts/Invoke-Wbuild.ps1").read_text(encoding="utf-8-sig")
        pattern = re.search(r"-notmatch '([^']+)'", script).group(1)
        self.assertIn(".Replace([char]92,[char]47) -notmatch", script)
        self.assertRegex("C:/dev/Dusk workspace/snapshots/20261125-123456-abcdef01", pattern)
        self.assertNotRegex("C:/dev/Dusk workspace", pattern)
        self.assertIn("exit $code", script)
        self.assertNotIn("Remove-Item", script)

    def test_powershell_launches_java_directly_with_encoded_command_line(self):
        script = (ROOT / "scripts/Invoke-Wbuild.ps1").read_text(encoding="utf-8-sig")
        # 不再经 cmd/bat 展开参数，避免引号在多层解析中丢失。
        self.assertNotIn("wbuild-invoke.cmd", script)
        self.assertNotIn("DisableDelayedExpansion", script)
        self.assertNotIn("EnvironmentVariables[", script)
        self.assertIn("$commandLine = $decoded.commandLine", script)
        self.assertIn("$commandLine.StartsWith('-jar ')", script)
        self.assertIn("$invocation.FileName = $javaExe", script)
        self.assertIn("$invocation.UseShellExecute = $false", script)
        self.assertIn("$invocation.Arguments = $javaOptions + ' -Dorg.gradle.appname=gradlew ' + $commandLine", script)
        self.assertIn("$taskProcess.ExitCode", script)
        self.assertIn("exit $code", script)
        self.assertIn("$env:JAVA_HOME", script)
        self.assertIn("JAVA_OPTS", script)
        self.assertIn("GRADLE_OPTS", script)
        self.assertNotIn("Remove-Item", script)

    def test_windows_command_line_follows_process_argument_rules(self):
        for value, expected in (
                ("plain", "plain"),
                ("-Pquoted=\"value with spaces\"", '"-Pquoted=\\"value with spaces\\""'),
                ('a\\"b', '"a\\\\\\"b"'),
                ("C:\\dir with space\\", '"C:\\dir with space\\\\"'),
                ("", '""'),
                ("路径 包含空格", '"路径 包含空格"'),
        ):
            with self.subTest(value=value):
                self.assertEqual(expected, wbuild.windows_argument(value))
        for value in ("line\nbreak", "line\rbreak", "nul\x00byte"):
            with self.subTest(value=value), self.assertRaises(ValueError):
                wbuild.windows_argument(value)
        self.assertEqual('help "-Pmessage=a b"', wbuild.windows_command_line(["help", "-Pmessage=a b"]))

if __name__ == "__main__":
    unittest.main()

