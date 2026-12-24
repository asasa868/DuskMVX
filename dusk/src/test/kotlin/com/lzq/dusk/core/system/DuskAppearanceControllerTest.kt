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
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
        clearApplicationLocales()
    }

    @After
    fun tearDown() {
        preferences().edit().clear().commit()
        clearApplicationLocales()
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

    @Test
    fun systemConfigurationChangeUpdatesDefaultLocaleWhenFollowingSystem() {
        val controller = DuskAppearanceController()
        controller.attach(application)
        val configuration = Configuration().apply {
            setLocale(Locale.forLanguageTag("de-DE"))
        }

        controller.onConfigurationChanged(configuration)

        assertEquals("de-DE", controller.systemLocaleTag.value)
        assertEquals(Locale.forLanguageTag("de-DE"), Locale.getDefault())
    }

    @Test
    fun preSetLocaleManagerWinsOverStalePreferenceOnApi33AndAbove() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val manager = requireNotNull(application.getSystemService(LocaleManager::class.java))
        manager.applicationLocales = LocaleList.forLanguageTags("fr-FR")
        preferences().edit().putString("app_locales", "zh-CN").commit()

        // 真机上应用资源配置会体现逐应用语言，用它模拟覆盖已生效的冷启动。
        withAppResourceLocale("fr-FR") {
            val controller = DuskAppearanceController()
            controller.attach(application)

            assertEquals("系统逐应用语言应优先于过期本地偏好", listOf("fr-FR"), controller.appLocales.value)
            assertEquals("fr-FR", controller.localeTag.value)
            assertEquals(Locale.forLanguageTag("fr-FR"), Locale.getDefault())
            assertNotEquals("应用覆盖语言不得被当成设备系统语言", "fr-FR", controller.systemLocaleTag.value)
        }
    }

    @Test
    fun clearingPreferenceRestoresDeviceLanguageWhenSystemOverrideWasPreSet() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val manager = requireNotNull(application.getSystemService(LocaleManager::class.java))
        manager.applicationLocales = LocaleList.forLanguageTags("fr-FR")
        // 真机上应用资源配置会体现逐应用语言，用它模拟覆盖已生效的冷启动。
        withAppResourceLocale("fr-FR") {
            val controller = DuskAppearanceController()
            controller.attach(application)

            controller.setAppLocales(emptyList())

            assertTrue(manager.applicationLocales.isEmpty)
            assertEquals(Locale.forLanguageTag(controller.systemLocaleTag.value), Locale.getDefault())
            assertNotEquals("清空后不得停留在被误当成系统默认的应用覆盖语言", Locale.forLanguageTag("fr-FR"), Locale.getDefault())
        }
    }

    @Test
    fun clearedSystemLocaleWinsOverStalePreferenceOnApi33AndAbove() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val first = DuskAppearanceController()
        first.attach(application)
        first.setAppLocales(listOf("zh-CN"))
        val manager = requireNotNull(application.getSystemService(LocaleManager::class.java))
        manager.applicationLocales = LocaleList.getEmptyLocaleList()

        val restored = DuskAppearanceController()
        restored.attach(application)

        assertTrue("系统侧清空覆盖后应以跟随系统为准", restored.appLocales.value.isEmpty())
        assertNull(restored.localeTag.value)
        assertEquals("过期本地偏好应同步清理", "", preferences().getString("app_locales", "").orEmpty())
        assertNotEquals(Locale.forLanguageTag("zh-CN"), Locale.getDefault())
    }

    @Test
    fun configurationMatchingOverrideDoesNotClobberSystemDefault() {
        val controller = DuskAppearanceController()
        controller.attach(application)
        val deviceTag = controller.systemLocaleTag.value
        controller.setAppLocales(listOf("zh-CN"))
        val configuration = Configuration().apply {
            setLocale(Locale.forLanguageTag("zh-CN"))
        }

        controller.onConfigurationChanged(configuration)

        assertEquals(deviceTag, controller.systemLocaleTag.value)
        assertEquals(Locale.forLanguageTag("zh-CN"), Locale.getDefault())
    }

    /** 临时把应用资源配置切到指定语言，模拟 API 33+ 逐应用语言覆盖在应用资源上的表现。 */
    private inline fun withAppResourceLocale(tag: String, block: () -> Unit) {
        val original = Configuration(application.resources.configuration)
        val overridden = Configuration(original).apply { setLocale(Locale.forLanguageTag(tag)) }
        @Suppress("DEPRECATION")
        application.resources.updateConfiguration(overridden, application.resources.displayMetrics)
        try {
            block()
        } finally {
            @Suppress("DEPRECATION")
            application.resources.updateConfiguration(original, application.resources.displayMetrics)
        }
    }

    private fun clearApplicationLocales() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            application.getSystemService(LocaleManager::class.java)?.applicationLocales =
                LocaleList.getEmptyLocaleList()
        }
    }

    private fun preferences() = application.getSharedPreferences("dusk.appearance", Context.MODE_PRIVATE)
}
