# @projectName DuskMVX.scripts.tests
# @author Lzq
# @date Created by Lzq on 2026/12/22 14:10
# @version 2.10.0
# @description 验证 UI 边界门禁的正反例与真实失败退出码
"""在临时目录构造边界样例，确保违规场景稳定返回非零且合规样例通过。"""
from contextlib import redirect_stderr, redirect_stdout
from io import StringIO
from pathlib import Path
import unittest

from scripts import check_ui_boundaries as boundaries
from scripts.tests.recycle_case import RecycledTestCase


class UiBoundaryTest(RecycledTestCase):
    def setUp(self):
        self.root = self.temporary_directory("duskmvx-ui-boundary-")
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
        for fixture in boundaries.UI_CONSUMER_FIXTURES:
            base = f"scripts/fixtures/{fixture}"
            self.write(base + "/settings.gradle.kts", 'includeBuild("../../..")\n')
            self.write(base + "/build.gradle.kts",
                       'dependencies { implementation("io.github.asasa868:Dusk-ui")\n'
                       'testImplementation("org.robolectric:robolectric:4.18.1") }\n')
            self.write(base + "/src/main/kotlin/Fixture.kt", "package fixture\n")
            self.write(base + "/src/test/kotlin/FixtureTest.kt",
                       "import org.robolectric.RobolectricTestRunner\nimport androidx.compose.ui.test.*\n")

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

    def test_new_reverse_references_fail_for_every_import_form_and_qualified_call(self):
        for reference in (
            "import com.lzq.dusk.network.http.NetworkPlugin",
            "import com.lzq.dusk.network.http.NetworkPlugin as Client",
            "import com.lzq.dusk.network.http.*",
            "fun create() = com.lzq.dusk.network.http.DuskNetworkRuntime.network()",
            "val type = com.lzq.dusk.`network` /* 间隔 */ .http.NetworkPlugin",
            'val message = "${com.lzq.dusk.network.http.DuskNetworkRuntime.network()}"',
        ):
            with self.subTest(reference=reference):
                self.write("dusk/src/main/kotlin/Probe.kt", "package com.lzq.dusk.core.di\n" + reference)
                self.assert_violation("dusk/src/main/kotlin/Probe.kt:2 core → network")

    def test_matching_prefixes_comments_strings_and_test_sources_do_not_create_edges(self):
        self.write("dusk/src/main/kotlin/Probe.kt", '''package com.lzq.dusk.core.di
            import com.lzq.dusk.core.plugin.*
            // import com.lzq.dusk.debug.plugin.*
            /* 外层 /* 内层 */ com.lzq.dusk.camera.X */
            val url = "https://com.lzq.dusk.network.http"
            val raw = """com.lzq.dusk.debug.X()"""
            val escaped = "\\"com.lzq.dusk.storage.Type"
            val ok = other.com.lzq.dusk.network.Type()
            val similar = com.lzq.dusky.debug.X()
        ''')
        self.write("dusk/src/test/kotlin/Test.kt", "package com.lzq.dusk.core\nimport com.lzq.dusk.debug.*")
        self.assertEqual([], boundaries.check(self.root))

    def test_java_static_import_and_forbidden_external_calls_fail(self):
        self.write("dusk/src/release/java/Probe.java", "package com.lzq.dusk.storage;\n"
                   "import static com.lzq.dusk.debug.plugin.DebugRuntime.enabled;\n"
                   "class Probe { Object client = new okhttp3.OkHttpClient(); }")
        self.assert_violation("Probe.java:2 storage → debug")
        self.assert_violation("Probe.java:3 storage → okhttp3")

    def test_removed_storage_debt_is_rejected_in_every_variant(self):
        path = "kotlin/com/lzq/dusk/storage/plugin/RuntimeLocalData.kt"
        package = "package com.lzq.dusk.storage.plugin\n"
        self.write("dusk/src/debug/" + path, package + "internal object RuntimeLocalData")
        self.assertEqual([], boundaries.check(self.root))
        source = package + "import com.lzq.dusk.debug.plugin.DebugRuntime\n"
        for variant in ("main", "debug", "release"):
            self.write(f"dusk/src/{variant}/" + path, source)
            self.assert_violation(f"dusk/src/{variant}/{path}:2 storage → debug")
        self.write("dusk/src/debug/Extra.kt", source)
        self.assert_violation("debug/Extra.kt:2 storage → debug")
        self.write("dusk/src/debug/" + path, source + "val extra = com.lzq.dusk.debug.plugin.DebugPlugin")
        self.assert_violation("RuntimeLocalData.kt:3 storage → debug")

    def test_removed_root_facade_debts_are_rejected_at_original_paths(self):
        cases = (
            ("dusk/src/main/kotlin/com/lzq/dusk/core/plugin/builtin/LoggingPlugin.kt",
             "package com.lzq.dusk.core.plugin.builtin\n",
             "import com.lzq.dusk.Dusk\n", "core", "LoggingPlugin.kt"),
            ("dusk/src/main/kotlin/com/lzq/dusk/camera/DuskCamera.kt",
             "package com.lzq.dusk.camera\n",
             "import com.lzq.dusk.Dusk\n", "camera", "DuskCamera.kt"),
            ("dusk/src/main/kotlin/com/lzq/dusk/camera/capture/CameraXDuskCameraEngine.kt",
             "package com.lzq.dusk.camera.capture\n",
             "import com.lzq.dusk.Dusk\n", "camera", "CameraXDuskCameraEngine.kt"),
            ("dusk/src/main/kotlin/com/lzq/dusk/camera/plugin/DuskCameraRuntime.kt",
             "package com.lzq.dusk.camera.plugin\n",
             "import com.lzq.dusk.DuskMVX\n", "camera", "DuskCameraRuntime.kt"),
            ("dusk/src/main/kotlin/com/lzq/dusk/compose/activity/DuskComposeActivity.kt",
             "package com.lzq.dusk.compose.activity\n",
             "val pending = com.lzq.dusk.Dusk.container()\n", "compose", "DuskComposeActivity.kt"),
            ("dusk/src/main/kotlin/com/lzq/dusk/compose/overlay/DuskCrashRecoveryHost.kt",
             "package com.lzq.dusk.compose.overlay\n",
             "import com.lzq.dusk.Dusk\n", "compose", "DuskCrashRecoveryHost.kt"),
            ("dusk/src/main/kotlin/com/lzq/dusk/media/config/DuskMediaRuntime.kt",
             "package com.lzq.dusk.media.config\n",
             "import com.lzq.dusk.DuskMVX\n", "media", "DuskMediaRuntime.kt"),
            ("dusk/src/main/kotlin/com/lzq/dusk/media/player/DuskPlayer.kt",
             "package com.lzq.dusk.media.player\n",
             "import com.lzq.dusk.Dusk\n", "media", "DuskPlayer.kt"),
            ("dusk/src/main/kotlin/com/lzq/dusk/work/runtime/DuskWorkRuntime.kt",
             "package com.lzq.dusk.work.runtime\n",
             "import com.lzq.dusk.DuskMVX\n", "work", "DuskWorkRuntime.kt"),
        )
        for path, package, reference, source, filename in cases:
            with self.subTest(filename=filename):
                self.write(path, package + "internal object Probe\n")
                self.assertEqual([], boundaries.check(self.root))
                self.write(path, package + reference)
                self.assert_violation(f"{filename}:2 {source} → root")
                self.write(path, package + "internal object Probe\n")

    def test_root_wildcard_fails_while_narrow_core_container_access_passes(self):
        self.write(
            "dusk/src/main/kotlin/com/lzq/dusk/compose/overlay/RuntimeProbe.kt",
            "package com.lzq.dusk.compose.overlay\n"
            "import com.lzq.dusk.core.di.DuskContainer\n"
            "val container = DuskContainer.current()\n",
        )
        self.assertEqual([], boundaries.check(self.root))
        self.write(
            "dusk/src/main/kotlin/com/lzq/dusk/compose/overlay/RuntimeProbe.kt",
            "package com.lzq.dusk.compose.overlay\n"
            "import com.lzq.dusk.*\n",
        )
        self.assert_violation("RuntimeProbe.kt:2 compose → root")

    def test_removed_telemetry_debts_are_rejected(self):
        path = "dusk/src/debug/kotlin/com/lzq/dusk/telemetry/jank/DebugPerformance.kt"
        package = "package com.lzq.dusk.telemetry.jank\n"
        self.write(path, package + "internal object DebugPerformance")
        self.assertEqual([], boundaries.check(self.root))
        for symbol in ("PerformanceAlertKind", "PerformanceAlertSnapshot", "PerformanceBucketSnapshot"):
            with self.subTest(symbol=symbol):
                self.write(path, package + f"import com.lzq.dusk.debug.observe.{symbol}")
                self.assert_violation("DebugPerformance.kt:2 telemetry → debug")
        self.write("dusk/src/debug/Probe.kt", "package com.lzq.dusk.telemetry\nimport com.lzq.dusk.debug.*")
        self.assert_violation("debug/Probe.kt:2 telemetry → debug")

    def test_removed_theme_debts_are_rejected_in_original_token_files(self):
        base = "dusk-ui/src/main/kotlin/com/lzq/dusk/ui/token/"
        package = "package com.lzq.dusk.ui.token\n"
        for filename, symbol in (("DuskGlass.kt", "duskContrast"),
                                 ("DuskTokenSet.kt", "LocalDuskResolvedTheme"),
                                 ("DuskTokenSet.kt", "LocalDuskThemeOptions")):
            with self.subTest(symbol=symbol):
                self.write(base + filename, package + f"import com.lzq.dusk.ui.theme.{symbol}")
                self.assert_violation(f"{filename}:2 ui.token → ui.theme")
        self.write("dusk-ui/src/main/Probe.kt", "package com.lzq.dusk.ui.token\n"
                   "val c = com.lzq.dusk.ui.theme.duskContrast()")
        self.assert_violation("Probe.kt:2 ui.token → ui.theme")

    def test_forward_edges_pass_and_cross_module_back_edges_fail(self):
        self.write("dusk/src/debug/Forward.kt", "package com.lzq.dusk.debug.observe\n"
                   "import com.lzq.dusk.storage.plugin.*\nimport com.lzq.dusk.telemetry.jank.DebugPerformance")
        self.write("dusk-ui/src/main/Forward.kt", "package com.lzq.dusk.ui.theme\n"
                   "import com.lzq.dusk.ui.token.*\nimport com.lzq.dusk.core.ui.*")
        self.assertEqual([], boundaries.check(self.root))
        self.write("dusk/src/main/Reverse.kt", "package com.lzq.dusk\nimport com.lzq.dusk.ui.component.*")
        self.write("dusk-ui/src/main/Reverse.kt", "package com.lzq.dusk.ui.theme\n"
                   "val page = com.lzq.dusk.ui.page.Example()")
        self.assert_violation("root → ui.component")
        self.assert_violation("ui.theme → ui.page")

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

    def test_both_fixtures_scan_all_source_sets(self):
        for fixture in boundaries.UI_CONSUMER_FIXTURES:
            for source_set in ("main", "test", "androidTest"):
                for symbol in ("com.lzq.dusk.ui.modules.account.Accounts",
                               "com.example.app.Example", "examples.app.Sample"):
                    with self.subTest(fixture=fixture, source_set=source_set, symbol=symbol):
                        path = self.write(f"scripts/fixtures/{fixture}/src/{source_set}/kotlin/Bad.kt",
                                          f"import {symbol}\n")
                        try:
                            self.assert_violation(symbol)
                        finally:
                            path.write_text("package fixture\n")

    def test_fixture_production_rejects_controls_and_test_facilities(self):
        for fixture in boundaries.UI_CONSUMER_FIXTURES:
            for symbol in ("androidx.compose.material3.Button", "androidx.compose.material3.*",
                           "com.lzq.dusk.debug.DuskDebug", "org.robolectric.RobolectricTestRunner",
                           "androidx.compose.ui.test.junit4.createComposeRule"):
                with self.subTest(fixture=fixture, symbol=symbol):
                    path = self.write(f"scripts/fixtures/{fixture}/src/main/kotlin/Bad.kt", f"import {symbol}\n")
                    try:
                        expected = next((package for package in boundaries.FORBIDDEN_PRODUCTION_PACKAGES
                                         if symbol.startswith(package + ".")), symbol)
                        self.assert_violation(expected)
                        code, _, stderr = self.invoke()
                        self.assertEqual(1, code)
                        self.assertIn(f"scripts/fixtures/{fixture}/src/main/kotlin/Bad.kt:1", stderr)
                    finally:
                        path.write_text("package fixture\n")

    def test_fixture_test_facilities_are_allowed_in_both_test_sets(self):
        for fixture in boundaries.UI_CONSUMER_FIXTURES:
            for source_set in ("test", "androidTest"):
                self.write(f"scripts/fixtures/{fixture}/src/{source_set}/kotlin/Allowed.kt",
                           "import org.robolectric.RobolectricTestRunner\nimport androidx.compose.ui.test.*\nimport org.junit.Test\n")
        self.assertEqual([], boundaries.check(self.root))

    def test_fixture_dependency_and_settings_negatives(self):
        for fixture in boundaries.UI_CONSUMER_FIXTURES:
            base = f"scripts/fixtures/{fixture}"
            build = self.root / base / "build.gradle.kts"
            good = build.read_text()
            for dependency in ('implementation("io.github.asasa868:Dusk")',
                               'implementation("io.github.asasa868:Dusk-ui:2.10.0")',
                               'implementation("com.github.asasa868.DuskMVX:ui:2.10.0")',
                               'implementation(project(":dusk"))',
                               'add("implementation", "io.github.asasa868:Dusk:2.10.0")',
                               'implementation("org.robolectric:robolectric:4.18.1")'):
                with self.subTest(fixture=fixture, dependency=dependency):
                    build.write_text(good + '\ndependencies { ' + dependency + ' }\n')
                    try:
                        self.assert_violation("生产")
                    finally:
                        build.write_text(good)
            settings = self.root / base / "settings.gradle.kts"
            for extra in ('include(":examples:app")', 'include(":ui-modules")',
                          'includeBuild("../../../examples/wanandroid")'):
                with self.subTest(fixture=fixture, extra=extra):
                    settings.write_text('includeBuild("../../..")\n' + extra)
                    try:
                        self.assert_violation("UI 夹具禁止 include")
                    finally:
                        settings.write_text('includeBuild("../../..")\n')
            settings.write_text('includeBuild("../../..")\n')
            build.write_text(good + '\nplugins { id("maven-publish") }')
            self.assert_violation("仅 dusk 与 dusk-ui")
            build.write_text(good)


if __name__ == "__main__":
    unittest.main()
