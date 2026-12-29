/**
 * @projectName com.lzq.dusk.core.i18n
 * @author Lzq
 * @date Created by Lzq on 2026/12/29 15:45
 * @version 2.11.5
 * @description 主库资源解析器双语文案、回退与全量映射测试
 */
package com.lzq.dusk.core.i18n

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.w3c.dom.Element

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "zh-rCN")
class DuskErrorTextTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        originalLocale = Locale.getDefault()
        DuskContainer.reset()
        DuskContainer.current().application = application
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
        Locale.setDefault(originalLocale)
    }

    @Test
    fun resolvesChineseByDefaultForErrorAndTextKeys() {
        assertEquals(
            "缺少权限：CAMERA",
            DuskErrorText.resolve(
                application,
                DuskErrorKey("dusk_error_camera_missing_permission"),
                "CAMERA",
            ),
        )
        assertEquals(
            "识别结果：abc",
            DuskErrorText.resolve(
                application,
                DuskErrorKey("dusk_text_scan_recognition_result"),
                "abc",
            ),
        )
    }

    @Test
    fun followsAppLocaleChangesWithoutCachingFinalText() {
        val key = DuskErrorKey("dusk_error_camera_missing_permission")

        assertEquals("缺少权限：CAMERA", DuskErrorText.resolve(application, key, "CAMERA"))

        DuskContainer.current().appearanceController.setAppLocales(listOf("en"))
        assertEquals("Missing permission: CAMERA", DuskErrorText.resolve(application, key, "CAMERA"))

        DuskContainer.current().appearanceController.setAppLocales(listOf("zh-CN"))
        assertEquals("缺少权限：CAMERA", DuskErrorText.resolve(application, key, "CAMERA"))
    }

    @Test
    fun nullContextUsesContainerApplication() {
        assertEquals(
            "缺少权限：CAMERA",
            DuskErrorText.resolve(
                null,
                DuskErrorKey("dusk_error_camera_missing_permission"),
                "CAMERA",
            ),
        )
    }

    @Test
    fun returnsKeyWhenApplicationIsUnavailable() {
        DuskContainer.current().application = null
        val key = DuskErrorKey("dusk_error_camera_missing_permission")

        assertEquals(key.value, DuskErrorText.resolve(null, key, "CAMERA"))
        assertEquals(
            "缺少权限：CAMERA",
            DuskErrorText.resolve(application, key, "CAMERA"),
        )
    }

    @Test
    fun returnsKeyForUnknownCrossModuleOrFormatFailure() {
        val unknown = DuskErrorKey("dusk_not_existing_key")
        val crossModule = DuskErrorKey("dusk_ui_error_gallery_provide_image_description")
        val missingArgument = DuskErrorKey("dusk_error_camera_missing_permission")

        assertEquals(unknown.value, DuskErrorText.resolve(application, unknown))
        assertEquals(crossModule.value, DuskErrorText.resolve(application, crossModule))
        assertEquals(missingArgument.value, DuskErrorText.resolve(application, missingArgument))
    }

    @Test
    fun internalEntryPointsResolveExactKeysAndKeepArgumentsInFallbackMessage() {
        assertEquals(
            "缺少权限：CAMERA",
            DuskErrorText.resolveKey("dusk_error_camera_missing_permission", "CAMERA"),
        )
        DuskContainer.current().appearanceController.setAppLocales(listOf("en"))
        assertEquals(
            "Missing permission: CAMERA",
            DuskErrorText.resolveKey(
                application,
                "dusk_error_camera_missing_permission",
                "CAMERA",
            ),
        )

        DuskContainer.current().appearanceController.setAppLocales(emptyList())
        DuskContainer.current().application = null
        val key = DuskErrorKey("dusk_error_work_download_failed")
        assertEquals("dusk_error_work_download_failed: marker", DuskErrorText.resolveMessage(key, "marker"))
        assertEquals(key.value, DuskErrorText.resolve(null, key, "marker"))
    }

    @Test
    fun mapsEveryMainLibraryResourceKey() {
        val keys = readResourceNames("dusk_errors.xml", "dusk_texts.xml")

        assertEquals(326, keys.size)
        keys.forEach { name ->
            val resolved = DuskErrorText.resolve(
                application,
                DuskErrorKey(name),
                "1",
                "2",
                "3",
            )
            assertNotEquals("资源 $name 缺少静态映射", name, resolved)
            assertTrue("资源 $name 不应解析为空", resolved.isNotBlank())
        }
    }

    private fun readResourceNames(vararg fileNames: String): List<String> {
        val valuesDir = findValuesDirectory()
        val names = mutableListOf<String>()
        fileNames.forEach { fileName ->
            val document = DocumentBuilderFactory.newInstance()
                .newDocumentBuilder()
                .parse(File(valuesDir, fileName))
            val nodes = document.getElementsByTagName("string")
            for (index in 0 until nodes.length) {
                names += (nodes.item(index) as Element).getAttribute("name")
            }
        }
        return names
    }

    private fun findValuesDirectory(): File {
        var current: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(6) {
            val root = current ?: return@repeat
            listOf(
                File(root, "dusk/src/main/res/values"),
                File(root, "src/main/res/values"),
            ).firstOrNull { it.isDirectory }?.let { return it }
            current = root.parentFile
        }
        error("未找到 dusk 资源目录")
    }
}
