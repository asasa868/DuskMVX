/**
 * @projectName com.lzq.dusk.core.i18n
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 18:50
 * @version 2.11.5
 * @description: 主库错误与文本解析入口并发只读调用测试
 */
package com.lzq.dusk.core.i18n

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.support.runConcurrently
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "zh-rCN")
class DuskErrorTextConcurrencyTest {
    private val application: Application = ApplicationProvider.getApplicationContext()

    private val cases: List<Pair<DuskErrorKey, Array<Any?>>> = listOf(
        DuskErrorKey("dusk_error_camera_missing_permission") to arrayOf<Any?>("CAMERA"),
        DuskErrorKey("dusk_text_scan_recognition_result") to arrayOf<Any?>("abc"),
        DuskErrorKey("dusk_error_plugin_duplicate_install") to arrayOf<Any?>("demo"),
        DuskErrorKey("dusk_error_notification_channel_id_required") to emptyArray<Any?>(),
    )

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskContainer.current().application = application
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
    }

    @Test
    fun concurrentResolveReturnsStableChineseAndEnglishTranslations() {
        val expectedZh = cases.map { (key, args) -> DuskErrorText.resolve(application, key, *args) }
        cases.forEachIndexed { index, (key, _) ->
            assertNotEquals("资源 ${key.value} 不应回退为键名", key.value, expectedZh[index])
            assertTrue(expectedZh[index].isNotBlank())
        }

        assertConcurrentResolveMatches(expectedZh, useExplicitContext = true)
        assertConcurrentResolveMatches(expectedZh, useExplicitContext = false)

        DuskContainer.current().appearanceController.setAppLocales(listOf("en"))
        val expectedEn = cases.map { (key, args) -> DuskErrorText.resolve(application, key, *args) }
        assertTrue("英文资源应与中文资源存在差异", expectedEn.zip(expectedZh).any { (en, zh) -> en != zh })
        assertConcurrentResolveMatches(expectedEn, useExplicitContext = true)

        DuskContainer.current().appearanceController.setAppLocales(listOf("zh-CN"))
        oldKeys.forEachIndexed { index, key ->
            assertEquals(expectedZh[index], DuskErrorText.resolve(application, key, *cases[index].second))
        }
    }

    @Test
    fun concurrentResolveUnknownAndCrossModuleKeysFallsBackWithoutThrowing() {
        val unknown = DuskErrorKey("dusk_not_existing_concurrency_key")
        val crossModule = DuskErrorKey("dusk_ui_error_gallery_provide_image_description")

        runConcurrently(8, timeoutSeconds = 15) { thread ->
            repeat(100) { index ->
                val key = if ((thread + index) % 2 == 0) unknown else crossModule
                assertEquals(key.value, DuskErrorText.resolve(application, key))
            }
        }
    }

    private val oldKeys = cases.map { it.first }

    private fun assertConcurrentResolveMatches(expected: List<String>, useExplicitContext: Boolean) {
        runConcurrently(8, timeoutSeconds = 15) { thread ->
            repeat(100) { index ->
                val caseIndex = (thread + index) % cases.size
                val (key, args) = cases[caseIndex]
                val context = if (useExplicitContext) application else null
                assertEquals(expected[caseIndex], DuskErrorText.resolve(context, key, *args))
            }
        }
    }
}
