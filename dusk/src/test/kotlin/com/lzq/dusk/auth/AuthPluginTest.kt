/**
 * @projectName com.lzq.dusk.auth
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:35
 * @version 2.2.0
 * @description: 认证插件安装测试
 *
 * 验证随默认全装懒登记、门面与依赖容器指向同一实例、宿主可禁用，以及安装阶段零系统交互。
 */
package com.lzq.dusk.auth

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.Dusk
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.auth.biometric.DuskBiometric
import com.lzq.dusk.auth.biometric.DuskBiometricPrompt
import com.lzq.dusk.auth.biometric.withDefaults
import com.lzq.dusk.auth.credential.DuskAuthConfig
import com.lzq.dusk.auth.credential.DuskAuthRuntime
import com.lzq.dusk.auth.credential.DuskAuthenticator
import com.lzq.dusk.auth.plugin.AuthPlugin
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.PluginInstallState
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AuthPluginTest {
    private lateinit var application: Application
    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        originalLocale = Locale.getDefault()
        DuskContainer.reset()
        DuskAuthRuntime.reset()
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
        DuskAuthRuntime.reset()
        Locale.setDefault(originalLocale)
    }

    @Test
    fun installsWithDefaultsAndRegistersFacades() {
        val snapshot = DuskMVX.initialize(application)

        assertEquals(PluginInstallState.INSTALLED, snapshot.plugins.getValue(BuiltInPluginIds.AUTH).state)
        assertTrue(DuskAuthRuntime.isInstalled)
        assertSame(DuskAuthRuntime.auth(), Dusk.auth())
        assertSame(DuskAuthRuntime.biometric(), Dusk.biometric())
        assertSame(DuskAuthRuntime.auth(), Dusk.findOrNull(DuskAuth::class))
        assertSame(DuskAuthRuntime.biometric(), Dusk.findOrNull(DuskBiometric::class))
    }

    @Test
    fun hostCanDisableAuthPlugin() {
        val snapshot = DuskMVX.initialize(application) { disable(AuthPlugin) }

        assertEquals(PluginInstallState.DISABLED, snapshot.plugins.getValue(BuiltInPluginIds.AUTH).state)
        assertFalse(DuskAuthRuntime.isInstalled)
        assertSame(DuskAuthRuntime.auth(), Dusk.auth())
    }

    @Test
    fun hostOverrideFreezesCustomConfigWithoutSystemInteraction() {
        val snapshot = DuskMVX.initialize(application) {
            install(AuthPlugin) {
                preferImmediatelyAvailableCredentials = true
                allowedAuthenticators = setOf(DuskAuthenticator.BIOMETRIC_STRONG)
                biometricTitle = "解锁暮光阅读"
                biometricNegativeText = "稍后"
            }
        }

        assertEquals(PluginInstallState.INSTALLED, snapshot.plugins.getValue(BuiltInPluginIds.AUTH).state)
        assertTrue(DuskAuthRuntime.isInstalled)
    }

    @Test
    fun defaultBiometricTextsFollowLocaleAndExplicitValuesWin() {
        DuskMVX.initialize(application)
        DuskContainer.current().appearanceController.setAppLocales(listOf("zh-CN"))
        val config = DuskAuthConfig()
        assertEquals("身份验证", config.biometricTitle)
        assertEquals("取消", config.biometricNegativeText)
        val defaults = config.snapshot()

        DuskContainer.current().appearanceController.setAppLocales(listOf("en"))
        assertEquals("Authentication", config.biometricTitle)
        assertEquals("Cancel", config.biometricNegativeText)
        assertEquals("Authentication", defaults.biometricTitle)
        assertEquals("Cancel", defaults.biometricNegativeText)
        assertEquals("Authentication", DuskBiometricPrompt().withDefaults(defaults).title)
        assertEquals("Cancel", DuskBiometricPrompt().withDefaults(defaults).negativeText)

        val custom = DuskAuthConfig().apply {
            biometricTitle = "解锁暮光阅读"
            biometricNegativeText = "稍后"
        }
        val customSnapshot = custom.snapshot()
        DuskContainer.current().appearanceController.setAppLocales(listOf("zh-CN"))
        assertEquals("解锁暮光阅读", custom.biometricTitle)
        assertEquals("稍后", custom.biometricNegativeText)
        assertEquals("解锁暮光阅读", customSnapshot.biometricTitle)
        assertEquals("稍后", customSnapshot.biometricNegativeText)
        assertEquals("解锁暮光阅读", DuskBiometricPrompt().withDefaults(customSnapshot).title)
        assertEquals("稍后", DuskBiometricPrompt().withDefaults(customSnapshot).negativeText)
    }

    @Test
    fun defaultCopyFallsBackToKeysBeforeInitialization() {
        DuskContainer.reset()

        val config = DuskAuthConfig()

        assertEquals("dusk_text_auth_authentication", config.biometricTitle)
        assertEquals("dusk_text_action_cancel", config.biometricNegativeText)
    }
}
