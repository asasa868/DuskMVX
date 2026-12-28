"""发布门禁的离线回归，不访问发布渠道。"""

import hashlib
import importlib.util
import itertools
import json
import re
import shutil
import tempfile
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path
from unittest.mock import patch
from urllib.error import HTTPError, URLError

from scripts.tests.recycle_case import RecycledTestCase

SPEC = importlib.util.spec_from_file_location("release_gate", Path(__file__).parents[1] / "release_gate.py")
gate = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(gate)
COMMIT = "a" * 40
VERSION = "2.0.0"
COORDINATE = "com.github.asasa868:DuskMVX:" + VERSION
CHECKS = dict.fromkeys(gate.REQUIRED_CHECKS, "passed")


class _Response:
    """最小可读取响应上下文，供离线轮询用例复用。"""

    def __init__(self, body):
        self.body = body

    def __enter__(self):
        return self

    def __exit__(self, *_):
        return False

    def read(self, size=-1):
        return self.body if size < 0 else self.body[:size]


class ReleaseGateTest(RecycledTestCase):
    staging_prefix = "duskmvx-release-gate-staging-"

    @classmethod
    def setUpClass(cls):
        # 暂存目录也匹配该前缀，类结束时必须连同其中全部用例目录一起回收。
        cls.initial_temp_dirs = set(Path(tempfile.gettempdir()).glob("duskmvx-release-gate-*"))
        super().setUpClass()

    @classmethod
    def tearDownClass(cls):
        super().tearDownClass()
        current_temp_dirs = set(Path(tempfile.gettempdir()).glob("duskmvx-release-gate-*"))
        if current_temp_dirs - cls.initial_temp_dirs:
            raise AssertionError("测试产生了未清理的临时目录")

    def setUp(self):
        self.root = self.temporary_directory("duskmvx-release-gate-candidate-")
        self.manifest = self.root / "manifest.json"
        # 旧夹具验证消费者与测试报告，发行布局和真实性能原始证据由独立端到端夹具验证。
        performance = patch.object(gate, "performance_evidence", return_value={"commit": COMMIT})
        performance.start()
        self.addCleanup(performance.stop)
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
        self.write_ui_evidence()

    def write_ui_evidence(self):
        """构造离线夹具证据，保持门禁测试覆盖完整候选结构。"""
        for fixture in ("core", "studio"):
            source = Path(__file__).parents[1] / "fixtures" / ("consumer-ui-" + fixture)
            for platform in ("linux", "windows"):
                root = self.root / "reports" / ("consumer-ui-" + fixture) / platform
                (root / "test-results").mkdir(parents=True)
                expected = gate.ui_evidence.expected_suites(fixture, platform)
                for name, cases in expected.items():
                    suite = ET.Element("testsuite", name=name, tests=str(len(cases)), failures="0", errors="0", skipped="0")
                    for case in cases:
                        ET.SubElement(suite, "testcase", classname=name, name=case)
                    if platform == "windows":
                        ET.SubElement(suite, "system-out").text = "\n".join(
                            "Roborazzi: " + image + ".png The differ result :ComparisonResult(pixelDifferences=0, pixelCount=296400) changed:false"
                            for image in gate.ui_evidence.IMAGES[fixture].values())
                    ET.ElementTree(suite).write(root / "test-results" / ("TEST-" + name + ".xml"), encoding="utf-8")
                dep = "mode=local-composite\nincludedBuild=/workspace\n"
                for config in ("debugCompileClasspath", "debugRuntimeClasspath"):
                    dep += (f"configuration={config}\nrequestedDirectDusk=[io.github.asasa868:Dusk-ui]\n"
                            "projects=[:, :dusk, :dusk-ui]\npublishedDusk=[]\n"
                            "uiIdentity=:Dusk|:dusk-ui\nduskIdentity=:Dusk|:dusk\n"
                            "resolvedEdges=[:Dusk|:dusk-ui->:Dusk|:dusk]\n")
                (root / "dependencies.txt").write_text(dep, encoding="utf-8")
                (root / "dependency-contract-negatives.txt").write_text(
                    "positive=passed\ndirect-dusk=rejected\npublished-ui=rejected\nexample-project=rejected\n"
                    "one-classpath-only=rejected\nmissing-ui-edge=rejected\nwrong-build=rejected\n", encoding="utf-8")
                if platform == "windows":
                    (root / "baselines").mkdir()
                    names = set(gate.ui_evidence.IMAGES[fixture].values())
                    for name in names:
                        shutil.copy2(source / "src/test/screenshots" / (name + ".png"), root / "baselines" / (name + ".png"))
                    results = root / "test-results" / "roborazzi" / "results"; results.mkdir(parents=True)
                    for index, name in enumerate(names):
                        (results / (str(index) + ".json")).write_text(json.dumps({"golden_file_path": name + ".png", "type": "unchanged"}), encoding="utf-8")
                    if fixture == "studio":
                        (root / "visual").mkdir()
                        for method, image in gate.ui_evidence.IMAGES[fixture].items():
                            (root / "visual" / (image + ".json")).write_text(json.dumps({
                                "name": image, "test": "UiStudioVisualTest." + method, "mode": "verify", "platform": "Windows",
                                "api": 34, "locale": "en-US", "timezone": "UTC", "width": 390, "height": 760,
                                "result": "passed", "baselineSha256": hashlib.sha256((source / "src/test/screenshots" / (image + ".png")).read_bytes()).hexdigest()}), encoding="utf-8")
                else:
                    if fixture == "studio":
                        (root / "tokens").mkdir()
                        for name in ("skin-generic.json", "skin-tokens-studio.json"):
                            shutil.copy2(source / "src/test/resources" / name, root / "tokens" / name)
                        token_root = root / "tokens"
                        report = {"schemaVersion": 1, "skinId": "studio-compact", "mode": "light", "independentGolden": True,
                                  "genericFormat": "dusk.design-tokens-v1", "nativeFormat": "tokens-studio-legacy",
                                  "genericPaths": sorted(gate.ui_evidence.read_json(token_root / "skin-generic.json")["tokens"]),
                                  "nativePaths": sorted(gate.ui_evidence.native_paths(gate.ui_evidence.read_json(token_root / "skin-tokens-studio.json"))),
                                  "genericSha256": gate.ui_evidence.digest(token_root / "skin-generic.json"), "nativeSha256": gate.ui_evidence.digest(token_root / "skin-tokens-studio.json"), "result": "passed"}
                        (root / "token-export.json").write_text(json.dumps(report), encoding="utf-8")
                evidence = gate.ui_evidence.summarize(root, fixture, platform, COMMIT)
                (root / "evidence.json").write_text(json.dumps(evidence), encoding="utf-8")
        runtime = self.root / "reports" / "runtime-observe"
        for variant, suites in gate.ui_evidence.RUNTIME_SUITES.items():
            result = runtime / "test-results" / variant; result.mkdir(parents=True)
            for name, cases in suites.items():
                suite = ET.Element("testsuite", name=name, tests=str(len(cases)), failures="0", errors="0", skipped="0")
                for case in cases: ET.SubElement(suite, "testcase", classname=name, name=case)
                ET.ElementTree(suite).write(result / ("TEST-" + name + ".xml"), encoding="utf-8")
            (runtime / (variant + "-dependencies.txt")).write_text(f"{variant}RuntimeClasspath io.github.asasa868:Dusk -> project :dusk\n", encoding="utf-8")
            apk = runtime / "apk" / variant; apk.mkdir(parents=True)
            import zipfile
            with zipfile.ZipFile(apk / (variant + ".apk"), "w") as archive:
                archive.writestr("AndroidManifest.xml", b"manifest"); archive.writestr("classes.dex", b"dex")
        evidence = gate.ui_evidence.summarize_runtime(runtime, COMMIT)
        (runtime / "evidence.json").write_text(json.dumps(evidence), encoding="utf-8")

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
        result = {"status": "ok", "commit": COMMIT, "version": VERSION, "modules": ["dusk"]}
        result.update(changes)
        return json.dumps(result)

    def policy(self):
        return {
            "repository": {"fullName": "asasa868/DuskMVX", "ownerType": "Organization"},
            "environment": {"protection_rules": [
                {"type": "required_reviewers", "reviewers": [{"type": "Team", "reviewer": {"id": 1}}]},
            ]},
            "rulesets": [{
                "target": "tag", "enforcement": "active",
                "conditions": {"ref_name": {"include": ["~ALL"], "exclude": []}},
                "bypass_actors": [{"actor_type": "Integration", "actor_id": 15368, "bypass_mode": "always"}],
                "rules": [{"type": "creation"}],
            }],
        }

    def personal_policy(self):
        """个人仓库现实形态：规则集只保护标签删除与更新，创建环节交给发布门禁。"""
        policy = self.policy()
        policy["repository"]["ownerType"] = "User"
        policy["rulesets"][0].update({
            "rules": [{"type": "deletion"}, {"type": "update"}],
            "bypass_actors": [{"actor_type": "RepositoryRole", "actor_id": 5, "bypass_mode": "always"}],
        })
        return policy

    def test_recorded_candidate_matches_commit_and_every_file(self):
        expected = self.record()

        actual = gate.verify_candidate(self.root, self.manifest, COMMIT, VERSION)

        self.assertEqual(expected, actual)
        legacy = {name for name in actual["sha256"] if not name.startswith(("reports/consumer-ui-", "reports/runtime-observe/"))}
        self.assertEqual(9 + len(gate.REQUIRED_TEST_MODULES), len(legacy))
        self.assertEqual(3, actual["schema"])
        self.assertEqual({"core", "studio"}, set(actual["uiConsumers"]))
        self.assertEqual(8, len(actual["uiConsumers"]["core"]["windows"]["images"]))
        self.assertEqual(16, len(actual["uiConsumers"]["studio"]["windows"]["images"]))
        self.assertEqual(COORDINATE, actual["consumer"]["coordinate"])
        self.assertEqual(self.candidate_digest, actual["consumer"]["sha256"])
        self.assertEqual(list(gate.TRIM_REQUIRED_ABSENT), actual["consumer"]["trimmed"])
        self.assertEqual(0, actual["consumer"]["proguardDirectives"])
        self.assertEqual(2 + 3 * len(gate.REQUIRED_TEST_MODULES) + 134, actual["tests"])
        self.assertEqual(2, actual["consumerTests"])
        self.assertEqual(dict.fromkeys(gate.REQUIRED_TEST_MODULES, 3), actual["moduleTests"])

    def test_each_platform_and_runtime_evidence_is_mandatory(self):
        paths = [self.root / "reports" / ("consumer-ui-" + fixture) / platform / "evidence.json"
                 for fixture in ("core", "studio") for platform in ("linux", "windows")]
        paths.append(self.root / "reports/runtime-observe/evidence.json")
        for path in paths:
            with self.subTest(path=path):
                saved = path.read_bytes()
                path.write_text("", encoding="utf-8")
                try:
                    with self.assertRaises(gate.GateError): self.record()
                finally: path.write_bytes(saved)

    def test_ui_semantic_corruption_is_rejected_even_with_refreshed_hashes(self):
        """重新签写本地摘要也不能掩盖错误的原始报告语义。"""
        for fixture in ("core", "studio"):
            for platform in ("linux", "windows"):
                root = self.root / "reports" / ("consumer-ui-" + fixture) / platform
                xml = next((root / "test-results").glob("TEST-*.xml"))
                dependency = root / "dependencies.txt"
                changes = [(xml, xml.read_text().replace('skipped="0"', 'skipped="1"')),
                           (xml, xml.read_text().replace('failures="0"', 'failures="1"')),
                           (xml, xml.read_text().replace('errors="0"', 'errors="1"')),
                           (xml, re.sub(r'tests="[0-9]+"', 'tests="0"', xml.read_text())),
                           (xml, xml.read_text().replace('<testcase ', '<testcase broken="1" ', 1).replace('</testsuite>', '<failure>hidden</failure></testsuite>')),
                           (xml, xml.read_text().replace('name="', 'name="wrong', 1)),
                           (dependency, dependency.read_text().replace('publishedDusk=[]', 'publishedDusk=[io.github.asasa868:Dusk-ui:2.10.0]')),
                           (dependency, dependency.read_text().replace(':Dusk|:dusk-ui->:Dusk|:dusk', ':Dusk|:dusk->:Dusk|:dusk-ui')),
                           (dependency, dependency.read_text().replace('debugRuntimeClasspath', 'otherClasspath')),
                           (dependency, (self.root / "reports/consumer/consumer-dependencies.txt").read_text())]
                if platform == "windows":
                    visual = next((root / "test-results/roborazzi/results").glob("*.json"))
                    data = json.loads(visual.read_text())
                    for kind in ("added", "changed", "recorded"):
                        changes.append((visual, json.dumps(dict(data, type=kind))))
                    changes.append((visual, json.dumps(dict(data, golden_file_path="extra.png"))))
                    changes.append((xml, xml.read_text().replace('</testsuite>', '<system-out>Roborazzi: extra.png pixelDifferences=9, changed:true</system-out></testsuite>')))
                    changes.append((xml, xml.read_text().replace('</testsuite>', '<system-out>Roborazzi: neutral-light.png pixelDifferences=1, changed:true</system-out></testsuite>')))
                for index, (path, text) in enumerate(changes):
                    with self.subTest(fixture=fixture, platform=platform, corruption=index):
                        saved = path.read_bytes(); path.write_text(text, encoding="utf-8")
                        try:
                            with self.assertRaises((ValueError, OSError, ET.ParseError)):
                                gate.ui_evidence.summarize(root, fixture, platform, COMMIT)
                            with self.assertRaises(gate.GateError): self.record()
                        finally: path.write_bytes(saved)

    def test_ui_identity_mode_and_download_tampering_are_rejected(self):
        for fixture in ("core", "studio"):
            for platform in ("linux", "windows"):
                root = self.root / "reports" / ("consumer-ui-" + fixture) / platform
                path = root / "evidence.json"; saved = path.read_bytes()
                for key, value in (("commit", "b" * 40), ("platform", "other"), ("mode", "record")):
                    with self.subTest(fixture=fixture, platform=platform, key=key):
                        data = json.loads(saved); data[key] = value
                        path.write_text(json.dumps(data), encoding="utf-8")
                        try:
                            with self.assertRaises(gate.GateError): self.record()
                        finally: path.write_bytes(saved)
        self.record()
        path = self.root / "reports/consumer-ui-studio/windows/dependencies.txt"
        path.write_text(path.read_text() + "tampered\n", encoding="utf-8")
        with self.assertRaises(gate.GateError):
            gate.verify_candidate(self.root, self.manifest, COMMIT, VERSION)

    def test_missing_exports_images_and_token_groups_are_rejected(self):
        token_root = self.root / "reports/consumer-ui-studio/linux"
        paths = [token_root / "tokens/skin-generic.json", token_root / "tokens/skin-tokens-studio.json", token_root / "token-export.json"]
        for fixture in ("core", "studio"):
            root = self.root / "reports" / ("consumer-ui-" + fixture) / "windows"
            paths += [next((root / "baselines").glob("*.png")), next((root / "test-results/roborazzi/results").glob("*.json"))]
        for path in paths:
            with self.subTest(path=path):
                moved = path.with_suffix(".missing"); path.rename(moved)
                try:
                    with self.assertRaises(gate.GateError): self.record()
                finally: moved.rename(path)
        for name in ("skin-generic.json", "skin-tokens-studio.json"):
            path = token_root / "tokens" / name; saved = path.read_bytes()
            data = json.loads(saved)
            if name == "skin-generic.json": del data["tokens"]["dusk.color.primary"]
            else: del data["dusk"]["color"]
            path.write_text(json.dumps(data), encoding="utf-8")
            try:
                with self.assertRaises(gate.GateError): self.record()
            finally: path.write_bytes(saved)
        path = token_root / "tokens/skin-generic.json"; saved = path.read_bytes()
        for key, value in (("schemaVersion", 2), ("schema", "wrong")):
            data = json.loads(saved); data[key] = value; path.write_text(json.dumps(data), encoding="utf-8")
            try:
                with self.assertRaises(gate.GateError): self.record()
            finally: path.write_bytes(saved)

    def test_runtime_release_reports_and_host_archives_are_mandatory(self):
        root = self.root / "reports/runtime-observe"
        paths = [next((root / "test-results/release").glob("*.xml")),
                 next((root / "test-results/debug").glob("*.xml")), next((root / "apk/release").glob("*.apk")), root / "debug-dependencies.txt"]
        for path in paths:
            with self.subTest(path=path):
                saved = path.read_bytes(); path.write_text("invalid", encoding="utf-8")
                try:
                    with self.assertRaises(gate.GateError): self.record()
                finally: path.write_bytes(saved)

    def test_collection_and_validation_roundtrip_for_both_platforms_and_runtime(self):
        """用离线构建目录验证工作流实际使用的复制与核验入口。"""
        for fixture in ("core", "studio"):
            for platform in ("linux", "windows"):
                root = self.root / "reports" / ("consumer-ui-" + fixture) / platform
                module = self.root / "collection-source" / fixture / platform
                reports = module / "build/reports"; reports.mkdir(parents=True)
                (reports / "tests").mkdir()
                (reports / "tests/index.html").write_text("tests", encoding="utf-8")
                shutil.copytree(root / "test-results", module / "build/test-results")
                shutil.copy2(root / "dependencies.txt", reports / ("consumer-ui-" + fixture + "-dependencies.txt"))
                shutil.copy2(root / "dependency-contract-negatives.txt", reports)
                if platform == "windows":
                    shutil.copytree(root / "baselines", module / "src/test/screenshots")
                    if fixture == "studio": shutil.copytree(root / "visual", reports / "ui-studio-visual")
                elif fixture == "studio":
                    shutil.copytree(root / "tokens", module / "build/outputs/ui-studio-tokens")
                    shutil.copy2(root / "token-export.json", reports / "consumer-ui-studio-token-export.json")
                output = self.root / "collected" / fixture / platform
                result = gate.ui_evidence.collect(module, output, fixture, platform, COMMIT)
                self.assertEqual(result, gate.ui_evidence.validate(output, fixture, platform, COMMIT))
                self.assertIn("html/index.html", result["sha256"])
        root = self.root / "reports/runtime-observe"
        checkout = self.root / "runtime-checkout"
        module = checkout / "scripts/fixtures/consumer-runtime-observe"
        (module / "build/reports").mkdir(parents=True)
        for variant in ("debug", "release"):
            shutil.copytree(root / "test-results" / variant, checkout / "dusk/build/test-results" / ("test" + variant.title() + "UnitTest"))
            shutil.copytree(root / "apk" / variant, module / "build/outputs/apk" / variant)
            shutil.copy2(root / (variant + "-dependencies.txt"), module / "build/reports")
        output = self.root / "collected/runtime"
        with patch.object(gate.ui_evidence, "REPO", checkout):
            result = gate.ui_evidence.collect_runtime(module, output, COMMIT)
            self.assertEqual(result, gate.ui_evidence.validate_runtime(output, COMMIT))

    def test_export_summary_format_version_and_coverage_are_semantically_required(self):
        root = self.root / "reports/consumer-ui-studio/linux"
        path = root / "token-export.json"; saved = path.read_bytes()
        for key, value in (("schemaVersion", 2), ("genericFormat", "unknown"), ("nativeFormat", "unknown"),
                           ("independentGolden", False), ("genericPaths", []), ("nativePaths", []),
                           ("genericSha256", "0" * 64), ("nativeSha256", "0" * 64)):
            with self.subTest(key=key):
                data = json.loads(saved); data[key] = value; path.write_text(json.dumps(data), encoding="utf-8")
                try:
                    with self.assertRaises(ValueError): gate.ui_evidence.token_evidence(root)
                    with self.assertRaises(gate.GateError): self.record()
                finally: path.write_bytes(saved)

    def test_visual_missing_duplicate_logs_extra_baseline_and_record_metadata_are_rejected(self):
        for fixture in ("core", "studio"):
            root = self.root / "reports" / ("consumer-ui-" + fixture) / "windows"
            xml = next((root / "test-results").glob("TEST-*.xml")); saved = xml.read_bytes()
            document = ET.fromstring(saved); log = document.find("system-out").text
            for text in ("", log + "\n" + log.splitlines()[0]):
                with self.subTest(fixture=fixture, log=text[:20]):
                    document.find("system-out").text = text; ET.ElementTree(document).write(xml, encoding="utf-8")
                    try:
                        with self.assertRaises(ValueError): gate.ui_evidence.summarize(root, fixture, "windows", COMMIT)
                    finally: xml.write_bytes(saved)
            extra = root / "baselines/extra.png"
            extra.write_bytes(b"extra")
            with self.assertRaises(gate.GateError): self.record()
            extra.rename(self.root / (fixture + "-extra.png"))
        root = self.root / "reports/consumer-ui-studio/windows"
        path = next((root / "visual").glob("*.json")); data = json.loads(path.read_text()); data["mode"] = "record"
        path.write_text(json.dumps(data), encoding="utf-8")
        with self.assertRaises(ValueError): gate.ui_evidence.summarize(root, "studio", "windows", COMMIT)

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
            with self.subTest(version=version):
                self.assertEqual(version, gate.validate_release_tag(version, version))

    def test_wrong_or_unsafe_release_tags_are_rejected(self):
        # JitPack 以标签作为构建版本，v 前缀会让 PUBLISH_VERSION 与开发版本不一致而拒绝构建。
        for tag in ("v0.0.30", "v0.0.31", "V0.0.30", "refs/tags/v0.0.30", "v0.0.30/extra", "$(command)", ""):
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
                [{"actor_type": "Integration", "actor_id": 15368, "bypass_mode": "always"}],
                [{"actor_type": "RepositoryRole", "actor_id": 5, "bypass_mode": "always"}]):
            for rules in ([{"type": "deletion"}, {"type": "update"}],
                          [{"type": "deletion"}, {"type": "update"}, {"type": "required_signatures"}]):
                policy = self.personal_policy()
                policy["rulesets"][0].update({"bypass_actors": actors, "rules": rules})
                with self.subTest(actors=actors, rules=rules):
                    self.assertIsNone(gate.validate_release_policy(policy))

    def test_personal_repository_requires_both_deletion_and_update(self):
        for rules in ([{"type": "deletion"}], [{"type": "update"}], [],
                      [{"type": "required_signatures"}],
                      [{"type": "deletion"}, {"type": "non_fast_forward"}]):
            policy = self.personal_policy()
            policy["rulesets"][0]["rules"] = rules
            with self.subTest(rules=rules), self.assertRaises(gate.GateError):
                gate.validate_release_policy(policy)

    def test_personal_repository_accepts_creation_ruleset_only_with_actions_bypass(self):
        """个人仓库也可以采用拦截创建的形态，但旁路仍只认 GitHub Actions 应用。"""
        for actors, accepted in (([], True),
                                 ([{"actor_type": "Integration", "actor_id": 15368, "bypass_mode": "always"}], True),
                                 ([{"actor_type": "RepositoryRole", "actor_id": 5, "bypass_mode": "always"}], False),
                                 ([{"actor_type": "Integration", "actor_id": 42, "bypass_mode": "always"}], False)):
            for rules in ([{"type": "creation"}],
                          [{"type": "creation"}, {"type": "deletion"}, {"type": "update"}]):
                policy = self.personal_policy()
                policy["rulesets"][0].update({"rules": rules, "bypass_actors": actors})
                with self.subTest(actors=actors, rules=rules):
                    if accepted:
                        self.assertIsNone(gate.validate_release_policy(policy))
                    else:
                        with self.assertRaises(gate.GateError):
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

    def test_ruleset_conditions_must_cover_repository(self):
        """repository_name 条目的条目是仓库名或 fnmatch 模式，不含所有者。"""
        for names, expected in (
                ({"include": ["~ALL"], "exclude": []}, True),
                ({"include": ["~ALL"], "exclude": ["other"]}, True),
                ({"include": ["~ALL"], "exclude": ["not-dusk*"]}, True),
                ({"include": ["~ALL", "other"], "exclude": ["other"]}, True),
                ({"include": ["DuskMVX"], "exclude": []}, True),
                ({"include": ["other", "DuskMVX"], "exclude": ["other"]}, True),
                ({"include": ["Dusk*"], "exclude": []}, True),
                ({"include": ["*MV?"], "exclude": []}, True),
                ({"include": ["Dusk[LM]VX"], "exclude": []}, True),
                ({"include": ["~ALL"], "exclude": [] , "protected": True}, True),
                ({"include": ["other"], "exclude": []}, False),
                ({"include": ["other*"], "exclude": []}, False),
                ({"include": ["asasa868/DuskMVX"], "exclude": []}, False),
                ({"include": ["duskmvx"], "exclude": []}, False),
                ({"include": [], "exclude": []}, False),
                ({"include": ["Dusk\\*"], "exclude": []}, False),
                ({"include": ["Dusk[^o]*"], "exclude": []}, False),
                ({"include": [None], "exclude": []}, False),
                ({"include": "~ALL", "exclude": []}, False),
                ({"include": ["~ALL"]}, False),
                ({"include": ["~ALL"], "exclude": None}, False),
                ({"include": ["~ALL"], "exclude": ["DuskMVX"]}, False),
                ({"include": ["~ALL"], "exclude": ["Dusk*"]}, False),
                ({"include": ["~ALL"], "exclude": ["~ALL"]}, False),
                ({"include": ["DuskMVX"], "exclude": ["DuskMVX"]}, False),
                ({"include": ["~ALL"], "exclude": ["Dusk[^o]*"]}, False),
                ({"include": ["~ALL"], "exclude": [7]}, False),
                ([], False),
        ):
            policy = self.policy()
            policy["rulesets"][0]["conditions"]["repository_name"] = names
            with self.subTest(names=names):
                if expected:
                    self.assertIsNone(gate.validate_release_policy(policy))
                else:
                    with self.assertRaises(gate.GateError):
                        gate.validate_release_policy(policy)

    def test_multiple_rulesets_require_one_that_covers_repository(self):
        """只要有一条规则集同时覆盖全部标签与当前仓库即可，其余规则集不构成阻断。"""
        policy = self.policy()
        policy["rulesets"].extend([
            dict(self.policy()["rulesets"][0],
                 conditions={"ref_name": {"include": ["~ALL"], "exclude": []},
                             "repository_name": {"include": ["other"], "exclude": []}}),
            dict(self.policy()["rulesets"][0],
                 conditions={"ref_name": {"include": ["~ALL"], "exclude": []},
                             "repository_name": {"include": ["Dusk*"], "exclude": []}}),
        ])
        self.assertIsNone(gate.validate_release_policy(policy))
        del policy["rulesets"][0]
        self.assertIsNone(gate.validate_release_policy(policy))
        policy["rulesets"][-1]["conditions"]["repository_name"] = {"include": ["Dusk*"], "exclude": ["DuskMVX"]}
        with self.assertRaises(gate.GateError):
            gate.validate_release_policy(policy)

    def test_unknown_ruleset_conditions_are_rejected(self):
        """按仓库 ID 或仓库属性定位的规则集，策略文件无法核实是否覆盖当前仓库。"""
        for condition, value in (("repository_property", {"include": [], "exclude": []}),
                                 ("repository_id", {"repository_ids": [1]}),
                                 ("repository_name_or_property", {"include": ["~ALL"]})):
            policy = self.policy()
            policy["rulesets"][0]["conditions"][condition] = value
            with self.subTest(condition=condition), self.assertRaises(gate.GateError):
                gate.validate_release_policy(policy)

    def test_repository_owner_type_selects_required_tag_ruleset(self):
        org_with_personal = self.policy()
        org_with_personal["rulesets"][0].update({
            "rules": [{"type": "deletion"}, {"type": "update"}],
            "bypass_actors": [{"actor_type": "RepositoryRole", "actor_id": 5, "bypass_mode": "always"}]})
        org_without_bypass = self.policy()
        org_without_bypass["rulesets"][0]["bypass_actors"] = []
        self.assertIsNone(gate.validate_release_policy(org_without_bypass))
        self.assertIsNone(gate.validate_release_policy(self.personal_policy()))
        with self.assertRaises(gate.GateError):
            gate.validate_release_policy(org_with_personal)

    def test_integration_bypass_requires_github_actions_app_id(self):
        for actor_id, accepted in ((15368, True), (1, False), (999, False), (-1, False)):
            policy = self.policy()
            policy["rulesets"][0]["bypass_actors"] = [
                {"actor_type": "Integration", "actor_id": actor_id, "bypass_mode": "always"}]
            with self.subTest(actor_id=actor_id):
                if accepted:
                    self.assertIsNone(gate.validate_release_policy(policy))
                else:
                    with self.assertRaises(gate.GateError):
                        gate.validate_release_policy(policy)

    def test_repository_metadata_must_be_valid(self):
        for repository in (None, {}, {"fullName": "asasa868/DuskMVX"},
                           {"fullName": "asasa868/DuskMVX", "ownerType": "Bot"},
                           {"fullName": "invalid", "ownerType": "User"}):
            policy = self.policy()
            if repository is None:
                del policy["repository"]
            else:
                policy["repository"] = repository
            with self.subTest(repository=repository), self.assertRaises(gate.GateError):
                gate.validate_release_policy(policy)

    def test_tag_authorization_requires_verified_candidate_policy_and_version(self):
        self.record()

        tag = gate.authorize_tag_creation(self.root, self.manifest, COMMIT, self.policy(), VERSION, VERSION)

        self.assertEqual(VERSION, tag)

    def test_changed_candidate_cannot_authorize_tag_creation(self):
        self.record()
        (self.root / "candidate.aar").write_bytes(b"changed")

        with self.assertRaises(gate.GateError):
            gate.authorize_tag_creation(self.root, self.manifest, COMMIT, self.policy(), VERSION, VERSION)

    def test_wrong_commit_unprotected_policy_or_wrong_version_cannot_authorize_tag(self):
        self.record()
        for commit, policy, tag in (
                ("b" * 40, self.policy(), VERSION),
                (COMMIT, {}, VERSION),
                (COMMIT, self.policy(), "9.9.9"),
                (COMMIT, self.policy(), "v" + VERSION)):
            with self.subTest(commit=commit, policy=policy, tag=tag), self.assertRaises(gate.GateError):
                gate.authorize_tag_creation(self.root, self.manifest, commit, policy, tag, VERSION)

    def test_tag_authorization_command_requires_readable_policy_evidence(self):
        policy_path = self.root / "release-policy.json"
        policy_path.write_text(json.dumps(self.policy()), encoding="utf-8")
        self.record()
        arguments = ["authorize-tag", "--root", str(self.root), "--manifest", str(self.manifest),
                     "--commit", COMMIT, "--policy", str(policy_path), "--tag", VERSION, "--version", VERSION]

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
        result = gate.validate_jitpack(200, self.response(), COMMIT, VERSION, "dusk")

        self.assertEqual("ok", result["status"])

    def test_http_failure_is_rejected_even_with_success_json(self):
        for status in (302, 400, 404, 500, 503):
            with self.subTest(status=status), self.assertRaises(gate.GateError):
                gate.validate_jitpack(status, self.response(), COMMIT, VERSION, "dusk")

    def test_invalid_json_or_non_object_is_rejected(self):
        for body in ("<html>failure</html>", "null", "[]", "{}"):
            with self.subTest(body=body), self.assertRaises(gate.GateError):
                gate.validate_jitpack(200, body, COMMIT, VERSION, "dusk")

    def test_wrong_build_status_or_identity_is_rejected(self):
        for changes in ({"status": "error"}, {"status": "building"}, {"commit": "b" * 40},
                        {"version": "other"}, {"modules": "dusk"}):
            with self.subTest(changes=changes), self.assertRaises(gate.GateError):
                gate.validate_jitpack(200, self.response(**changes), COMMIT, VERSION, "dusk")

    def test_single_artifact_build_accepts_empty_module_list(self):
        result = gate.validate_jitpack(200, self.response(modules=[]), COMMIT, VERSION, "dusk")

        self.assertEqual([], result["modules"])

    def test_non_empty_module_list_must_contain_expected_module(self):
        with self.assertRaises(gate.GateError):
            gate.validate_jitpack(200, self.response(modules=["other"]), COMMIT, VERSION, "dusk")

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
            gate.fetch_jitpack("https://jitpack.io/api/builds/com.github.asasa868/DuskMVX/" + VERSION,
                               COMMIT, VERSION, "dusk")
        request.assert_called_once()

    def test_other_query_destinations_are_rejected(self):
        with self.assertRaises(gate.GateError):
            gate.fetch_jitpack("https://example.invalid/builds", COMMIT, VERSION, "dusk")

    @patch.object(gate, "probe_url", return_value=True)
    @patch.object(gate, "urlopen")
    def test_central_pom_requires_project_coordinates_not_dependency_entries(self, request, probe):
        response = request.return_value.__enter__.return_value
        response.read.return_value = (
            b"<project xmlns='http://maven.apache.org/POM/4.0.0'>"
            b"<groupId>io.github.other</groupId><artifactId>Other</artifactId><version>1.0.0</version>"
            b"<dependencies><dependency><groupId>io.github.asasa868</groupId><artifactId>Dusk</artifactId>"
            b"<version>1.0.0</version></dependency></dependencies></project>"
        )

        with self.assertRaisesRegex(gate.GateError, "坐标不一致"):
            gate.verify_central("https://repo1.maven.org/maven2", "io.github.asasa868", "Dusk", "1.0.0")

    @patch.object(gate, "probe_url", return_value=True)
    @patch.object(gate, "urlopen")
    def test_central_pom_inherits_parent_group_and_version(self, request, probe):
        response = request.return_value.__enter__.return_value
        response.read.return_value = (
            b"<project xmlns='http://maven.apache.org/POM/4.0.0'>"
            b"<parent><groupId>io.github.asasa868</groupId><artifactId>parent</artifactId>"
            b"<version>1.0.0</version></parent><artifactId>Dusk</artifactId></project>"
        )

        urls = gate.verify_central("https://repo1.maven.org/maven2", "io.github.asasa868", "Dusk", "1.0.0")

        self.assertEqual(4, len(urls))

    def test_central_pom_rejects_malformed_document(self):
        with self.assertRaises(gate.GateError):
            gate.pom_coordinates(b"<project>")
        with self.assertRaises(gate.GateError):
            gate.pom_coordinates(b"<settings/>")

    def immediate_failure_clock(self):
        """单调时钟每读一次前进 1800 秒：实现若退化为继续轮询，用例会在下一次期限检查时失败，而不是空转到真实超时。"""
        return patch.object(gate.time, "monotonic", side_effect=itertools.count(0, 1800))

    def test_permanent_jitpack_mismatch_fails_without_retrying(self):
        cases = (
            (self.response(commit="b" * 40).encode(), "提交或版本"),
            (self.response(version="9.9.9").encode(), "提交或版本"),
            (self.response(modules=["other"]).encode(), "模块"),
            (b"<html>not json</html>", "合法数据"),
            (json.dumps({"status": "error"}).encode(), "未成功"),
        )
        url = "https://jitpack.io/api/builds/com.github.asasa868/DuskMVX/" + VERSION
        for body, reason in cases:
            with self.subTest(reason=reason), \
                    patch.object(gate, "urlopen", return_value=_Response(body)) as request, \
                    self.immediate_failure_clock(), patch.object(gate.time, "sleep") as sleep:
                with self.assertRaisesRegex(gate.GateError, reason):
                    gate.fetch_jitpack(url, COMMIT, VERSION, "dusk", timeout=1800, interval=30)
                self.assertEqual(1, request.call_count)
                sleep.assert_not_called()

    def test_permanent_http_failure_and_aggregate_pom_mismatch_fail_immediately(self):
        url = "https://jitpack.io/api/builds/com.github.asasa868/DuskMVX/" + VERSION
        # 渠道对不存在或无权访问的仓库返回 401，其余 4xx 同样不会因重试而恢复。
        for code in (400, 401, 403, 410, 422):
            with self.subTest(code=code), \
                    patch.object(gate, "urlopen", side_effect=HTTPError(url, code, "bad", {}, None)) as request, \
                    patch.object(gate.time, "sleep") as sleep:
                with self.assertRaisesRegex(gate.GateError, "状态码：" + str(code)):
                    gate.fetch_jitpack(url, COMMIT, VERSION, "dusk", timeout=1800, interval=30)
                self.assertEqual(1, request.call_count)
                sleep.assert_not_called()
        responses = [
            _Response(self.response(modules=["dusk", "ui"]).encode()),
            _Response(b"<project><groupId>com.github.asasa868</groupId><artifactId>DuskMVX</artifactId>"
                      b"<version>" + VERSION.encode() + b"</version></project>"),
        ]
        with patch.object(gate, "probe_url", return_value=True), \
                patch.object(gate, "urlopen", side_effect=responses) as request, \
                patch.object(gate.time, "sleep") as sleep:
            with self.assertRaisesRegex(gate.GateError, "聚合入口"):
                gate.fetch_jitpack(url, COMMIT, VERSION, "dusk",
                                   paths={},
                                   timeout=1800, interval=30)
            self.assertEqual(2, request.call_count)
            sleep.assert_not_called()

    def test_pending_jitpack_build_and_transient_http_retry_until_ready(self):
        url = "https://jitpack.io/api/builds/com.github.asasa868/DuskMVX/" + VERSION
        responses = [
            _Response(json.dumps({"status": "building"}).encode()),
            HTTPError(url, 503, "busy", {}, None),
            HTTPError(url, 404, "not yet", {}, None),
            _Response(self.response().encode()),
        ]
        with patch.object(gate, "urlopen", side_effect=responses) as request, \
                patch.object(gate.time, "sleep") as sleep:
            result = gate.fetch_jitpack(url, COMMIT, VERSION, "dusk", timeout=1800, interval=30)
        self.assertEqual("ok", result["status"])
        self.assertEqual(4, request.call_count)
        self.assertEqual(3, sleep.call_count)

    def test_in_progress_jitpack_statuses_retry_until_ready(self):
        """渠道进行中状态的取值不固定，只要不是确定失败就继续轮询。"""
        url = "https://jitpack.io/api/builds/com.github.asasa868/DuskMVX/" + VERSION
        responses = [
            _Response(json.dumps({"status": "building"}).encode()),
            _Response(json.dumps({"status": "someNewInProgressState"}).encode()),
            _Response(json.dumps({"status": None}).encode()),
            _Response(b"[]"),
            _Response(b"{}"),
            _Response(self.response().encode()),
        ]
        with patch.object(gate, "urlopen", side_effect=responses) as request, \
                patch.object(gate.time, "sleep") as sleep:
            result = gate.fetch_jitpack(url, COMMIT, VERSION, "dusk", timeout=1800, interval=30)
        self.assertEqual("ok", result["status"])
        self.assertEqual(6, request.call_count)
        self.assertEqual(5, sleep.call_count)

    def test_jitpack_polling_stops_at_timeout_with_last_state(self):
        url = "https://jitpack.io/api/builds/com.github.asasa868/DuskMVX/" + VERSION
        with patch.object(gate, "urlopen", return_value=_Response(b'{"status": "building"}')) as request, \
                patch.object(gate.time, "monotonic", side_effect=[0, 1, 1801]) as clock, \
                patch.object(gate.time, "sleep") as sleep:
            with self.assertRaisesRegex(gate.GateError, "未在限定时间内就绪：.*状态：building"):
                gate.fetch_jitpack(url, COMMIT, VERSION, "dusk", timeout=1800, interval=30)
        self.assertEqual(3, clock.call_count)
        self.assertEqual(2, request.call_count)
        sleep.assert_called_once_with(30)

    def test_confirmed_jitpack_build_failure_reports_channel_reason(self):
        """渠道确定失败的状态以 error 结尾（如 gitError），立即失败并带回原因。"""
        url = "https://jitpack.io/api/builds/com.github.asasa868/DuskMVX/" + VERSION
        for payload in ({"status": "gitError", "message": "Git error.\nInvalid ref name"},
                        {"status": "ErrOR"},
                        {"status": "error", "message": "x" * 500, "modules": ["dusk"]}):
            body = json.dumps(payload).encode()
            with self.subTest(payload=payload), \
                    patch.object(gate, "urlopen", return_value=_Response(body)) as request, \
                    self.immediate_failure_clock(), patch.object(gate.time, "sleep") as sleep:
                with self.assertRaises(gate.GateError) as raised:
                    gate.fetch_jitpack(url, COMMIT, VERSION, "dusk", timeout=1800, interval=30)
                message = str(raised.exception)
                self.assertTrue(message.startswith("发布渠道构建未成功，状态：" + payload["status"].lower()), message)
                self.assertNotIn("\n", message)
                self.assertLessEqual(len(message), gate.JITPACK_MESSAGE_LIMIT + 60)
                if "message" in payload:
                    self.assertIn(" ".join(payload["message"].split())[:gate.JITPACK_MESSAGE_LIMIT], message)
                self.assertEqual(1, request.call_count)
                sleep.assert_not_called()


if __name__ == "__main__":
    unittest.main()

