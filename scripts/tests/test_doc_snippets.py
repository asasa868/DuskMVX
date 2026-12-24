"""文档同源脚本 doc_snippets.py 的离线单元测试。"""

from __future__ import annotations

import importlib.util
import sys
from pathlib import Path
from unittest.mock import patch
import unittest

from scripts.tests.recycle_case import RecycledTestCase

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("duskmvx_doc_snippets", ROOT / "scripts" / "doc_snippets.py")
doc_snippets = importlib.util.module_from_spec(SPEC)
sys.modules[SPEC.name] = doc_snippets
SPEC.loader.exec_module(doc_snippets)


class DocSnippetsTest(RecycledTestCase):
    def setUp(self):
        self.root = self.temporary_directory("duskmvx-snip-")
        (self.root / "src").mkdir(parents=True)
        (self.root / "docs/api/usage").mkdir(parents=True)
        (self.root / "README.md").write_text("[指南](docs/api/usage/guide.zh-CN.md)\n", encoding="utf-8")

        self.src_file = self.root / "src/Demo.kt"
        self.src_file.write_text(
            "class Demo {\n"
            "    // region snippet:demo.hello\n"
            "    fun hello(): String {\n"
            "        return \"hi\"\n"
            "    }\n"
            "    // endregion snippet:demo.hello\n"
            "}\n",
            encoding="utf-8",
        )
        self.guide_rel = "docs/api/usage/guide.zh-CN.md"
        self.guide_file = self.root / self.guide_rel

    def test_sync_and_check_roundtrip(self):
        self.guide_file.write_text(
            "# 指南\n\n"
            "<!-- snippet:begin id=demo.hello source=src/Demo.kt -->\n"
            "```kotlin\n"
            "old()\n"
            "```\n"
            "<!-- snippet:end id=demo.hello -->\n",
            encoding="utf-8",
        )

        # 未同步前 check 应失败
        ok_before, errs_before, _ = doc_snippets.run_tool(self.root, sync=False, managed_docs=[self.guide_rel])
        self.assertFalse(ok_before)
        self.assertTrue(any("不一致" in e for e in errs_before))

        # 同步回写并再次 check 应通过
        ok_sync, errs_sync, _ = doc_snippets.run_tool(self.root, sync=True, managed_docs=[self.guide_rel])
        self.assertTrue(ok_sync, errs_sync)
        self.assertIn('fun hello(): String {\n    return "hi"\n}', self.guide_file.read_text(encoding="utf-8"))

        ok_after, errs_after, _ = doc_snippets.run_tool(self.root, sync=False, managed_docs=[self.guide_rel])
        self.assertTrue(ok_after, errs_after)

    def test_unbound_code_fence_blocked_and_compile_fail_allowed(self):
        # 未绑定锚点的 kotlin 块在受管文档中必须被阻断
        self.guide_file.write_text(
            "# 指南\n\n```kotlin\nprintln(1)\n```\n",
            encoding="utf-8",
        )
        ok_unbound, errs_unbound, _ = doc_snippets.run_tool(self.root, sync=False, managed_docs=[self.guide_rel])
        self.assertFalse(ok_unbound)
        self.assertTrue(any("必须绑定" in e for e in errs_unbound))

        # 显式标记 compile-fail 的负向反例允许放行
        self.guide_file.write_text(
            '# 指南\n\n<!-- snippet:compile-fail reason="反例" -->\n```kotlin\nval x = missing()\n```\n',
            encoding="utf-8",
        )
        ok_cf, errs_cf, _ = doc_snippets.run_tool(self.root, sync=False, managed_docs=[self.guide_rel])
        self.assertTrue(ok_cf, errs_cf)

    def test_unclassified_document_code_block_is_blocked(self):
        unclassified = self.root / "docs/unclassified.md"
        unclassified.write_text("# 未归类\n\n```kotlin\nval x = 1\n```\n", encoding="utf-8")

        ok, errs, _ = doc_snippets.run_tool(self.root, sync=False, managed_docs=[], skip_links=True)

        self.assertFalse(ok)
        self.assertTrue(any("未归类" in e and "docs/unclassified.md" in e for e in errs))

    def test_exempt_document_may_keep_illustrative_code_blocks(self):
        exempt = self.root / "docs/exempt.md"
        exempt.write_text("# 豁免\n\n```kotlin\nval x = 1\n```\n", encoding="utf-8")

        with patch.dict(doc_snippets.EXEMPT_DOCS, {"docs/exempt.md": "测试豁免理由"}):
            ok, errs, _ = doc_snippets.run_tool(self.root, sync=False, managed_docs=[], skip_links=True)

        self.assertTrue(ok, errs)

    def test_shipped_document_registry_classifies_every_code_block(self):
        self.assertFalse(set(doc_snippets.DEFAULT_MANAGED_DOCS) & set(doc_snippets.EXEMPT_DOCS))

        ok, errs, _ = doc_snippets.run_tool(ROOT, sync=False, skip_links=True)

        self.assertTrue(ok, errs)
        self.assertIn("docs/dusk-2.10-upgrade-from-2.9.zh-CN.md", doc_snippets.EXEMPT_DOCS)
        self.assertIn("docs/ui/preview.md", doc_snippets.EXEMPT_DOCS)

    def test_broken_relative_link_and_bad_region_fail(self):
        # 断链检查
        self.guide_file.write_text("[不存在](missing.md)\n", encoding="utf-8")
        ok_link, errs_link, _ = doc_snippets.run_tool(self.root, sync=False, managed_docs=[self.guide_rel])
        self.assertFalse(ok_link)
        self.assertTrue(any("相对链接目标不存在" in e for e in errs_link))

        # 源码重复或未闭合锚点检查
        bad_src = self.root / "src/Bad.kt"
        bad_src.write_text("// region snippet:dup\nval a = 1\n", encoding="utf-8")
        with self.assertRaises(ValueError):
            doc_snippets.extract_source_snippets(bad_src)


if __name__ == "__main__":
    unittest.main()
