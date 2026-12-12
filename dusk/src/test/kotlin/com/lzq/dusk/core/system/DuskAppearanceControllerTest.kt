/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:45
 * @version 2.2.0
 * @description: 逐应用语言持久化与多语言测试
 *
 * 在 API 26 与 33 两个基线各跑一遍：低版本只验证进程默认语言，33 及以上额外核对 LocaleManager。
 */
package com.lzq.dusk.core.system

import android.app.Application
import android.app.LocaleManager
import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 33])
class DuskAppearanceControllerTest {
    private lateinit var application: Application
    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        originalLocale = Locale.getDefault()
        application = ApplicationProvider.getApplicationContext()
        preferences().edit().clear().commit()
    }

    @After
    fun tearDown() {
        preferences().edit().clear().commit()
        Locale.setDefault(originalLocale)
    }

    @Test
    fun setAppLocalesKeepsPrimaryLanguageAndWholeList() {
        val controller = DuskAppearanceController()
        controller.attach(application)

        controller.setAppLocales(listOf("zh-CN", "en-US"))

        assertEquals(listOf("zh-CN", "en-US"), controller.appLocales.value)
        assertEquals("zh-CN", controller.localeTag.value)
        assertEquals(Locale.forLanguageTag("zh-CN"), Locale.getDefault())
    }

    @Test
    fun setLocaleStaysCompatibleWithSingleTag() {
        val controller = DuskAppearanceController()
        controller.attach(application)

        controller.setLocale("en")
        assertEquals(listOf("en"), controller.appLocales.value)
        assertEquals("en", controller.localeTag.value)

        controller.setLocale(null)
        assertTrue(controller.appLocales.value.isEmpty())
        assertNull(controller.localeTag.value)
    }

    @Test
    fun tagsAreNormalizedAndDeduplicated() {
        val controller = DuskAppearanceController()
        controller.attach(application)

        controller.setAppLocales(listOf(" zh_cn ", "zh-CN", "", "en"))

        assertEquals(listOf("zh-CN", "en"), controller.appLocales.value)
    }

    @Test
    fun localesArePersistedAndRestoredOnNextAttach() {
        val first = DuskAppearanceController()
        first.attach(application)
        first.setAppLocales(listOf("zh-CN", "en-US"))
        first.detach()

        val restored = DuskAppearanceController()
        restored.attach(application)

        assertEquals(listOf("zh-CN", "en-US"), restored.appLocales.value)
        assertEquals("zh-CN", restored.localeTag.value)
    }

    @Test
    fun clearingPreferenceRemovesPersistenceAndRestoresSystemLanguage() {
        val first = DuskAppearanceController()
        first.attach(application)
        val systemTag = first.systemLocaleTag.value
        first.setAppLocales(listOf("en"))
        first.setAppLocales(emptyList())
        first.detach()

        assertTrue(first.appLocales.value.isEmpty())
        assertNull(first.localeTag.value)
        assertEquals(Locale.forLanguageTag(systemTag), Locale.getDefault())
        assertEquals("", preferences().getString("app_locales", "").orEmpty())

        val restored = DuskAppearanceController()
        restored.attach(application)
        assertTrue(restored.appLocales.value.isEmpty())
        assertNull(restored.localeTag.value)
    }

    @Test
    fun localeManagerFollowsPreferenceOnApi33AndAbove() {
        val controller = DuskAppearanceController()
        controller.attach(application)

        controller.setAppLocales(listOf("zh-CN", "en-US"))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val manager = application.getSystemService(LocaleManager::class.java)
            requireNotNull(manager) { "API 33 及以上必须有 LocaleManager" }
            assertEquals(listOf("zh-CN", "en-US"), manager.applicationLocales.toLanguageTags().split(","))
        }
    }

    @Test
    fun clearingPreferenceEmptiesLocaleManagerOnApi33AndAbove() {
        val controller = DuskAppearanceController()
        controller.attach(application)
        controller.setAppLocales(listOf("zh-CN"))
        controller.setAppLocales(emptyList())

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val manager = application.getSystemService(LocaleManager::class.java)
            requireNotNull(manager) { "API 33 及以上必须有 LocaleManager" }
            assertTrue(manager.applicationLocales.isEmpty)
        }
    }

    @Test
    fun configurationChangeUpdatesSystemLanguageOnly() {
        val controller = DuskAppearanceController()
        controller.attach(application)
        controller.setAppLocales(listOf("zh-CN"))
        val configuration = android.content.res.Configuration().apply {
            setLocale(Locale.forLanguageTag("fr-FR"))
        }

        controller.onConfigurationChanged(configuration)

        assertEquals("fr-FR", controller.systemLocaleTag.value)
        assertEquals(listOf("zh-CN"), controller.appLocales.value)
    }

    @Test
    fun clearingCustomLocaleAfterSystemChangeRestoresLatestSystemLanguage() {
        val controller = DuskAppearanceController()
        controller.attach(application)
        controller.setAppLocales(listOf("zh-CN"))
        val configuration = android.content.res.Configuration().apply {
            setLocale(Locale.forLanguageTag("fr-FR"))
        }

        // 自定义语言期间系统语言发生变化：清除偏好时必须回到最新的系统语言。
        controller.onConfigurationChanged(configuration)
        controller.setAppLocales(emptyList())

        assertEquals("fr-FR", controller.systemLocaleTag.value)
        assertEquals(Locale.forLanguageTag("fr-FR"), Locale.getDefault())
    }

    private fun preferences() = application.getSharedPreferences("dusk.appearance", Context.MODE_PRIVATE)
}
