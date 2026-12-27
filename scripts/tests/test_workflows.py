# @projectName DuskMVX.scripts.tests
# @author Lzq
# @date Created by Lzq on 2026/12/24 13:00
# @version 2.11.0
# @description 校验发布工作流与 CI 必跑检查、标签契约和策略采集保持一致
"""静态读取工作流与发布文档，防止发布候选单独派发时绕过 CI 门禁。"""
from pathlib import Path
import re
import unittest

from scripts import release_gate as gate

ROOT = Path(__file__).resolve().parents[2]
WORKFLOWS = ROOT / ".github/workflows"
# 发布候选与 CI 必须共用的检查入口；新增必跑检查时同步登记。
REQUIRED_CHECKS = (
    "scripts/check_ui_boundaries.py",
    "python3 -m unittest discover -s scripts/tests -p 'test_*.py'",
    "scripts/doc_snippets.py --check",
    "scripts/check_translations.py",
    "scripts/check_page_alignment.py",
    "scripts/compliance.py",
    "scripts/check_visual_baselines.py",
    ":app:starterCheck",
    ":ui-modules:testDebugUnitTest",
    ":dusk-ui:testReleaseUnitTest",
    ":dusk-ui:exportDesignTokens",
    ":dusk-ui:checkDesignTokens",
    # 界面库候选由主库任务依赖触发，两个工作流都必须显式执行主库入口。
    ":dusk:verifyCandidate",
)


def read(name):
    return (WORKFLOWS / name).read_text(encoding="utf-8")


def publish_version():
    text = (ROOT / "gradle.properties").read_text(encoding="utf-8")
    return re.search(r"^PUBLISH_VERSION=(.+)$", text, re.M)[1].strip()


class WorkflowContractTest(unittest.TestCase):
    def test_release_candidate_runs_every_ci_required_check(self):
        ci, release = read("ci.yml"), read("release.yml")
        for marker in REQUIRED_CHECKS:
            with self.subTest(marker=marker):
                self.assertIn(marker, ci)
                self.assertIn(marker, release)

    def test_wanandroid_checks_source_and_public_consumption_separately(self):
        required = {":core:verifyPublishedCoordinate", ":core:testDebugUnitTest",
                    ":app:testDebugUnitTest", ":ui-modules:testDebugUnitTest"}
        for name in ("ci.yml", "release.yml"):
            with self.subTest(workflow=name):
                lines = read(name).replace("\\\n", " ").splitlines()
                commands = [line.strip().removeprefix("run: ").replace("${{ matrix.consumer }}", "wanandroid").split()
                            for line in lines if ":core:verifyPublishedCoordinate" in line.split()]
                for args in commands:
                    self.assertEqual(["bash", "gradlew", "-p", "examples/wanandroid"], args[:4])
                source, = [args for args in commands if "-PduskPublicCoordinate=" in args]
                self.assertTrue(required.issubset(source), required.difference(source))
                public = [args for args in commands if not any(arg.startswith("-PduskPublicCoordinate") for arg in args)]
                self.assertEqual(1, len(public))

    def test_candidate_waits_for_linux_windows_and_starter_jobs(self):
        release = read("release.yml")
        self.assertRegex(release, r"needs: \[candidate-linux, ui-consumers-windows, starter\]")
        self.assertRegex(release, r"(?m)^  starter:\n    runs-on: ubuntu-latest")
        self.assertIn("python3 scripts/check_visual_baselines.py", release)

    def test_release_tag_is_forwarded_unchanged_to_jitpack(self):
        release = read("release.yml")
        self.assertIn('--tag "$RELEASE_TAG"', release)
        self.assertIn('/DuskMVX/$RELEASE_TAG"', release)

    def test_policy_evidence_includes_repository_owner_type(self):
        release = read("release.yml")
        self.assertIn("github.rest.repos.get(", release)
        self.assertIn("ownerType: repository.owner.type", release)
        self.assertIn('includes_parents: true', release)

    def test_tag_must_equal_publish_version_across_gate_docs_and_gradle(self):
        version = publish_version()
        self.assertEqual(version, gate.validate_release_tag(version, version))
        with self.assertRaises(gate.GateError):
            gate.validate_release_tag("v" + version, version)
        release_doc = (ROOT / "docs/release.md").read_text(encoding="utf-8")
        self.assertNotIn("或带小写 `v` 前缀", release_doc)
        self.assertIn("不接受 `v` 前缀", release_doc)
        for name in ("dusk/build.gradle.kts", "dusk-ui/build.gradle.kts"):
            build = (ROOT / name).read_text(encoding="utf-8")
            self.assertIn("require(publishVersion == developmentVersion || jitpackCommitVersion)", build)
        jitpack = (ROOT / "jitpack.yml").read_text(encoding="utf-8")
        self.assertIn('"-PPUBLISH_VERSION=$VERSION"', jitpack)


if __name__ == "__main__":
    unittest.main()
