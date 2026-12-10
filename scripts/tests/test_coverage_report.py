"""覆盖率统计脚本 coverage_report.py 的离线单元测试。"""

from __future__ import annotations

import importlib.util
import json
import sys
from pathlib import Path
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("duskmvx_coverage_report", ROOT / "scripts" / "coverage_report.py")
coverage_report = importlib.util.module_from_spec(SPEC)
sys.modules[SPEC.name] = coverage_report
SPEC.loader.exec_module(coverage_report)


SAMPLE_API = """\
public final class com/lzq/dawn/DuskMVX {
\tpublic static final field INSTANCE Lcom/lzq/dawn/DuskMVX;
\tpublic final fun initialize (Landroid/app/Application;Lcom/lzq/dawn/DawnConfiguration;)Lcom/lzq/dawn/DawnInitializationResult;
\tpublic static synthetic fun initialize$default (Lcom/lzq/dawn/DuskMVX;Landroid/app/Application;Lcom/lzq/dawn/DawnConfiguration;ILjava/lang/Object;)Lcom/lzq/dawn/DawnInitializationResult;
\tpublic final fun snapshot ()Lcom/lzq/dawn/DawnInitializationSnapshot;
}

public final class com/lzq/dawn/DawnInitializationSnapshot {
\tpublic fun <init> (Z)V
\tpublic final fun component1 ()Z
\tpublic final fun copy (Z)Lcom/lzq/dawn/DawnInitializationSnapshot;
\tpublic fun equals (Ljava/lang/Object;)Z
\tpublic final fun getBound ()Z
\tpublic fun hashCode ()I
\tpublic fun toString ()Ljava/lang/String;
}

public final class com/lzq/dawn/util/log/LogUtils {
\tpublic static final field INSTANCE Lcom/lzq/dawn/util/log/LogUtils;
\tpublic final fun init$dawn ()V
\tpublic final fun i ([Ljava/lang/Object;)V
}

public final class com/lzq/dawn/base/state/BaseViewStateKt {
\tpublic static final fun doOnLoading (Lcom/lzq/dawn/base/state/BaseViewState;Lkotlin/jvm/functions/Function0;)Lcom/lzq/dawn/base/state/BaseViewState;
}

public final class com/lzq/dawn/base/view/IBaseRootView$DefaultImpls {
\tpublic static synthetic fun showLoading$default (Lcom/lzq/dawn/base/view/IBaseRootView;Ljava/lang/String;ILjava/lang/Object;)V
}

public final class com/lzq/dawn/room/DawnRoom {
\tpublic static final field INSTANCE Lcom/lzq/dawn/room/DawnRoom;
\tpublic final fun clear (Ljava/lang/Class;)V
}
"""


class CoverageReportTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(prefix="duskmvx-cov-")
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        (self.root / "dawn/api").mkdir(parents=True)
        (self.root / "examples/demo/src/main/java").mkdir(parents=True)
        (self.root / "docs").mkdir(parents=True)
        self.api_file = self.root / "dawn/api/dawn.api"
        self.api_file.write_text(SAMPLE_API, encoding="utf-8")

    def test_parse_filters_synthetic_internal_and_standard_members(self):
        members, zero_types = coverage_report.parse_dawn_api(self.api_file)
        pairs = {(m["fqn"], m["member"]) for m in members}
        self.assertEqual(
            pairs,
            {
                ("com/lzq/dawn/DuskMVX", "initialize"),
                ("com/lzq/dawn/DuskMVX", "snapshot"),
                ("com/lzq/dawn/DawnInitializationSnapshot", "getBound"),
                ("com/lzq/dawn/util/log/LogUtils", "i"),
                ("com/lzq/dawn/base/state/BaseViewStateKt", "doOnLoading"),
                ("com/lzq/dawn/room/DawnRoom", "clear"),
            },
        )
        self.assertEqual(zero_types, [])

    def test_strips_comments_and_string_literals_while_keeping_templates(self):
        src = '''
        package demo
        import com.lzq.dawn.DuskMVX
        import com.lzq.dawn.DawnInitializationSnapshot
        import com.lzq.dawn.util.log.LogUtils
        import com.lzq.dawn.base.state.doOnLoading

        fun demo(snap: DawnInitializationSnapshot) {
            // LogUtils.i("注释里的调用不应该算覆盖")
            /* DawnInitializationSnapshot.bound */
            val codeText = """
                DuskMVX.initialize(app)
                LogUtils.i("纯展示字符串字面量")
            """
            val tpl = "结果=${snap.bound}"
            val result = DuskMVX.snapshot()
            state.doOnLoading { }
        }
        '''
        stripped = coverage_report.strip_comments_and_strings(src)
        self.assertNotIn("initialize", stripped)
        self.assertNotIn("注释", stripped)
        self.assertIn("snap.bound", stripped)
        self.assertIn("DuskMVX.snapshot()", stripped)

        (self.root / "examples/demo/src/main/java/Demo.kt").write_text(src, encoding="utf-8")
        payload = coverage_report.build_tiers_payload(self.api_file)
        ex_files = coverage_report.scan_source_files(self.root, self.root / "examples")
        summary = coverage_report.evaluate_coverage(payload, ex_files, [])

        hit_map = {(m["fqn"], m["member"]): m["covered"] for m in payload["members"]}
        self.assertTrue(hit_map[("com/lzq/dawn/DuskMVX", "snapshot")])
        self.assertTrue(hit_map[("com/lzq/dawn/DawnInitializationSnapshot", "getBound")])
        self.assertTrue(hit_map[("com/lzq/dawn/base/state/BaseViewStateKt", "doOnLoading")])
        # initialize 与 LogUtils.i 仅出现在注释/展示字面量中，不应被命中
        self.assertFalse(hit_map[("com/lzq/dawn/DuskMVX", "initialize")])
        self.assertFalse(hit_map[("com/lzq/dawn/util/log/LogUtils", "i")])
        self.assertEqual(summary["example_hit"], 3)
        self.assertEqual(summary["total_members"], 6)

    def test_inline_reified_matching_and_cli_thresholds(self):
        src = '''
        package demo
        import com.lzq.dawn.room.DawnRoom
        import com.lzq.dawn.room.DawnRoomDatabase
        import com.lzq.dawn.tools.extensions.viewModel

        fun useRoom(db: DawnRoomDatabase) {
            DawnRoom.register<Db> { }
            val a = DawnRoom.get<Db>("main")
            val b = DawnRoom.get<Db>()
            DawnRoom.prewarm<Db>()
            db.inTransaction<Db> { }
            val vm = activity.viewModel(MyVm::class.java)
            DawnRoom.clear(Db::class.java)
        }
        '''
        (self.root / "examples/demo/src/main/java/RoomUse.kt").write_text(src, encoding="utf-8")
        tiers_path = self.root / "tiers.json"
        payload = coverage_report.build_tiers_payload(self.api_file)
        tiers_path.write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")

        # 覆盖率 1/6 = 16.67%，触发 --min-total 0.40 应返回 1
        code_fail = coverage_report.main(
            [
                "--root",
                str(self.root),
                "--tiers",
                str(tiers_path),
                "--min-total",
                "0.40",
                "--update-tiers",
            ]
        )
        self.assertEqual(code_fail, 1)

        updated = json.loads(tiers_path.read_text(encoding="utf-8"))
        self.assertEqual(sum(1 for item in updated["inline_reified"] if item["covered"]), 6)

        # 降低阈值应返回 0
        code_ok = coverage_report.main(
            [
                "--root",
                str(self.root),
                "--tiers",
                str(tiers_path),
                "--min-l1",
                "0.10",
                "--min-total",
                "0.10",
            ]
        )
        self.assertEqual(code_ok, 0)


if __name__ == "__main__":
    unittest.main()
