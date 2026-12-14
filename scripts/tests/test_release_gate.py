"""发布门禁的离线回归，不访问发布渠道。"""

import hashlib
import importlib.util
import json
import shutil
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
from urllib.error import URLError

SPEC = importlib.util.spec_from_file_location("release_gate", Path(__file__).parents[1] / "release_gate.py")
gate = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(gate)
COMMIT = "a" * 40
VERSION = "2.0.0"
COORDINATE = "com.github.asasa868:DuskMVX:" + VERSION
CHECKS = dict.fromkeys(gate.REQUIRED_CHECKS, "passed")


class ReleaseGateTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        super().setUpClass()
        cls.initial_temp_dirs = set(Path(tempfile.gettempdir()).glob("duskmvx-release-gate-*"))

    @classmethod
    def tearDownClass(cls):
        current_temp_dirs = set(Path(tempfile.gettempdir()).glob("duskmvx-release-gate-*"))
        if current_temp_dirs - cls.initial_temp_dirs:
            raise AssertionError("测试产生了未清理的临时目录")
        super().tearDownClass()

    def setUp(self):
        self.root = Path(tempfile.mkdtemp(prefix="duskmvx-release-gate-"))
        self.addCleanup(shutil.rmtree, self.root)
        self.manifest = self.root / "manifest.json"
        for suffix in (".pom", ".aar", ".module", "-sources.jar"):
            (self.root / ("candidate" + suffix)).write_bytes(b"candidate")
        self.candidate_digest = hashlib.sha256(b"candidate").hexdigest()
        for module in gate.REQUIRED_TEST_MODULES:
            report = self.module_report(module)
            report.parent.mkdir(parents=True)
            report.write_text(
                '<testsuite tests="3" failures="0" errors="0" skipped="0"/>', encoding="utf-8")
        consumer = self.root / "reports" / "consumer"
        (consumer / "test-results").mkdir(parents=True)
        (consumer / "test-results" / "TEST-consumer.xml").write_text(
            '<testsuite tests="2" failures="0" errors="0" skipped="0"/>', encoding="utf-8")
        self.write_consumer_report(consumer)
        # 形态取自外部消费夹具的实测映射：门面被 R8 内联后只剩移除标记，
        # 映射到真实类名的框架类才是裁剪报告可信的正对照。
        (consumer / "r8-mapping.txt").write_text(
            "# compiler: R8\n"
            "com.lzq.dusk.Dusk -> R8$$REMOVED$$CLASS$$331:\n"
            "# {\"id\":\"sourceFile\",\"fileName\":\"Dusk.kt\"}\n"
            "com.lzq.dusk.DuskBuiltInPlugins -> fp:\n"
            "    java.util.List capabilityPlugins -> a\n"
            "com.example.Consumer -> com.example.a:\n",
            encoding="utf-8")
        (consumer / "r8-usage.txt").write_text(
            "com.lzq.dusk.testing.harness.DuskTestHarness\ncom.lzq.dusk.testing.fakes.FakeKeyValueStore\n",
            encoding="utf-8")
        (consumer / "proguard-rules.pro").write_text("# 消费者不新增规则\n", encoding="utf-8")

    def write_consumer_report(self, consumer):
        (consumer / "consumer-dependencies.txt").write_text(
            "version=" + VERSION + "\n"
            "coordinate=" + COORDINATE + "\n"
            "[debugRuntimeClasspath]\n"
            ":fixture:unspecified\n"
            + COORDINATE + "\n"
            "androidx.core:core-ktx:1.19.1\n"
            "sha256=" + self.candidate_digest + "\n",
            encoding="utf-8")

    def write_dual_consumer_report(self, consumer):
        """写入双坐标消费者报告：主库与 UI 各一份归档摘要。"""
        (self.root / "candidate-ui.aar").write_bytes(b"candidate-ui")
        ui_digest = hashlib.sha256(b"candidate-ui").hexdigest()
        (consumer / "consumer-dependencies.txt").write_text(
            "version=" + VERSION + "\n"
            "coordinate=" + COORDINATE + "\n"
            "uiCoordinate=com.github.asasa868.DuskMVX:ui:" + VERSION + "\n"
            "[debugRuntimeClasspath]\n"
            ":fixture:unspecified\n"
            + COORDINATE + "\n"
            "com.github.asasa868.DuskMVX:ui:" + VERSION + "\n"
            "androidx.core:core-ktx:1.19.1\n"
            "sha256=" + self.candidate_digest + "\n"
            "uiSha256=" + ui_digest + "\n",
            encoding="utf-8")

    def record(self):
        return gate.record_candidate(self.root, self.manifest, COMMIT, CHECKS, VERSION)

    def module_report(self, module):
        return self.root / "reports" / module / "test-results" / ("TEST-" + module + ".xml")

    def response(self, **changes):
        result = {"status": "ok", "commit": COMMIT, "version": "v" + VERSION, "modules": ["dusk"]}
        result.update(changes)
        return json.dumps(result)

    def policy(self):
        return {
            "environment": {"protection_rules": [
                {"type": "required_reviewers", "reviewers": [{"type": "Team", "reviewer": {"id": 1}}]},
            ]},
            "rulesets": [{
                "target": "tag", "enforcement": "active",
                "conditions": {"ref_name": {"include": ["~ALL"], "exclude": []}},
                "bypass_actors": [{"actor_type": "Integration", "actor_id": 1, "bypass_mode": "always"}],
                "rules": [{"type": "creation"}],
            }],
        }

    def personal_policy(self):
        """个人仓库现实形态：规则集只保护标签删除与更新，创建环节交给发布门禁。"""
        policy = self.policy()
        policy["rulesets"][0].update({
            "rules": [{"type": "deletion"}, {"type": "update"}],
            "bypass_actors": [{"actor_type": "RepositoryRole", "actor_id": 5, "bypass_mode": "always"}],
        })
        return policy

    def test_recorded_candidate_matches_commit_and_every_file(self):
        expected = self.record()

        actual = gate.verify_candidate(self.root, self.manifest, COMMIT, VERSION)

        self.assertEqual(expected, actual)
        self.assertEqual(9 + len(gate.REQUIRED_TEST_MODULES), len(actual["sha256"]))
        self.assertEqual(COORDINATE, actual["consumer"]["coordinate"])
        self.assertEqual(self.candidate_digest, actual["consumer"]["sha256"])
        self.assertEqual(list(gate.TRIM_REQUIRED_ABSENT), actual["consumer"]["trimmed"])
        self.assertEqual(0, actual["consumer"]["proguardDirectives"])
        self.assertEqual(2 + 3 * len(gate.REQUIRED_TEST_MODULES), actual["tests"])
        self.assertEqual(2, actual["consumerTests"])
        self.assertEqual(dict.fromkeys(gate.REQUIRED_TEST_MODULES, 3), actual["moduleTests"])

    def test_another_commit_is_rejected(self):
        self.record()

        with self.assertRaises(gate.GateError):
            gate.verify_candidate(self.root, self.manifest, "b" * 40, VERSION)

    def test_changed_or_added_artifacts_are_rejected(self):
        self.record()
        (self.root / "candidate.aar").write_bytes(b"changed")

        with self.assertRaises(gate.GateError):
            gate.verify_candidate(self.root, self.manifest, COMMIT, VERSION)

        (self.root / "candidate.aar").write_bytes(b"candidate")
        self.record()
        (self.root / "unexpected.jar").write_bytes(b"unexpected")
        with self.assertRaises(gate.GateError):
            gate.verify_candidate(self.root, self.manifest, COMMIT, VERSION)

    def test_consumer_archive_must_match_candidate_artifact(self):
        (self.root / "candidate.aar").write_bytes(b"other")

        with self.assertRaises(gate.GateError):
            self.record()

        (self.root / "candidate.aar").write_bytes(b"candidate")
        (self.root / "another.aar").write_bytes(b"candidate")
        with self.assertRaises(gate.GateError):
            self.record()

    def test_dual_coordinate_consumer_is_recorded_and_verified(self):
        self.write_dual_consumer_report(self.root / "reports" / "consumer")

        expected = self.record()
        actual = gate.verify_candidate(self.root, self.manifest, COMMIT, VERSION)

        self.assertEqual(expected, actual)
        self.assertEqual("com.github.asasa868.DuskMVX:ui:" + VERSION,
                         actual["consumer"]["uiCoordinate"])
        self.assertEqual(hashlib.sha256(b"candidate-ui").hexdigest(),
                         actual["consumer"]["uiSha256"])

    def test_ui_archive_must_match_candidate_artifact(self):
        self.write_dual_consumer_report(self.root / "reports" / "consumer")
        (self.root / "candidate-ui.aar").write_bytes(b"tampered")

        with self.assertRaises(gate.GateError):
            self.record()

    def test_ui_coordinate_version_must_match_release_version(self):
        self.write_dual_consumer_report(self.root / "reports" / "consumer")
        report = self.root / "reports" / "consumer" / "consumer-dependencies.txt"
        report.write_text(report.read_text(encoding="utf-8").replace(
            "uiCoordinate=com.github.asasa868.DuskMVX:ui:" + VERSION,
            "uiCoordinate=com.github.asasa868.DuskMVX:ui:9.9.9"), encoding="utf-8")

        with self.assertRaises(gate.GateError):
            self.record()

    def test_missing_ui_archive_digest_is_rejected(self):
        self.write_dual_consumer_report(self.root / "reports" / "consumer")
        report = self.root / "reports" / "consumer" / "consumer-dependencies.txt"
        report.write_text(report.read_text(encoding="utf-8").replace(
            "uiSha256=" + hashlib.sha256(b"candidate-ui").hexdigest(), "uiSha256=abc"),
            encoding="utf-8")

        with self.assertRaises(gate.GateError):
            self.record()

    def test_extra_ui_coordinate_in_classpath_is_rejected(self):
        self.write_dual_consumer_report(self.root / "reports" / "consumer")
        report = self.root / "reports" / "consumer" / "consumer-dependencies.txt"
        report.write_text(report.read_text(encoding="utf-8") + "com.github.asasa868.DuskMVX:other:"
                          + VERSION + "\n", encoding="utf-8")

        with self.assertRaises(gate.GateError):
            self.record()

    def test_missing_artifact_is_rejected(self):
        (self.root / "candidate.module").rename(self.root / "candidate.metadata")

        with self.assertRaises(gate.GateError):
            self.record()

    def test_failed_or_missing_check_cannot_record_candidate(self):
        for checks in ({"build": "passed"}, {**CHECKS, "tests": "failed"}, {**CHECKS, "lint": "skipped"}):
            with self.subTest(checks=checks), self.assertRaises(gate.GateError):
                gate.record_candidate(self.root, self.manifest, COMMIT, checks, VERSION)

    def test_failed_check_in_downloaded_manifest_is_rejected(self):
        evidence = self.record()
        evidence["checks"]["tests"] = "failed"
        self.manifest.write_text(json.dumps(evidence), encoding="utf-8")

        with self.assertRaises(gate.GateError):
            gate.verify_candidate(self.root, self.manifest, COMMIT, VERSION)

    def test_invalid_manifest_is_rejected(self):
        self.manifest.write_text("not json", encoding="utf-8")

        with self.assertRaises(gate.GateError):
            gate.verify_candidate(self.root, self.manifest, COMMIT, VERSION)

    def test_no_source_skipped_or_failed_tests_do_not_pass(self):
        report = self.module_report("dusk")
        for values in ((0, 0, 0), (3, 0, 3), (3, 0, 1), (3, 1, 0)):
            tests, failures, skipped = values
            report.write_text(
                f'<testsuite tests="{tests}" failures="{failures}" skipped="{skipped}"/>', encoding="utf-8")
            with self.subTest(values=values), self.assertRaises(gate.GateError):
                self.record()

    def test_missing_required_module_report_cannot_be_hidden_by_other_passing_tests(self):
        for module in gate.REQUIRED_TEST_MODULES:
            report = self.module_report(module)
            original = report.read_bytes()
            report.rename(report.with_suffix(".missing"))
            try:
                with self.subTest(module=module), self.assertRaises(gate.GateError):
                    self.record()
            finally:
                report.write_bytes(original)

    def test_zero_skipped_failed_or_invalid_required_module_reports_are_rejected(self):
        reports = (
            '<testsuite tests="0"/>',
            '<testsuite tests="3" skipped="1"/>',
            '<testsuite tests="3" failures="1"/>',
            '<testsuite tests="3" errors="1"/>',
            '<testsuites tests="3"/>',
            '<testsuites tests="1" failures="0" errors="0" skipped="0"><testsuite tests="1" failures="1" errors="0" skipped="0"/></testsuites>',
            '<testsuites tests="2"><testsuite tests="1"/></testsuites>',
            '<testsuite tests="invalid"/>',
            'not xml',
        )
        for module in gate.REQUIRED_TEST_MODULES:
            report = self.module_report(module)
            original = report.read_bytes()
            try:
                for content in reports:
                    report.write_text(content, encoding="utf-8")
                    with self.subTest(module=module, content=content), self.assertRaises(gate.GateError):
                        self.record()
            finally:
                report.write_bytes(original)

    def test_android_instrumentation_testsuites_report_is_counted(self):
        report = self.module_report("dusk-device")
        report.write_text(
            "<?xml version='1.0' encoding='UTF-8' ?>"
            '<testsuites tests="1" failures="0" errors="0" skipped="0">'
            '<testsuite name="com.lzq.dusk.lifecycle.DevicePageLifecycleTest" '
            'tests="1" failures="0" errors="0" skipped="0">'
            '<testcase name="deviceLifecycle"/></testsuite></testsuites>', encoding="utf-8")

        self.assertEqual(1, gate.count_tests(report.parent))
        self.assertEqual(1, self.record()["moduleTests"]["dusk-device"])

    def test_downloaded_manifest_requires_matching_module_counts(self):
        evidence = self.record()
        evidence["moduleTests"]["dusk"] = 0
        self.manifest.write_text(json.dumps(evidence), encoding="utf-8")

        with self.assertRaises(gate.GateError):
            gate.verify_candidate(self.root, self.manifest, COMMIT, VERSION)

    def test_missing_consumer_test_report_blocks_candidate(self):
        report = self.root / "reports" / "consumer" / "test-results" / "TEST-consumer.xml"
        report.rename(report.with_suffix(".not-test"))

        with self.assertRaises(gate.GateError):
            self.record()

    def test_missing_consumer_dependency_report_blocks_candidate(self):
        report = self.root / "reports" / "consumer" / "consumer-dependencies.txt"
        report.rename(report.with_suffix(".missing"))

        with self.assertRaises(gate.GateError):
            self.record()

    def test_zero_skipped_failed_or_insufficient_consumer_tests_are_rejected(self):
        report = self.root / "reports" / "consumer" / "test-results" / "TEST-consumer.xml"
        for tests, failures, skipped in ((0, 0, 0), (1, 0, 0), (2, 1, 0), (2, 0, 1)):
            report.write_text(
                f'<testsuite tests="{tests}" failures="{failures}" skipped="{skipped}"/>', encoding="utf-8")
            with self.subTest(tests=tests, failures=failures, skipped=skipped), self.assertRaises(gate.GateError):
                self.record()

    def test_release_tag_matches_candidate_version(self):
        for version in ("0.0.30", "1.2.3-rc.1"):
            for tag in (version, "v" + version):
                with self.subTest(version=version, tag=tag):
                    self.assertEqual(tag, gate.validate_release_tag(tag, version))

    def test_wrong_or_unsafe_release_tags_are_rejected(self):
        for tag in ("v0.0.31", "V0.0.30", "refs/tags/v0.0.30", "v0.0.30/extra", "$(command)", ""):
            with self.subTest(tag=tag), self.assertRaises(gate.GateError):
                gate.validate_release_tag(tag, "0.0.30")
        for version in ("", "0.0.30/extra", "anything"):
            with self.subTest(version=version), self.assertRaises(gate.GateError):
                gate.validate_release_tag(version, version)

    def test_reviewed_environment_and_all_tag_creation_rule_pass(self):
        self.assertIsNone(gate.validate_release_policy(self.policy()))

    def test_missing_or_empty_release_reviewers_are_rejected(self):
        for protections in ([], None, [{"type": "required_reviewers", "reviewers": []}],
                            [{"type": "required_reviewers", "reviewers": "invalid"}]):
            policy = self.policy()
            policy["environment"]["protection_rules"] = protections
            with self.subTest(protections=protections), self.assertRaises(gate.GateError):
                gate.validate_release_policy(policy)

    def test_partial_disabled_or_non_creation_tag_rules_do_not_pass(self):
        changes = (
            {"target": "branch"}, {"enforcement": "disabled"}, {"enforcement": "evaluate"},
            {"rules": [{"type": "update"}]}, {"rules": []},
            {"conditions": {"ref_name": {"include": ["refs/tags/v*"], "exclude": []}}},
            {"conditions": {"ref_name": {"include": ["~ALL"], "exclude": ["refs/tags/v*"]}}},
            {"conditions": None},
        )
        for change in changes:
            policy = self.policy()
            policy["rulesets"][0].update(change)
            with self.subTest(change=change), self.assertRaises(gate.GateError):
                gate.validate_release_policy(policy)

    def test_malformed_or_missing_remote_policy_is_rejected(self):
        for policy in (None, [], {}, {"environment": []},
                       {"environment": self.policy()["environment"], "rulesets": None}):
            with self.subTest(policy=policy), self.assertRaises(gate.GateError):
                gate.validate_release_policy(policy)

    def test_administrator_human_or_broad_bypass_does_not_pass(self):
        invalid_bypasses = (
            None,
            [{"actor_type": "RepositoryRole", "actor_id": 5, "bypass_mode": "always"}],
            [{"actor_type": "OrganizationAdmin", "actor_id": 1, "bypass_mode": "always"}],
            [{"actor_type": "Team", "actor_id": 1, "bypass_mode": "always"}],
            [{"actor_type": "Integration", "actor_id": 1, "bypass_mode": "pull_request"}],
            [{"actor_type": "Integration", "actor_id": 0, "bypass_mode": "always"}],
            [{"actor_type": "Integration", "actor_id": True, "bypass_mode": "always"}],
            [{"actor_type": "Integration", "actor_id": 1, "bypass_mode": "always"}] * 2,
        )
        for actors in invalid_bypasses:
            policy = self.policy()
            policy["rulesets"][0]["bypass_actors"] = actors
            with self.subTest(actors=actors), self.assertRaises(gate.GateError):
                gate.validate_release_policy(policy)

    def test_personal_repository_tag_protection_passes(self):
        for actors in (
                [],
                [{"actor_type": "Integration", "actor_id": 1, "bypass_mode": "always"}],
                [{"actor_type": "RepositoryRole", "actor_id": 5, "bypass_mode": "always"}]):
            policy = self.personal_policy()
            policy["rulesets"][0]["bypass_actors"] = actors
            with self.subTest(actors=actors):
                self.assertIsNone(gate.validate_release_policy(policy))

    def test_personal_repository_requires_both_deletion_and_update(self):
        for rules in ([{"type": "deletion"}], [{"type": "update"}], [{"type": "creation"}], []):
            policy = self.personal_policy()
            policy["rulesets"][0]["rules"] = rules
            with self.subTest(rules=rules), self.assertRaises(gate.GateError):
                gate.validate_release_policy(policy)

    def test_personal_repository_rejects_multiple_or_unknown_bypasses(self):
        invalid_bypasses = (
            [{"actor_type": "RepositoryRole", "actor_id": 5, "bypass_mode": "always"}] * 2,
            [{"actor_type": "Team", "actor_id": 1, "bypass_mode": "always"}],
            [{"actor_type": "OrganizationAdmin", "actor_id": 1, "bypass_mode": "always"}],
            [{"actor_type": "RepositoryRole", "actor_id": 5, "bypass_mode": "pull_request"}],
            [{"actor_type": "RepositoryRole", "actor_id": 0, "bypass_mode": "always"}],
            [{"actor_type": "RepositoryRole", "actor_id": True, "bypass_mode": "always"}],
            None,
        )
        for actors in invalid_bypasses:
            policy = self.personal_policy()
            policy["rulesets"][0]["bypass_actors"] = actors
            with self.subTest(actors=actors), self.assertRaises(gate.GateError):
                gate.validate_release_policy(policy)

    def test_creation_ruleset_rejects_human_role_bypass(self):
        policy = self.policy()
        policy["rulesets"][0]["bypass_actors"] = [
            {"actor_type": "RepositoryRole", "actor_id": 5, "bypass_mode": "always"}]

        with self.assertRaises(gate.GateError):
            gate.validate_release_policy(policy)

    def test_tag_authorization_requires_verified_candidate_policy_and_version(self):
        self.record()

        tag = gate.authorize_tag_creation(self.root, self.manifest, COMMIT, self.policy(), "v" + VERSION, VERSION)

        self.assertEqual("v" + VERSION, tag)

    def test_changed_candidate_cannot_authorize_tag_creation(self):
        self.record()
        (self.root / "candidate.aar").write_bytes(b"changed")

        with self.assertRaises(gate.GateError):
            gate.authorize_tag_creation(self.root, self.manifest, COMMIT, self.policy(), "v" + VERSION, VERSION)

    def test_wrong_commit_unprotected_policy_or_wrong_version_cannot_authorize_tag(self):
        self.record()
        for commit, policy, tag in (
                ("b" * 40, self.policy(), "v" + VERSION),
                (COMMIT, {}, "v" + VERSION),
                (COMMIT, self.policy(), "v9.9.9")):
            with self.subTest(commit=commit, policy=policy, tag=tag), self.assertRaises(gate.GateError):
                gate.authorize_tag_creation(self.root, self.manifest, commit, policy, tag, VERSION)

    def test_tag_authorization_command_requires_readable_policy_evidence(self):
        policy_path = self.root / "release-policy.json"
        policy_path.write_text(json.dumps(self.policy()), encoding="utf-8")
        self.record()
        arguments = ["authorize-tag", "--root", str(self.root), "--manifest", str(self.manifest),
                     "--commit", COMMIT, "--policy", str(policy_path), "--tag", "v" + VERSION, "--version", VERSION]

        with patch("builtins.print"):
            self.assertEqual(0, gate.main(arguments))
            policy_path.rename(policy_path.with_suffix(".missing"))
            self.assertEqual(1, gate.main(arguments))
            policy_path.write_text("invalid", encoding="utf-8")
            self.assertEqual(1, gate.main(arguments))

    def test_aggregate_pom_requires_exact_direct_modules(self):
        deps = "".join(f"<dependency><groupId>com.github.asasa868.DuskMVX</groupId>"
                       f"<artifactId>{name}</artifactId><version>2.5.0</version><type>aar</type></dependency>"
                       for name in ("dusk", "ui"))
        pom = ('<project xmlns="http://maven.apache.org/POM/4.0.0"><groupId>com.github.asasa868</groupId>'
               '<artifactId>DuskMVX</artifactId><version>2.5.0</version>'
               f'<dependencies>{deps}</dependencies></project>')
        gate.verify_aggregate_pom(pom, "2.5.0")
        for invalid in (pom.replace("ui", "dusk"), pom.replace("aar", "jar"),
                        pom.replace(deps, deps.replace("2.5.0", "2.4.0")), pom.replace(deps, ""),
                        pom.replace("</dependency>", "<optional>true</optional></dependency>"), "<project>"):
            with self.subTest(invalid=invalid), self.assertRaises(gate.GateError):
                gate.verify_aggregate_pom(invalid, "2.5.0")

    def test_dual_release_requires_both_module_coordinates(self):
        main = "com.github.asasa868.DuskMVX:dusk:2.5.0"
        ui = "com.github.asasa868.DuskMVX:ui:2.5.0"
        base = f"version=2.5.0\ncoordinate={main}\n{main}\nsha256=" + "a" * 64 + "\n"
        report = base + f"uiCoordinate={ui}\n{ui}\nuiSha256=" + "b" * 64
        self.assertEqual(main, gate.verify_single_coordinate(report, "2.5.0")["coordinate"])
        for invalid in (base, report.replace(":ui:", ":other:"), report.replace(main, "com.github.asasa868:DuskMVX:2.5.0")):
            with self.subTest(invalid=invalid), self.assertRaises(gate.GateError):
                gate.verify_single_coordinate(invalid, "2.5.0")

    def test_http_success_requires_matching_build_commit_tag_and_module(self):
        result = gate.validate_jitpack(200, self.response(), COMMIT, "v" + VERSION, "dusk")

        self.assertEqual("ok", result["status"])

    def test_http_failure_is_rejected_even_with_success_json(self):
        for status in (302, 400, 404, 500, 503):
            with self.subTest(status=status), self.assertRaises(gate.GateError):
                gate.validate_jitpack(status, self.response(), COMMIT, "v" + VERSION, "dusk")

    def test_invalid_json_or_non_object_is_rejected(self):
        for body in ("<html>failure</html>", "null", "[]", "{}"):
            with self.subTest(body=body), self.assertRaises(gate.GateError):
                gate.validate_jitpack(200, body, COMMIT, "v" + VERSION, "dusk")

    def test_wrong_build_status_or_identity_is_rejected(self):
        for changes in ({"status": "error"}, {"status": "building"}, {"commit": "b" * 40},
                        {"version": "other"}, {"modules": "dusk"}):
            with self.subTest(changes=changes), self.assertRaises(gate.GateError):
                gate.validate_jitpack(200, self.response(**changes), COMMIT, "v" + VERSION, "dusk")

    def test_single_artifact_build_accepts_empty_module_list(self):
        result = gate.validate_jitpack(200, self.response(modules=[]), COMMIT, "v" + VERSION, "dusk")

        self.assertEqual([], result["modules"])

    def test_non_empty_module_list_must_contain_expected_module(self):
        with self.assertRaises(gate.GateError):
            gate.validate_jitpack(200, self.response(modules=["other"]), COMMIT, "v" + VERSION, "dusk")

    def consumer_file(self, name):
        return self.root / "reports" / "consumer" / name

    def r8_mapping_text(self):
        return self.consumer_file("r8-mapping.txt").read_text(encoding="utf-8")

    def r8_usage_text(self):
        return self.consumer_file("r8-usage.txt").read_text(encoding="utf-8")


    def test_version_must_be_semantic(self):
        for value in ("", "2.0", "v2.0.0-rc01", "2.0.0/extra", None):
            with self.subTest(value=value), self.assertRaises(gate.GateError):
                gate.validate_version(value)

    def test_consumer_report_requires_single_coordinate(self):
        report = self.consumer_file("consumer-dependencies.txt")
        base = report.read_text(encoding="utf-8")
        invalid = (
            base.replace("coordinate=" + COORDINATE,
                         "coordinate=com.github.asasa868:DuskMVX:" + VERSION + ":ksp"),
            base + "com.github.asasa868:DuskMVX:1.7.0\n",
            base + "com.lzq.dawn:dawn:1.7.0\n",
            base + "com.google.devtools.ksp:symbol-processing-api:2.3.14\n",
            base + "junit:junit:4.13.2\n",
            base + "org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0\n",
            base.replace("version=" + VERSION, "version=2.0.0-rc02"),
            base.replace("sha256=" + self.candidate_digest, "sha256=abc"),
            base + "unknownField=1\n",
        )
        for content in invalid:
            report.write_text(content, encoding="utf-8")
            with self.subTest(content=content), self.assertRaises(gate.GateError):
                self.record()

    def test_r8_mapping_must_trim_testing_and_unused_capabilities(self):
        mapping = self.consumer_file("r8-mapping.txt")
        original = mapping.read_text(encoding="utf-8")
        try:
            for name in gate.TRIM_REQUIRED_ABSENT:
                mapping.write_text(original + name + " -> a.b:\n", encoding="utf-8")
                with self.subTest(name=name), self.assertRaises(gate.GateError):
                    self.record()
            mapping.write_text("", encoding="utf-8")
            with self.assertRaises(gate.GateError):
                self.record()
            mapping.write_text("com.example.Consumer -> a.b:\n", encoding="utf-8")
            with self.assertRaises(gate.GateError):
                self.record()
        finally:
            mapping.write_text(original, encoding="utf-8")

    def test_r8_usage_must_prove_testing_was_removed(self):
        usage = self.consumer_file("r8-usage.txt")
        try:
            usage.write_text("com.lzq.dusk.network.stream.DuskSseClient\n", encoding="utf-8")
            with self.assertRaises(gate.GateError):
                self.record()
        finally:
            usage.write_text(
                "com.lzq.dusk.testing.harness.DuskTestHarness\ncom.lzq.dusk.testing.fakes.FakeKeyValueStore\n",
                encoding="utf-8")

    def test_r8_control_counts_retained_framework_classes_and_quotes_facade_line(self):
        result = gate.verify_r8_trimming(self.r8_mapping_text(), self.r8_usage_text())

        self.assertEqual(1, result["retainedFrameworkClasses"])
        self.assertEqual("com.lzq.dusk.Dusk -> R8$$REMOVED$$CLASS$$331:", result["facadeMapping"])
        self.assertEqual(list(gate.TRIM_REQUIRED_ABSENT), result["trimmed"])

    def test_r8_mapping_without_retained_framework_class_is_rejected(self):
        mapping = self.consumer_file("r8-mapping.txt")
        original = self.r8_mapping_text()
        try:
            # 框架类没有映射到真实类名时，映射与「什么都没裁掉」的报告无法区分，必须拒绝。
            for replacement in (
                "com.lzq.dusk.DuskBuiltInPlugins -> R8$$REMOVED$$CLASS$$332:",
                "com.lzq.dusk.DuskBuiltInPlugins -> :",
                "    1:3:void com.lzq.dusk.DuskBuiltInPlugins.get():1:1 -> a",
                "",
            ):
                mapping.write_text(original.replace("com.lzq.dusk.DuskBuiltInPlugins -> fp:", replacement), encoding="utf-8")
                with self.subTest(replacement=replacement), self.assertRaises(gate.GateError) as caught:
                    self.record()
                self.assertIn("框架类", str(caught.exception))
        finally:
            mapping.write_text(original, encoding="utf-8")

    def test_r8_facade_line_is_none_when_facade_has_no_mapping_line(self):
        without_facade = "".join(
            line + "\n" for line in self.r8_mapping_text().splitlines()
            if not line.startswith("com.lzq.dusk.Dusk -> "))

        result = gate.verify_r8_trimming(without_facade, self.r8_usage_text())

        self.assertEqual("none", result["facadeMapping"])
        self.assertEqual(1, result["retainedFrameworkClasses"])

    def test_consumer_proguard_rules_must_stay_empty(self):
        rules = self.consumer_file("proguard-rules.pro")
        for content in ("-keep class com.lzq.dusk.** { *; }\n",
                        "-dontwarn okhttp3.**\n",
                        "# 复用 com.lzq.dawn 规则\n"):
            rules.write_text(content, encoding="utf-8")
            with self.subTest(content=content), self.assertRaises(gate.GateError):
                self.record()

    def test_tampered_consumer_evidence_blocks_verification(self):
        self.record()
        self.consumer_file("r8-mapping.txt").write_text(
            "com.lzq.dusk.Dusk -> a.a:\ncom.lzq.dusk.testing.harness.DuskTestHarness -> a.b:\n",
            encoding="utf-8")

        with self.assertRaises(gate.GateError):
            gate.verify_candidate(self.root, self.manifest, COMMIT, VERSION)

    def test_manifest_version_must_match_release_version(self):
        self.record()

        # 用 rc 候选的清单去核对正式版，版本不一致必须被拒绝。
        with self.assertRaises(gate.GateError):
            gate.verify_candidate(self.root, self.manifest, COMMIT, "2.0.0-rc01")

    @patch.object(gate, "probe_url", return_value=True)
    @patch.object(gate, "urlopen")
    def test_central_verification_requires_all_artifacts_and_matching_pom(self, request, probe):
        response = request.return_value.__enter__.return_value
        response.read.return_value = (
            b"<project><groupId>io.github.asasa868</groupId>"
            b"<artifactId>Dusk</artifactId><version>1.0.0</version></project>"
        )

        urls = gate.verify_central("https://repo1.maven.org/maven2", "io.github.asasa868", "Dusk", "1.0.0")

        self.assertEqual(4, len(urls))
        self.assertEqual(4, probe.call_count)

    @patch.object(gate, "urlopen", side_effect=URLError("offline"))
    def test_network_failure_is_visible(self, request):
        with self.assertRaises(gate.GateError):
            gate.fetch_jitpack("https://jitpack.io/api/builds/com.github.asasa868/DuskMVX/v" + VERSION,
                               COMMIT, "v" + VERSION, "dusk")
        request.assert_called_once()

    def test_other_query_destinations_are_rejected(self):
        with self.assertRaises(gate.GateError):
            gate.fetch_jitpack("https://example.invalid/builds", COMMIT, "v" + VERSION, "dusk")


if __name__ == "__main__":
    unittest.main()

