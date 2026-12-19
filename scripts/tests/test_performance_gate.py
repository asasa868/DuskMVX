# @projectName DuskMVX
# @author Lzq
# @date Created by Lzq on 2026/12/15 00:04
# @version 2.6.0
# @description 用受控样本验证缺失、跳过、超限均会阻止发布。

import unittest
from xml.etree import ElementTree as ET

from scripts import performance_gate as gate


class BudgetTest(unittest.TestCase):
    def setUp(self):
        self.suite = ET.Element("testsuite", tests="2")
        self.data = {"benchmarks": []}
        for name in gate.CASES:
            ET.SubElement(self.suite, "testcase", name=name, classname=gate.BENCHMARK)
            self.data["benchmarks"].append({
                "name": name, "className": gate.BENCHMARK,
                "metrics": {"timeToInitialDisplayMs": {"runs": [gate.LIMITS[name]] * 5},
                            "memoryRssAnonMaxKb": {"runs": [gate.LIMITS["peakRssAnonKb"]] * 5}},
            })
        self.metrics = self.data["benchmarks"][0]["metrics"]

    def test_limits_are_inclusive(self):
        gate.startup(self.data, self.suite)

    def test_size_over_limit(self):
        for key in ("mainAarBytes", "uiAarBytes", "releaseApkBytes"):
            with self.assertRaises(ValueError):
                gate.check(key, gate.LIMITS[key] + 1, gate.LIMITS[key])

    def test_single_memory_spike(self):
        self.metrics["memoryRssAnonMaxKb"]["runs"][0] += 1
        with self.assertRaises(ValueError):
            gate.startup(self.data, self.suite)

    def test_startup_uses_raw_median(self):
        benchmark = self.data["benchmarks"][0]
        limit = gate.LIMITS[benchmark["name"]]
        benchmark["metrics"]["timeToInitialDisplayMs"] = {
            "median": 1, "runs": [1, 1, limit + 1, limit + 1, limit + 1],
        }
        with self.assertRaises(ValueError):
            gate.startup(self.data, self.suite)

    def test_incomplete_data(self):
        self.metrics["memoryRssAnonMaxKb"]["runs"].pop()
        with self.assertRaises(ValueError):
            gate.startup(self.data, self.suite)

    def test_missing_profile_group(self):
        self.data["benchmarks"].pop()
        with self.assertRaises(ValueError):
            gate.startup(self.data, self.suite)

    def test_skipped_test(self):
        ET.SubElement(self.suite[0], "skipped")
        with self.assertRaises(ValueError):
            gate.startup(self.data, self.suite)
