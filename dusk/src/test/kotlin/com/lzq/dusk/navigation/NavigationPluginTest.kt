/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.2.0
 * @description: 导航插件安装测试
 *
 * 验证插件随默认全装登记、安装只冻结配置且不创建返回栈或控制器，宿主可显式禁用。
 */
package com.lzq.dusk.navigation

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.Dusk
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.PluginInstallState
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.navigation.deeplink.DuskDeepLink
import com.lzq.dusk.navigation.guard.DuskNavGuard
import com.lzq.dusk.navigation.guard.DuskNavGuardResult
import com.lzq.dusk.navigation.plugin.NavigationPlugin
import com.lzq.dusk.navigation.route.DuskRoute
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NavigationPluginTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskNavigationRuntime.reset()
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
        DuskNavigationRuntime.reset()
    }

    @Test
    fun installsWithDefaultsWithoutCreatingBackStackOrController() {
        val guard = object : DuskNavGuard {
            override suspend fun intercept(target: DuskRoute, from: DuskRoute?): DuskNavGuardResult =
                DuskNavGuardResult.Proceed
        }

        val snapshot = DuskMVX.initialize(application) {
            install(NavigationPlugin) {
                guards = listOf(guard)
                deepLinks = listOf(DuskDeepLink("dusk", "app", "/article/{id}") { DeepLinkDetail(it.getValue("id")) })
            }
        }

        assertEquals(PluginInstallState.INSTALLED, snapshot.plugins.getValue(BuiltInPluginIds.NAVIGATION).state)
        assertTrue(DuskNavigationRuntime.isInstalled)
        assertEquals(1, DuskNavigationRuntime.options().guards.size)
        assertEquals(1, DuskNavigationRuntime.options().deepLinks.size)
        assertNull("安装阶段不得创建或挂载控制器", DuskNavigationRuntime.activeController)
        assertSame(DuskNavigation, Dusk.navigation())
    }

    @Test
    fun hostCanDisableNavigationPlugin() {
        val snapshot = DuskMVX.initialize(application) { disable(NavigationPlugin) }

        assertEquals(PluginInstallState.DISABLED, snapshot.plugins.getValue(BuiltInPluginIds.NAVIGATION).state)
        assertFalse(DuskNavigationRuntime.isInstalled)
    }
}
