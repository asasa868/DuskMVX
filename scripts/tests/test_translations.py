# @projectName DuskMVX.scripts.tests
# @author Lzq
# @date Created by Lzq on 2026/12/15 16:42
# @version 2.8.0
# @description 验证真实译文及翻译工作流的拒绝路径
"""在临时目录构造错误译文，确保命令返回失败且能定位资源。"""
from contextlib import redirect_stderr, redirect_stdout
from io import StringIO
from pathlib import Path
import unittest

from scripts import check_translations as translations
from scripts.tests.recycle_case import RecycledTestCase


class TranslationTest(unittest.TestCase):
    def test_shipped_catalog_and_pseudo_previews(self):
        source = translations.check()
        self.assertIn(('plurals', 'dusk_download_summary'), source)
        self.assertIn(('string', 'dusk_recovery_message'), source)
        self.assertTrue((translations.RES / 'values-de').is_dir())
        # 默认扫描同时覆盖 dusk-ui 的格式参数与图形库文案。
        self.assertIn(('string', 'dusk_ui_gallery_page'), source)
        self.assertIn(('string', 'dusk_ui_action_confirm'), source)
        self.assertEqual(34, len(source))
        for locale in ('en-XA', 'ar-XB'):
            output = StringIO()
            with redirect_stdout(output):
                self.assertEqual(0, translations.main(['--pseudo', locale]))
            self.assertIn('dusk_download_summary', output.getvalue())
            self.assertIn('%1$d', output.getvalue())

    def test_pseudo_expands_and_reverses_only_literal_runs(self):
        text = '已下载 %1$d 篇，进度 %2$.1f%%'
        long_text = translations.pseudo(text, 'en-XA')
        reverse = translations.pseudo(text, 'ar-XB')

        self.assertGreater(len(long_text), len(text) * 1.3)
        self.assertTrue(long_text.startswith('[') and long_text.endswith(']'))
        self.assertTrue(reverse.startswith('\u2067') and reverse.endswith('\u2069'))
        self.assertIn('\u202c%1$d\u202e', reverse)
        self.assertEqual(reverse.count('\u202e'), reverse.count('\u202c'))
        for preview in (long_text, reverse):
            self.assertEqual(translations.signature(text), translations.signature(preview))

    def test_arguments_allow_reordering_but_keep_types_and_repetitions(self):
        original = translations.signature('%1$s 下载了 %2$d 篇，%1$s 可离线阅读')
        self.assertEqual(original, translations.signature('%2$d %1$s %1$s'))
        self.assertNotEqual(original, translations.signature('%2$d %1$s'))
        self.assertNotEqual(original, translations.signature('%2$s %1$s %1$s'))
        self.assertEqual(translations.signature('%d'), translations.signature('%1$d'))


class InvalidTranslationTest(RecycledTestCase):
    def setUp(self):
        self.res = self.temporary_directory("duskmvx-translations-invalid-")
        (self.res / 'values').mkdir()
        (self.res / 'values-de').mkdir()
        (self.res / 'values' / 'strings.xml').write_text(
            '<resources><string name="title">离线阅读</string>'
            '<string name="internal" translatable="false">内部标记</string>'
            '<plurals name="articles"><item quantity="other">%1$d 篇</item></plurals></resources>',
            encoding='utf-8',
        )
        self.target = self.res / 'values-de' / 'titles.xml'
        self.valid = ('<resources><string name="title">Offline lesen</string>'
                      '<plurals name="articles"><item quantity="one">%1$d Beitrag</item>'
                      '<item quantity="other">%1$d Beiträge</item></plurals></resources>')

    def test_extra_local_plural_forms_and_nontranslatable_source_are_allowed(self):
        self.target.write_text(self.valid, encoding='utf-8')
        self.assertEqual(2, len(translations.check(self.res)))

    def test_bad_translations_return_nonzero_with_diagnostics(self):
        for old, new, reason in (
            ('<string name="title">Offline lesen</string>', '', 'title'),
            ('Offline lesen', '  ', '空文案'),
            ('</resources>', '<string name="extra">Text</string></resources>', 'extra'),
            ('</resources>', '<string name="title">Text</string></resources>', '重复'),
            ('<item quantity="one">%1$d Beitrag</item>', '', 'one'),
            ('"other"', '"few"', 'other'),
            ('"one"', '"other"', '重复'),
            ('"one"', '"once"', '非法'),
            ('%1$d Beitrag', '%2$d Beitrag', '格式参数'),
            ('%1$d Beitrag', '%1$s Beitrag', '格式参数'),
            ('%1$d Beitrag', 'Ein Beitrag', '格式参数'),
            ('%1$d Beitrag', '%1$q Beitrag', '格式符非法'),
            ('</resources>', '', '解析失败'),
        ):
            with self.subTest(old=old, new=new):
                self.target.write_text(self.valid.replace(old, new), encoding='utf-8')
                errors = StringIO()
                with redirect_stderr(errors):
                    self.assertEqual(1, translations.main(['--res', str(self.res)]))
                self.assertIn(reason, errors.getvalue())
                self.assertIn('values-de', errors.getvalue())

    def test_empty_resource_tree_is_not_a_pass(self):
        with self.assertRaisesRegex(ValueError, '没有可翻译资源'):
            translations.check(self.res / 'missing')


class MultipleResourceRootTest(RecycledTestCase):
    def setUp(self):
        base = self.temporary_directory('duskmvx-translations-')
        self.dusk = base / 'dusk'
        self.ui = base / 'dusk-ui'
        for root in (self.dusk, self.ui):
            (root / 'values').mkdir(parents=True)
            (root / 'values-en').mkdir(parents=True)
        (self.dusk / 'values' / 'strings.xml').write_text(
            '<resources><string name="title">离线阅读</string></resources>', encoding='utf-8')
        (self.dusk / 'values-en' / 'strings.xml').write_text(
            '<resources><string name="title">Offline</string></resources>', encoding='utf-8')
        (self.ui / 'values' / 'strings.xml').write_text(
            '<resources><string name="gallery_page">第 %1$d 张，共 %2$d 张</string></resources>', encoding='utf-8')
        (self.ui / 'values-en' / 'strings.xml').write_text(
            '<resources><string name="gallery_page">Image %1$d of %2$d</string></resources>', encoding='utf-8')

    def test_multiple_roots_are_checked_together(self):
        source = translations.check((self.dusk, self.ui))
        self.assertEqual({('string', 'title'), ('string', 'gallery_page')}, set(source))
        self.assertEqual(0, translations.main(['--res', str(self.dusk), '--res', str(self.ui)]))

    def test_format_error_in_second_root_returns_nonzero(self):
        (self.ui / 'values-en' / 'strings.xml').write_text(
            '<resources><string name="gallery_page">Image %1$s of %2$d</string></resources>', encoding='utf-8')
        errors = StringIO()
        with redirect_stderr(errors):
            self.assertEqual(1, translations.main(['--res', str(self.dusk), '--res', str(self.ui)]))
        self.assertIn('values-en', errors.getvalue())
        self.assertIn('格式参数', errors.getvalue())

    def test_duplicate_resource_name_across_roots_is_rejected(self):
        (self.ui / 'values' / 'strings.xml').write_text(
            '<resources><string name="title">重复名称</string></resources>', encoding='utf-8')
        (self.ui / 'values-en' / 'strings.xml').write_text(
            '<resources><string name="title">Duplicate</string></resources>', encoding='utf-8')
        with self.assertRaisesRegex(ValueError, '重复'):
            translations.check((self.dusk, self.ui))
