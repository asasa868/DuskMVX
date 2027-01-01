# @projectName DuskMVX.scripts.tests
# @author Lzq
# @date Created by Lzq on 2026/12/15 16:42
# @version 2.8.0
# @description 验证真实译文及翻译工作流的拒绝路径
"""在临时目录构造错误译文，确保命令返回失败且能定位资源。"""
from contextlib import redirect_stderr, redirect_stdout
from io import StringIO
from pathlib import Path
import os
import subprocess
import sys
import unittest

from scripts import check_translations as translations
from scripts.tests.recycle_case import RecycledTestCase


class TranslationTest(unittest.TestCase):
    def test_shipped_catalog_and_pseudo_previews(self):
        source = translations.check()
        self.assertIn(translations.DEBUG_RES, translations.RES_DIRS)
        self.assertIn(('plurals', 'dusk_download_summary'), source)
        self.assertIn(('string', 'dusk_recovery_message'), source)
        self.assertIn(('string', 'dusk_error_framework_not_initialized'), source)
        self.assertIn(('string', 'dusk_error_update_verification_failed'), source)
        self.assertIn(('string', 'dusk_text_debug_panel_hidden'), source)
        self.assertIn(('string', 'dusk_debug_text_runtime_panel_title'), source)
        self.assertIn(('string', 'dusk_debug_text_duration_minutes_seconds'), source)
        self.assertTrue((translations.RES / 'values-en').is_dir())
        self.assertTrue((translations.DEBUG_RES / 'values-en').is_dir())
        # 默认扫描同时覆盖 dusk-ui 的格式参数与图形库文案。
        self.assertIn(('string', 'dusk_ui_gallery_page'), source)
        self.assertIn(('string', 'dusk_ui_action_confirm'), source)
        self.assertIn(('string', 'dusk_ui_error_gallery_provide_image_description'), source)
        self.assertIn(('string', 'dusk_ui_text_preview_dusk_ui'), source)
        names = [name for (_, name) in source]
        self.assertEqual(256, sum(name.startswith('dusk_error_') for name in names))
        self.assertEqual(78, sum(name.startswith('dusk_text_') for name in names))
        self.assertEqual(295, sum(name.startswith('dusk_debug_text_') for name in names))
        self.assertEqual(50, sum(name.startswith('dusk_ui_error_') for name in names))
        self.assertEqual(42, sum(name.startswith('dusk_ui_text_') for name in names))
        self.assertEqual(755, len(source))
        english = translations.read_catalog(translations.RES / 'values-en')
        self.assertEqual({'one', 'other'}, set(english[('plurals', 'dusk_download_summary')]))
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
        (self.res / 'values-en').mkdir()
        (self.res / 'values' / 'strings.xml').write_text(
            '<resources><string name="title">离线阅读</string>'
            '<string name="internal" translatable="false">内部标记</string>'
            '<plurals name="articles"><item quantity="other">%1$d 篇</item></plurals></resources>',
            encoding='utf-8',
        )
        self.english = self.res / 'values-en' / 'strings.xml'
        self.english_valid = (
            '<resources><string name="title">Offline reading</string>'
            '<plurals name="articles"><item quantity="one">%1$d article</item>'
            '<item quantity="other">%1$d articles</item></plurals></resources>'
        )
        self.english.write_text(self.english_valid, encoding='utf-8')
        self.target = self.res / 'values-de' / 'titles.xml'
        self.valid = ('<resources><string name="title">Offline lesen</string>'
                      '<plurals name="articles"><item quantity="one">%1$d Beitrag</item>'
                      '<item quantity="other">%1$d Beiträge</item></plurals></resources>')
        self.target.write_text(self.valid, encoding='utf-8')

    def assert_check_fails(self, *expected):
        errors = StringIO()
        with redirect_stderr(errors):
            self.assertEqual(1, translations.main(['--res', str(self.res)]))
        for text in expected:
            self.assertIn(text, errors.getvalue())

    def test_extra_local_plural_forms_and_nontranslatable_source_are_allowed(self):
        self.target.write_text(self.valid, encoding='utf-8')
        self.assertEqual(2, len(translations.check(self.res)))

    def test_bad_translations_return_nonzero_with_diagnostics(self):
        for old, new, reason in (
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

    def test_missing_english_key_returns_nonzero(self):
        self.english.write_text(
            self.english_valid.replace('<string name="title">Offline reading</string>', ''),
            encoding='utf-8',
        )
        self.assert_check_fails('values-en', '缺少', 'title')

    def test_extra_english_key_returns_nonzero(self):
        self.english.write_text(
            self.english_valid.replace(
                '</resources>',
                '<string name="extra">Text</string></resources>',
            ),
            encoding='utf-8',
        )
        self.assert_check_fails('values-en', '多余', 'extra')

    def test_english_placeholder_mismatch_returns_nonzero(self):
        self.english.write_text(
            self.english_valid.replace('%1$d articles', '%2$d articles'),
            encoding='utf-8',
        )
        self.assert_check_fails('values-en', '格式参数')

    def test_english_plural_missing_one_returns_nonzero(self):
        self.english.write_text(
            self.english_valid.replace('<item quantity="one">%1$d article</item>', ''),
            encoding='utf-8',
        )
        self.assert_check_fails('values-en', 'one')

    def test_missing_english_directory_returns_nonzero(self):
        root = self.temporary_directory('duskmvx-translations-no-en-')
        (root / 'values').mkdir()
        (root / 'values-de').mkdir()
        (root / 'values' / 'strings.xml').write_text(
            '<resources><string name="title">离线阅读</string></resources>',
            encoding='utf-8',
        )
        (root / 'values-de' / 'strings.xml').write_text(
            '<resources><string name="title">Offline lesen</string></resources>',
            encoding='utf-8',
        )
        with self.assertRaisesRegex(ValueError, 'values-en'):
            translations.check(root)

    def test_partial_other_language_translations_are_allowed(self):
        self.target.write_text(
            '<resources><string name="title">Offline lesen</string></resources>',
            encoding='utf-8',
        )
        french = self.res / 'values-fr' / 'strings.xml'
        french.parent.mkdir()
        french.write_text(
            '<resources><plurals name="articles"><item quantity="other">%1$d articles</item>'
            '</plurals></resources>',
            encoding='utf-8',
        )
        self.assertEqual(2, len(translations.check(self.res)))
        self.assertEqual(0, translations.main(['--res', str(self.res)]))

    def test_unknown_key_in_other_language_returns_nonzero(self):
        french = self.res / 'values-fr' / 'strings.xml'
        french.parent.mkdir()
        french.write_text(
            '<resources><string name="ghost">Fantôme</string></resources>',
            encoding='utf-8',
        )
        self.assert_check_fails('values-fr', '默认资源不存在', 'ghost')

    def test_placeholder_mismatch_in_other_language_returns_nonzero(self):
        french = self.res / 'values-fr' / 'strings.xml'
        french.parent.mkdir()
        french.write_text(
            '<resources><string name="title">Lecture hors ligne</string>'
            '<plurals name="articles"><item quantity="other">%2$d articles</item>'
            '</plurals></resources>',
            encoding='utf-8',
        )
        self.assert_check_fails('values-fr', '格式参数')

    def test_nontranslatable_translation_returns_nonzero(self):
        self.target.write_text(
            '<resources><string name="title" translatable="false">Offline lesen</string>'
            '<plurals name="articles"><item quantity="one">%1$d Beitrag</item>'
            '<item quantity="other">%1$d Beiträge</item></plurals></resources>',
            encoding='utf-8',
        )
        self.assert_check_fails('values-de', '译文不可禁用翻译')

    def test_empty_resource_tree_is_not_a_pass(self):
        with self.assertRaisesRegex(ValueError, '没有可翻译资源'):
            translations.check(self.res / 'missing')


class MultipleResourceRootTest(RecycledTestCase):
    def setUp(self):
        base = self.temporary_directory('duskmvx-translations-')
        self.dusk = base / 'dusk'
        self.debug = base / 'debug'
        self.ui = base / 'dusk-ui'
        for root in (self.dusk, self.debug, self.ui):
            (root / 'values').mkdir(parents=True)
            (root / 'values-en').mkdir(parents=True)
        (self.dusk / 'values' / 'strings.xml').write_text(
            '<resources><string name="title">离线阅读</string></resources>', encoding='utf-8')
        (self.dusk / 'values-en' / 'strings.xml').write_text(
            '<resources><string name="title">Offline</string></resources>', encoding='utf-8')
        self.debug_default = self.debug / 'values' / 'debug.xml'
        self.debug_english = self.debug / 'values-en' / 'debug.xml'
        self.debug_default_text = (
            '<resources><string name="debug_title">调试第 %1$d 项，共 %2$d 项</string>'
            '<string name="debug_keep">调试保留项</string></resources>'
        )
        self.debug_english_text = (
            '<resources><string name="debug_title">Debug item %1$d of %2$d</string>'
            '<string name="debug_keep">Debug keep</string></resources>'
        )
        self.debug_default.write_text(self.debug_default_text, encoding='utf-8')
        self.debug_english.write_text(self.debug_english_text, encoding='utf-8')
        (self.ui / 'values' / 'strings.xml').write_text(
            '<resources><string name="gallery_page">第 %1$d 张，共 %2$d 张</string></resources>', encoding='utf-8')
        (self.ui / 'values-en' / 'strings.xml').write_text(
            '<resources><string name="gallery_page">Image %1$d of %2$d</string></resources>', encoding='utf-8')

    def run_cli(self, *arguments, env=None):
        child_env = dict(os.environ if env is None else env, PYTHONIOENCODING='utf-8:strict')
        return subprocess.run(
            [sys.executable, '-B', '-X', 'utf8', str(translations.__file__), *arguments],
            cwd=self.dusk.parent, env=child_env, capture_output=True,
            encoding='utf-8', errors='strict', timeout=30,
        )

    def test_cli_default_roots_keep_counts_and_order(self):
        result = self.run_cli()
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertEqual('', result.stderr)
        main, debug, ui = translations.RES_DIRS
        self.assertEqual([
            f'翻译校验通过：{main}，共 338 项资源',
            f'翻译校验通过：{debug}，共 295 项资源',
            f'翻译校验通过：{ui}，共 122 项资源',
        ], result.stdout.splitlines())

    def test_cli_normalizes_relative_roots_without_making_them_absolute(self):
        result = self.run_cli('--res', './debug//', '--res', './dusk/')

        self.assertEqual(0, result.returncode, result.stderr)
        self.assertEqual('', result.stderr)
        self.assertEqual([
            '翻译校验通过：debug，共 2 项资源',
            '翻译校验通过：dusk，共 1 项资源',
        ], result.stdout.splitlines())

    def test_cli_preserves_chinese_success_output_with_gbk_environment(self):
        env = dict(os.environ, PYTHONIOENCODING='gbk')

        result = self.run_cli('--res', 'dusk', env=env)

        self.assertEqual(0, result.returncode, result.stderr)
        self.assertEqual('', result.stderr)
        self.assertEqual(['翻译校验通过：dusk，共 1 项资源'], result.stdout.splitlines())
        self.assertEqual('gbk', env['PYTHONIOENCODING'])

    def test_cli_preserves_chinese_error_output_with_gbk_environment(self):
        env = dict(os.environ, PYTHONIOENCODING='gbk')
        self.debug_english.write_text(
            self.debug_english_text.replace('%2$d', '%2$s'), encoding='utf-8',
        )

        result = self.run_cli('--res', 'dusk', '--res', 'debug', env=env)

        self.assertEqual(1, result.returncode)
        self.assertEqual('', result.stdout)
        self.assertTrue(result.stderr.startswith('翻译校验失败，'), result.stderr)
        self.assertIn('debug_title', result.stderr)
        self.assertIn('格式参数不一致', result.stderr)

    def test_cli_same_name_in_different_resource_types_is_allowed(self):
        for directory in ('values', 'values-en'):
            (self.ui / directory / 'strings.xml').write_text(
                '<resources><plurals name="title"><item quantity="one">%1$d</item>'
                '<item quantity="other">%1$d</item></plurals></resources>', encoding='utf-8')
        result = self.run_cli('--res', self.ui, '--res', self.dusk)
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertEqual('', result.stderr)
        self.assertEqual([f'翻译校验通过：{root}，共 1 项资源' for root in (self.ui, self.dusk)],
                         result.stdout.splitlines())

    def test_cli_duplicate_in_last_root_rejects_all_output_before_preview(self):
        for directory in ('values', 'values-en'):
            (self.ui / directory / 'strings.xml').write_text(
                '<resources><string name="title">%1$s</string></resources>', encoding='utf-8')
        result = self.run_cli('--res', self.dusk, '--res', self.debug, '--res', self.ui,
                              '--pseudo', 'en-XA')
        self.assertEqual(1, result.returncode)
        self.assertEqual('', result.stdout)
        self.assertIn(f'翻译校验失败，{self.ui} 资源名与先前资源根重复', result.stderr)
        self.assertIn("('string', 'title')", result.stderr)

    def test_multiple_roots_are_checked_together(self):
        source = translations.check((self.dusk, self.debug, self.ui))
        self.assertEqual(
            {
                ('string', 'title'),
                ('string', 'debug_title'),
                ('string', 'debug_keep'),
                ('string', 'gallery_page'),
            },
            set(source),
        )
        output = StringIO()
        with redirect_stdout(output):
            self.assertEqual(
                0,
                translations.main([
                    '--res', str(self.dusk), '--res', str(self.debug), '--res', str(self.ui),
                ]),
            )
        self.assertIn(str(self.debug), output.getvalue())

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

    def test_debug_missing_english_key_returns_nonzero(self):
        self.debug_english.write_text(
            '<resources><string name="debug_keep">Debug keep</string></resources>',
            encoding='utf-8',
        )
        errors = StringIO()
        with redirect_stderr(errors):
            self.assertEqual(
                1,
                translations.main([
                    '--res', str(self.dusk), '--res', str(self.debug), '--res', str(self.ui),
                ]),
            )
        self.assertIn('values-en', errors.getvalue())
        self.assertIn('缺少', errors.getvalue())
        self.assertIn('debug_title', errors.getvalue())

    def test_debug_extra_english_key_returns_nonzero(self):
        self.debug_english.write_text(
            self.debug_english_text.replace(
                '</resources>',
                '<string name="debug_extra">Extra</string></resources>',
            ),
            encoding='utf-8',
        )
        errors = StringIO()
        with redirect_stderr(errors):
            self.assertEqual(
                1,
                translations.main([
                    '--res', str(self.dusk), '--res', str(self.debug), '--res', str(self.ui),
                ]),
            )
        self.assertIn('values-en', errors.getvalue())
        self.assertIn('多余', errors.getvalue())
        self.assertIn('debug_extra', errors.getvalue())

    def test_debug_placeholder_mismatch_returns_nonzero(self):
        self.debug_english.write_text(
            '<resources><string name="debug_title">Debug item %1$d of %1$d</string>'
            '<string name="debug_keep">Debug keep</string></resources>',
            encoding='utf-8',
        )
        errors = StringIO()
        with redirect_stderr(errors):
            self.assertEqual(
                1,
                translations.main([
                    '--res', str(self.dusk), '--res', str(self.debug), '--res', str(self.ui),
                ]),
            )
        self.assertIn('values-en', errors.getvalue())
        self.assertIn('格式参数', errors.getvalue())
