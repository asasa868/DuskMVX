# @projectName DuskMVX
# @author Lzq
# @date Created by Lzq on 2026/12/15 00:04
# @version 2.6.0
# @description 用受控样本验证缺失、跳过、超限均会阻止发布。

import unittest
from io import BytesIO
from zipfile import ZipFile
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


class RuntimeStubTest(unittest.TestCase):
    def check_entries(self, entries):
        stream = BytesIO()
        with ZipFile(stream, "w") as archive:
            for name, content in entries.items():
                archive.writestr("com/lzq/dusk/" + name + ".class", content)
        with ZipFile(stream) as archive:
            gate.runtime_stubs(archive)

    def entries(self):
        return {
            "debug/panel/DuskRuntimePanelKt": b"androidx/compose/runtime/Composer androidx/compose/ui/Modifier",
            "storage/plugin/RuntimeLocalData": b"registerOrder reset kotlin/Unit",
        }

    def test_empty_stubs_keep_historical_debug_shells(self):
        entries = self.entries()
        entries["debug/panel/ComposableSingletons$DuskDebugPanelKt"] = b"historical"
        self.check_entries(entries)

    def test_missing_runtime_facade_fails(self):
        entries = self.entries()
        del entries["debug/panel/DuskRuntimePanelKt"]
        with self.assertRaises(ValueError):
            self.check_entries(entries)

    def test_real_observation_class_fails(self):
        entries = self.entries()
        entries["debug/observe/RuntimeSnapshotLoader"] = b"collector"
        with self.assertRaises(ValueError):
            self.check_entries(entries)

    def test_each_runtime_stub_rejects_collectors_and_views(self):
        for target in self.entries():
            for marker in (b"com/lzq/dusk/debug/DuskDebug", b"java/io/File",
                           b"java/lang/Thread", b"androidx/room/RoomDatabase",
                           b"okhttp3/OkHttpClient", b"androidx/compose/material3/TextKt"):
                with self.subTest(target=target, marker=marker):
                    entries = self.entries()
                    entries[target] += marker
                    with self.assertRaises(ValueError):
                        self.check_entries(entries)
