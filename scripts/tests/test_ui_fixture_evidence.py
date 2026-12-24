"""公共界面证据校验器的独立边界及工作流契约回归。"""

import importlib.util
import re
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

from scripts.tests.recycle_case import RecycledTestCase

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("ui_fixture_evidence", ROOT / "scripts/ui_fixture_evidence.py")
evidence = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(evidence)


class UiEvidenceTest(RecycledTestCase):
    def setUp(self):
        self.root = self.temporary_directory("duskmvx-ui-evidence-")

    def write_suite(self):
        suite = ET.Element("testsuite", name="example.Suite", tests="1", failures="0", errors="0", skipped="0")
        ET.SubElement(suite, "testcase", classname="example.Suite", name="case")
        ET.SubElement(suite, "system-out").text = "output"
        path = self.root / "TEST-suite.xml"
        ET.ElementTree(suite).write(path, encoding="utf-8")
        return path

    def test_exact_suite_and_case_are_accepted(self):
        self.write_suite()
        suites, logs = evidence.junit(self.root, {"example.Suite": ["case"]})
        self.assertEqual({"example.Suite": ["case"]}, suites)
        self.assertEqual("output", logs)

    def test_empty_extra_duplicate_and_hidden_junit_failure_are_rejected(self):
        for change in (lambda root: root.set("tests", "0"),
                       lambda root: root.set("skipped", "1"),
                       lambda root: ET.SubElement(root[0], "failure"),
                       lambda root: ET.SubElement(root, "testcase", classname="example.Suite", name="case"),
                       lambda root: root[0].set("classname", "other")):
            with self.subTest(change=change):
                path = self.write_suite(); root = ET.parse(path).getroot(); change(root)
                ET.ElementTree(root).write(path, encoding="utf-8")
                with self.assertRaises(evidence.EvidenceError):
                    evidence.junit(self.root, {"example.Suite": ["case"]})

    def test_junit_aggregate_cannot_hide_zero_or_extra_suites(self):
        path = self.write_suite(); suite = ET.parse(path).getroot()
        document = ET.Element("testsuites", tests="2"); document.append(suite)
        ET.ElementTree(document).write(path, encoding="utf-8")
        with self.assertRaises(evidence.EvidenceError):
            evidence.junit(self.root, {"example.Suite": ["case"]})

    def test_json_duplicate_keys_and_nonfinite_numbers_are_rejected(self):
        path = self.root / "document.json"
        for text in ('{"schemaVersion":1,"schemaVersion":2}', '{"number":NaN}', '{"number":Infinity}', '[]'):
            with self.subTest(text=text):
                path.write_text(text, encoding="utf-8")
                with self.assertRaises(evidence.EvidenceError): evidence.read_json(path)

    def test_hashes_bind_empty_auxiliary_files_and_reject_symlinks(self):
        (self.root / "output.bin").write_bytes(b"")
        self.assertEqual({"output.bin": evidence.digest(self.root / "output.bin")}, evidence.tree_hashes(self.root))
        (self.root / "linked.bin").symlink_to(self.root / "output.bin")
        with self.assertRaises(evidence.EvidenceError): evidence.tree_hashes(self.root)

    def test_frozen_test_and_image_contract_matches_fixture_sources(self):
        for fixture, suites in evidence.SUITES.items():
            source = ROOT / "scripts/fixtures" / ("consumer-ui-" + fixture)
            for name, expected in suites.items():
                path, = source.glob("src/test/kotlin/**/" + name + ".kt")
                actual = re.findall(r"@Test\b(?:(?!\bfun\b).)*?\bfun\s+(\w+)", path.read_text(), re.S)
                self.assertEqual(set(expected), set(actual), name)
                self.assertEqual(len(expected), len(actual), name)
            self.assertEqual(8 if fixture == "core" else 16, len(evidence.IMAGES[fixture]))
            self.assertEqual({n + ".png" for n in evidence.IMAGES[fixture].values()},
                             {p.name for p in (source / "src/test/screenshots").glob("*.png")})

    def test_runtime_contract_matches_variant_sources(self):
        for variant, suites in evidence.RUNTIME_SUITES.items():
            for name, expected in suites.items():
                path = ROOT / "dusk/src" / ("test" + variant.title()) / "kotlin" / (name.replace(".", "/") + ".kt")
                actual = re.findall(r"@Test\b(?:(?!\bfun\b).)*?\bfun\s+(\w+)", path.read_text(), re.S)
                self.assertEqual(expected, actual)

    def test_both_workflows_share_validator_and_candidate_needs_both_platforms(self):
        ci = (ROOT / ".github/workflows/ci.yml").read_text()
        release = (ROOT / ".github/workflows/release.yml").read_text()
        for text in (ci, release):
            for fixture in ("core", "studio"):
                for platform in ("linux", "windows"):
                    self.assertIn(f"--fixture {fixture} --platform {platform}", text)
            self.assertIn("--runtime --commit", text)
            self.assertIn(":dusk:testReleaseUnitTest :dusk:duskApiCheck", text)
            self.assertIn("--tests '*UiCoreScopeAccessibilityTest'", text)
            self.assertIn("python3 -m unittest discover -s scripts/tests", text)
        self.assertIn("  ui-core-windows:\n", ci)
        # 候选必须同时等待 Linux、Windows 与启动模板作业，单独派发也不能跳过模板构建检查。
        self.assertIn("needs: [candidate-linux, ui-consumers-windows, starter]", release)
        self.assertIn("needs: candidate\n", release)
        self.assertIn("environment: release\n", release)
        record, = [line for line in release.splitlines() if "scripts/release_gate.py record" in line]
        self.assertIn("--check ui-linux=passed --check ui-windows=passed --check runtime=passed", record)
        candidate = release.split("\n  candidate:\n")[1].split("\n  release:\n")[0]
        self.assertIn("name: candidate-linux-", candidate)
        self.assertIn("name: ui-consumers-windows-", candidate)
        self.assertNotIn("run-id:", candidate)
        self.assertNotIn("continue-on-error", release)
