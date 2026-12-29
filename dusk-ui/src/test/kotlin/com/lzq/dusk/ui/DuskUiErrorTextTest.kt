/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date Created by Lzq on 2026/12/29 15:45
 * @version 2.11.5
 * @description 界面库资源解析器双语文案、隔离与全量映射测试
 */
package com.lzq.dusk.ui

import android.app.Application
import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.ui.component.media.DuskGalleryImage
import com.lzq.dusk.ui.form.DuskFormController
import com.lzq.dusk.ui.preview.DuskThemePreviewConfig
import com.lzq.dusk.ui.token.DuskShapeTokens
import androidx.compose.ui.unit.dp
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.w3c.dom.Element

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "zh-rCN")
class DuskUiErrorTextTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        originalLocale = Locale.getDefault()
        DuskContainer.reset()
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
        Locale.setDefault(originalLocale)
    }

    @Test
    fun resolvesChineseByDefaultForErrorAndTextKeys() {
        assertEquals(
            "请提供图片描述",
            DuskUiErrorText.resolve(
                application,
                DuskErrorKey("dusk_ui_error_gallery_provide_image_description"),
            ),
        )
        assertEquals(
            "未注册字段 email",
            DuskUiErrorText.resolve(
                application,
                DuskErrorKey("dusk_ui_error_form_field_not_registered"),
                "email",
            ),
        )
        assertEquals(
            "错误",
            DuskUiErrorText.resolve(
                application,
                DuskErrorKey("dusk_ui_text_preview_gallery_error"),
            ),
        )
    }

    @Test
    fun followsAppLocaleChangesWithoutCachingFinalText() {
        val key = DuskErrorKey("dusk_ui_error_form_field_not_registered")

        assertEquals("未注册字段 email", DuskUiErrorText.resolve(application, key, "email"))

        DuskContainer.current().appearanceController.setAppLocales(listOf("en"))
        assertEquals("Field is not registered: email", DuskUiErrorText.resolve(application, key, "email"))

        DuskContainer.current().appearanceController.setAppLocales(emptyList())
        assertEquals("未注册字段 email", DuskUiErrorText.resolve(application, key, "email"))
    }

    @Test
    fun nullContextUsesBridgedApplicationContext() {
        DuskMVX.initialize(application)
        val key = DuskErrorKey("dusk_ui_error_gallery_provide_image_description")

        assertEquals("请提供图片描述", DuskUiErrorText.resolve(null, key))
    }

    @Test
    @Config(qualifiers = "en-rUS")
    fun nullContextUsesBridgedApplicationContextInEnglish() {
        DuskMVX.initialize(application)
        val key = DuskErrorKey("dusk_ui_error_gallery_provide_image_description")

        assertEquals("Provide an image description", DuskUiErrorText.resolve(null, key))
    }

    @Test
    fun nullContextWithoutApplicationReturnsKey() {
        val key = DuskErrorKey("dusk_ui_error_gallery_provide_image_description")

        assertEquals(key.value, DuskUiErrorText.resolve(null, key))
    }

    @Test
    fun explicitContextTakesPriorityOverBridgedApplicationContext() {
        DuskMVX.initialize(application)
        val english = application.createConfigurationContext(
            Configuration(application.resources.configuration).apply {
                setLocales(LocaleList.forLanguageTags("en-US"))
            },
        )
        val key = DuskErrorKey("dusk_ui_error_gallery_provide_image_description")

        assertEquals("请提供图片描述", DuskUiErrorText.resolve(null, key))
        assertEquals("Provide an image description", DuskUiErrorText.resolve(english, key))
    }

    @Test
    fun pureValidatorsUseBridgedContext() {
        DuskMVX.initialize(application)

        val gallery = assertThrows(IllegalArgumentException::class.java) {
            DuskGalleryImage("source", " ")
        }
        assertEquals("请提供图片描述", gallery.message)

        val form = assertThrows(IllegalArgumentException::class.java) {
            DuskFormController().register(" ")
        }
        assertEquals("表单字段名为空或重复  ", form.message)

        val preview = assertThrows(IllegalArgumentException::class.java) {
            DuskThemePreviewConfig(fontScale = 0f)
        }
        assertEquals("预览字体缩放必须为正有限值", preview.message)
    }

    @Test
    @Config(qualifiers = "en-rUS")
    fun pureValidatorsFollowContextLocale() {
        DuskMVX.initialize(application)

        val shape = assertThrows(IllegalArgumentException::class.java) {
            DuskShapeTokens(large = (-1).dp)
        }
        assertEquals("dusk.shape.large must be a non-negative finite dimension", shape.message)
    }

    @Test
    @Config(qualifiers = "en-rUS")
    fun usesContextLocaleWhenNoAppOverrideExists() {
        assertEquals(
            "Provide an image description",
            DuskUiErrorText.resolve(
                application,
                DuskErrorKey("dusk_ui_error_gallery_provide_image_description"),
            ),
        )
    }

    @Test
    fun doesNotResolveMainLibraryUnknownOrFormatFailureKeys() {
        val mainKey = DuskErrorKey("dusk_error_camera_missing_permission")
        val unknown = DuskErrorKey("dusk_ui_not_existing_key")
        val missingArgument = DuskErrorKey("dusk_ui_error_form_field_not_registered")

        assertEquals(mainKey.value, DuskUiErrorText.resolve(application, mainKey))
        assertEquals(unknown.value, DuskUiErrorText.resolve(application, unknown))
        assertEquals(missingArgument.value, DuskUiErrorText.resolve(application, missingArgument))
    }

    @Test
    fun mapsEveryUiLibraryResourceKey() {
        val keys = readResourceNames("dusk_ui_errors.xml", "dusk_ui_texts.xml")

        assertEquals(92, keys.size)
        keys.forEach { name ->
            val resolved = DuskUiErrorText.resolve(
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
                File(root, "dusk-ui/src/main/res/values"),
                File(root, "src/main/res/values"),
            ).firstOrNull { it.isDirectory }?.let { return it }
            current = root.parentFile
        }
        error("未找到 dusk-ui 资源目录")
    }
}
