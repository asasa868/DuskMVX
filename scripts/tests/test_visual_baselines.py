# @projectName DuskMVX.scripts.tests
# @author Lzq
# @date Created by Lzq on 2026/12/24 11:35
# @version 2.11.0
# @description 验证视觉基线门禁的完整通过、缺图、像素差异与跳过拒绝路径
"""构造临时 UI 模块目录和 JUnit 报告，覆盖基线集合和逐图结果校验。"""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

from scripts import check_visual_baselines as baselines
from scripts.tests.recycle_case import RecycledTestCase


class VisualBaselineTest(RecycledTestCase):
    def setUp(self):
        self.module = self.temporary_directory("duskmvx-visual-")
        self.screenshots = self.module / 'src/test/screenshots'
        self.screenshots.mkdir(parents=True)
        self.results = self.module / 'build/test-results/testDebugUnitTest'
        self.results.mkdir(parents=True)
        self.write_baselines()
        self.write_report()

    def write_baselines(self):
        for name in sorted(baselines.expected_baselines()):
            (self.screenshots / name).write_bytes(b'\x89PNG\r\n\x1a\n')

    def write_report(self, *, skipped="0", compared=None, pixel_difference="0", changed="false"):
        suite = ET.Element("testsuite", tests="1", failures="0", errors="0", skipped=skipped)
        output = []
        for name in sorted(compared if compared is not None else baselines.expected_baselines()):
            output.append(
                f"Roborazzi: {name} 0.1s pixelDifferences={pixel_difference}, changed:{changed}")
        ET.SubElement(suite, "system-out").text = "\n".join(output)
        ET.ElementTree(suite).write(self.results / baselines.SUITE_NAME, encoding="utf-8")

    def test_complete_baseline_set_and_zero_difference_passes(self):
        self.assertEqual(96, baselines.verify(self.module))
        self.assertEqual(0, baselines.main(["--module", str(self.module)]))

    def test_missing_or_extra_baseline_file_is_rejected(self):
        moved = self.screenshots / 'widget-light.png'
        moved.rename(self.module / 'widget-light.bak')
        with self.assertRaisesRegex(ValueError, '基线差异'):
            baselines.verify(self.module)
        (self.module / 'widget-light.bak').rename(moved)
        (self.screenshots / 'unexpected-light.png').write_bytes(b'png')
        with self.assertRaisesRegex(ValueError, '基线差异'):
            baselines.verify(self.module)

    def test_pixel_difference_or_changed_flag_is_rejected(self):
        for keyword in ({"pixel_difference": "1"}, {"changed": "true"}):
            self.write_report(**keyword)
            with self.subTest(keyword=keyword), self.assertRaisesRegex(ValueError, '逐像素'):
                baselines.verify(self.module)

    def test_missing_comparison_and_skipped_suite_are_rejected(self):
        self.write_report(compared=set())
        with self.assertRaisesRegex(ValueError, '逐像素'):
            baselines.verify(self.module)
        self.write_report(skipped="1")
        with self.assertRaisesRegex(ValueError, '基线差异'):
            baselines.verify(self.module)

    def test_missing_or_malformed_report_returns_nonzero(self):
        (self.results / baselines.SUITE_NAME).write_text("<testsuite>", encoding="utf-8")
        self.assertEqual(1, baselines.main(["--module", str(self.module)]))
        (self.results / baselines.SUITE_NAME).rename(self.module / 'report.bak')
        self.assertEqual(1, baselines.main(["--module", str(self.module)]))


if __name__ == "__main__":
    unittest.main()
