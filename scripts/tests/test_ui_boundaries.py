# @projectName DuskMVX.scripts.tests
# @author Lzq
# @date Created by Lzq on 2026/12/22 14:10
# @version 2.10.0
# @description 验证 UI 边界门禁的正反例与真实失败退出码
"""在临时目录构造边界样例，确保违规场景稳定返回非零且合规样例通过。"""
from contextlib import redirect_stderr, redirect_stdout
from io import StringIO
from pathlib import Path
import tempfile
import unittest

from scripts import check_ui_boundaries as boundaries


class UiBoundaryTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory(prefix="duskmvx-ui-boundary-")
        self.addCleanup(self.directory.cleanup)
        self.root = Path(self.directory.name)
        self.write(
            "settings.gradle.kts",
            'include(":dusk")\ninclude(":dusk-ui")\n',
        )
        self.write("gradle.properties", "PUBLISH_UI_ARTIFACT_ID=Dusk-ui\n")
        self.write("dusk/build.gradle.kts", 'plugins { id("maven-publish") }\n')
        self.write(
            "dusk-ui/build.gradle.kts",
            'plugins {\n'
            '    id("com.android.library")\n'
            '    id("maven-publish")\n'
            '}\n'
            'dependencies { api(project(":dusk")) }\n',
        )
        self.write(
            "dusk-ui/src/main/kotlin/com/lzq/dusk/ui/theme/DefaultTheme.kt",
            "package com.lzq.dusk.ui.theme\n"
            "import androidx.compose.material3.ColorScheme\n"
            "import androidx.compose.material3.LocalContentColor\n"
            "import androidx.compose.material3.MaterialTheme\n"
            "import androidx.compose.material3.MotionScheme\n"
            "import androidx.compose.material3.Shapes\n"
            "import androidx.compose.material3.Typography\n"
            "import androidx.compose.material3.darkColorScheme\n"
            "import androidx.compose.material3.dynamicDarkColorScheme\n"
            "import androidx.compose.material3.dynamicLightColorScheme\n"
            "import androidx.compose.material3.lightColorScheme\n"
            "internal fun example() = MaterialTheme.colorScheme\n",
        )
        self.write(
            "dusk-ui/src/test/kotlin/com/lzq/dusk/ui/widget/WidgetFixtureTest.kt",
            "package com.lzq.dusk.ui.widget\n"
            "import android.content.Intent\n"
            "class WidgetFixtureTest {\n"
            '    val target = Intent().setClassName("com.example", "com.example.Main")\n'
            "}\n",
        )
        self.write(
            "examples/wanandroid/ui-modules/build.gradle.kts",
            'plugins {\n    id("com.android.library")\n}\n',
        )

    def write(self, relative, content):
        path = self.root / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")
        return path

    def invoke(self, root=None):
        stdout = StringIO()
        stderr = StringIO()
        with redirect_stdout(stdout), redirect_stderr(stderr):
            code = boundaries.main([str(root or self.root)])
        return code, stdout.getvalue(), stderr.getvalue()

    def assert_violation(self, expected):
        code, stdout, stderr = self.invoke()
        self.assertEqual(1, code)
        self.assertIn(expected, stderr)
        self.assertIn("UI 边界检查失败", stderr)
        self.assertEqual("", stdout)

    def test_compliant_repository_passes(self):
        self.assertEqual([], boundaries.check(self.root))
        code, stdout, stderr = self.invoke()
        self.assertEqual(0, code)
        self.assertIn("UI 边界检查通过", stdout)
        self.assertEqual("", stderr)

    def test_reading_business_package_and_type_fail(self):
        self.write(
            "dusk-ui/src/test/kotlin/com/lzq/dusk/ui/BusinessTest.kt",
            "package com.lzq.dusk.ui\n"
            "import com.lzq.dusk.ui.modules.account.Accounts\n"
            "class BusinessTest {\n    val store: RecordStore? = null\n}\n",
        )
        self.assert_violation("com.lzq.dusk.ui.modules")
        self.assert_violation("RecordStore")

    def test_example_import_and_dependency_fail(self):
        self.write(
            "dusk-ui/src/main/kotlin/com/lzq/dusk/ui/ExampleBridge.kt",
            "package com.lzq.dusk.ui\n"
            "import com.example.duskmvx.wanandroid.ui.modules.account.Accounts\n",
        )
        self.write(
            "dusk-ui/build.gradle.kts",
            'plugins { id("maven-publish") }\n'
            'dependencies { implementation(project(":ui-modules")) }\n',
        )
        self.assert_violation("com.example")
        self.assert_violation("ui-modules")

    def test_material3_control_import_and_qualified_reference_fail(self):
        self.write(
            "dusk-ui/src/main/kotlin/com/lzq/dusk/ui/Regression.kt",
            "package com.lzq.dusk.ui\n"
            "import androidx.compose.material3.Button\n"
            "import androidx.compose.material3.ButtonDefaults\n"
            "import androidx.compose.material3.*\n"
            "internal fun invalid() = androidx.compose.material3.Text(\"x\")\n",
        )
        code, _, stderr = self.invoke()
        self.assertEqual(1, code)
        self.assertIn("androidx.compose.material3.Button", stderr)
        self.assertIn("androidx.compose.material3.*", stderr)
        self.assertIn("androidx.compose.material3.Text", stderr)
        self.assertNotIn("androidx.compose.material3.MaterialTheme", stderr)

    def test_dusk_ui_skin_configuration_fails(self):
        self.write(
            "settings.gradle.kts",
            'include(":dusk")\ninclude(":dusk-ui")\ninclude(":dusk-ui-skin")\n',
        )
        self.write(
            "gradle.properties",
            "PUBLISH_UI_ARTIFACT_ID=Dusk-ui\nPUBLISH_UI_SKIN_ARTIFACT_ID=Dusk-ui-skin\n",
        )
        code, _, stderr = self.invoke()
        self.assertEqual(1, code)
        self.assertIn("dusk-ui-skin", stderr)

    def test_example_ui_modules_publish_configuration_fails(self):
        self.write(
            "examples/wanandroid/ui-modules/build.gradle.kts",
            'plugins {\n'
            '    id("com.android.library")\n'
            '    id("maven-publish")\n'
            '}\n'
            'group = "com.example"\n'
            'version = "1.0"\n',
        )
        self.assert_violation("示例 ui-modules 不得配置发布能力")

    def test_extra_publish_module_fails(self):
        self.write(
            "ui-extra/build.gradle.kts",
            'plugins { id("maven-publish") }\n',
        )
        self.assert_violation("仅 dusk 与 dusk-ui 可以配置 maven-publish")

    def test_comments_and_test_target_literals_do_not_trigger_false_positives(self):
        self.write(
            "dusk-ui/src/main/kotlin/com/lzq/dusk/ui/Documented.kt",
            "package com.lzq.dusk.ui\n"
            "// com.lzq.dusk.ui.modules 与 Button 说明不参与源码检查。\n"
            "/* androidx.compose.material3.Button */\n"
            'internal val note = "com.example 仅作为测试目标文字"\n',
        )
        self.assertEqual([], boundaries.check(self.root))


if __name__ == "__main__":
    unittest.main()
