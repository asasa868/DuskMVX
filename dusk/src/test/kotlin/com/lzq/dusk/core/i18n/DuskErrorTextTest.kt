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
import com.lzq.dusk.R
import com.lzq.dusk.core.di.DuskContainer
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    fun localizedApplicationContextUsesCurrentAppLocaleAndClearsWithContainer() {
        assertNotNull(DuskErrorText.localizedApplicationContext())
        DuskContainer.current().appearanceController.setAppLocales(listOf("en"))

        assertEquals(
            "Authentication",
            DuskErrorText.localizedApplicationContext()
                ?.resources
                ?.getString(R.string.dusk_text_auth_authentication),
        )

        DuskContainer.current().application = null
        assertNull(DuskErrorText.localizedApplicationContext())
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

        assertEquals(334, keys.size)
        keys.forEach { name ->
            val resolved = DuskErrorText.resolve(
                application,
                DuskErrorKey(name),
                1,
                2,
                3,
            )
            assertNotEquals("资源 $name 缺少静态映射", name, resolved)
            assertTrue("资源 $name 不应解析为空", resolved.isNotBlank())
        }
    }

    @Test
    fun resolvesNewSseAndStorageKeysInBothLanguages() {
        assertBilingual(
            "dusk_error_sse_line_limit_exceeded",
            arrayOf<Any?>(123L, 1024),
            "SSE 单行超过上限：实际 123 字节，上限 1024 字节",
            "SSE line exceeds the limit: actual 123 bytes, limit 1024 bytes.",
        )
        assertBilingual(
            "dusk_error_sse_event_data_limit_exceeded",
            arrayOf<Any?>(456L, 4096),
            "SSE 事件数据超过上限：实际 456 字节，上限 4096 字节",
            "SSE event data exceeds the limit: actual 456 bytes, limit 4096 bytes.",
        )
        assertBilingual(
            "dusk_error_sse_field_name_limit_exceeded",
            arrayOf<Any?>(65L, 64),
            "SSE 字段名超过上限：实际 65 字节，上限 64 字节",
            "SSE field name exceeds the limit: actual 65 bytes, limit 64 bytes.",
        )
        assertBilingual(
            "dusk_error_sse_field_value_limit_exceeded",
            arrayOf<Any?>("event", 65L, 64),
            "SSE 字段 event 的值超过上限：实际 65 字节，上限 64 字节",
            "SSE field event value exceeds the limit: actual 65 bytes, limit 64 bytes.",
        )
        assertBilingual(
            "dusk_error_storage_default_datastore_close_failed",
            emptyArray<Any?>(),
            "默认 DataStore 关闭失败",
            "Failed to close the default DataStore.",
        )
        assertBilingual(
            "dusk_error_storage_configuration_reset_discard_stale_datastore",
            emptyArray<Any?>(),
            "存储配置已重置，放弃创建已失效的 DataStore",
            "Storage configuration was reset; discard creation of the stale DataStore.",
        )
        assertBilingual(
            "dusk_error_storage_default_datastore_close_timed_out",
            emptyArray<Any?>(),
            "默认 DataStore 关闭超时",
            "Timed out while closing the default DataStore.",
        )
    }

    private fun assertBilingual(
        key: String,
        args: Array<out Any?>,
        chinese: String,
        english: String,
    ) {
        DuskContainer.current().appearanceController.setAppLocales(emptyList())
        assertEquals(chinese, DuskErrorText.resolve(application, DuskErrorKey(key), *args))

        DuskContainer.current().appearanceController.setAppLocales(listOf("en"))
        assertEquals(english, DuskErrorText.resolve(application, DuskErrorKey(key), *args))
        DuskContainer.current().appearanceController.setAppLocales(emptyList())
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
