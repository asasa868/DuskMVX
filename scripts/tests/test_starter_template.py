# @projectName DuskMVX.scripts.tests
# @author Lzq
# @date Created by Lzq on 2026/12/24 12:05
# @version 2.11.0
# @description 校验启动模板可独立复制的目录边界、模块副本与文件头
"""静态核对 starter 模板不引用仓库外示例目录，并携带完整业务模块与文件头。"""
from pathlib import Path
import re
import shutil
import unittest

from scripts.tests.recycle_case import RecycledTestCase

ROOT = Path(__file__).resolve().parents[2]
STARTER = ROOT / "examples/starter"


class StarterTemplateTest(RecycledTestCase):
    def test_settings_only_include_local_modules(self):
        text = (STARTER / "settings.gradle.kts").read_text(encoding="utf-8")
        self.assertIn('include(":ui-modules")', text)
        self.assertNotIn("projectDir", text)
        self.assertNotIn("../wanandroid", text)
        self.assertNotIn("examples/wanandroid", text)

    def test_template_files_do_not_reference_external_example_directories(self):
        for path in sorted(STARTER.rglob("*")):
            if not path.is_file():
                continue
            self.assertFalse(path.is_symlink(), path)
            text = path.read_text(encoding="utf-8")
            with self.subTest(path=path.relative_to(ROOT).as_posix()):
                self.assertNotIn("../wanandroid", text)
                self.assertNotIn("examples/wanandroid", text)

    def test_bundled_ui_modules_copy_is_complete_and_unpublished(self):
        module = STARTER / "ui-modules"
        build = (module / "build.gradle.kts").read_text(encoding="utf-8")
        self.assertIn('id("com.android.library")', build)
        self.assertNotIn("maven-publish", build)
        sources = sorted((module / "src/main/java/com/example/duskmvx/wanandroid/ui/modules").glob("*/*.kt"))
        self.assertGreaterEqual(len(sources), 10)
        relative = {path.relative_to(module / "src/main/java/com/example/duskmvx/wanandroid/ui/modules").as_posix()
                    for path in sources}
        for expected in ("account/Accounts.kt", "favorite/Favorites.kt", "history/History.kt",
                         "message/Messages.kt", "search/Search.kt", "settings/Settings.kt",
                         "store/RecordStore.kt", "common/ModulePage.kt"):
            self.assertIn(expected, relative)

    def test_all_template_kotlin_files_keep_standard_headers(self):
        files = sorted(STARTER.rglob("*.kt"))
        self.assertGreater(len(files), 10)
        for path in files:
            header = path.read_text(encoding="utf-8")[:600]
            with self.subTest(path=path.relative_to(ROOT).as_posix()):
                self.assertTrue(header.lstrip().startswith("/**"))
                for marker in ("@projectName", "@author Lzq", "@date", "@version", "@description"):
                    self.assertIn(marker, header)

    def test_template_copy_is_self_contained(self):
        copy = self.temporary_directory("duskmvx-starter-") / "starter"

        shutil.copytree(STARTER, copy)

        self.assertTrue((copy / "ui-modules/src/main/java/com/example/duskmvx/wanandroid/ui/modules/account/Accounts.kt").is_file())
        settings = (copy / "settings.gradle.kts").read_text(encoding="utf-8")
        self.assertFalse(re.search(r"\.\./", settings.split('if (providers.gradleProperty("duskVersion")')[0]))


if __name__ == "__main__":
    unittest.main()
