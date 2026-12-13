/**
 * @projectName com.lzq.dusk.push
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 推送插件阶段、内置登记与延迟语义测试
 *
 * 验证 DEFERRED 声明、默认插件清单、安装前后客户端可用性以及回滚。
 */
package com.lzq.dusk.push

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.DuskBuiltInPlugins
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskDefaultPlugins
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage
import com.lzq.dusk.core.plugin.PluginSource
import com.lzq.dusk.push.plugin.PushPlugin
import com.lzq.dusk.push.plugin.PushRuntime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PushPluginTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        DuskContainer.reset()
        DuskDefaultPlugins.reset()
        PushRuntime.reset()
    }

    @After
    fun tearDown() {
        PushRuntime.reset()
        DuskDefaultPlugins.reset()
        DuskContainer.reset()
    }

    @Test
    fun pluginIsDeferredAndDependsOnCore() {
        assertEquals(BuiltInPluginIds.PUSH, PushPlugin.id)
        assertEquals(InitStage.DEFERRED, PushPlugin.stage)
        assertEquals(setOf(BuiltInPluginIds.CORE), PushPlugin.dependencies)
        assertTrue("默认插件标识必须包含推送", BuiltInPluginIds.PUSH in DuskDefaultPlugins.ids)
        assertEquals(Manifest.permission.POST_NOTIFICATIONS, DuskPush.notificationPermission())
    }

    @Test
    fun builtInRegistrationIncludesPush() {
        DuskBuiltInPlugins.ensureRegistered()

        assertNotNull("推送插件必须进入默认内置注册表", DuskDefaultPlugins.find(BuiltInPluginIds.PUSH))
    }

    @Test
    fun clientThrowsBeforeInstallAndAfterRollback() {
        assertThrows(IllegalStateException::class.java) { DuskPush.client() }

        var rollback: (() -> Unit)? = null
        PushPlugin.install(context { rollback = it }, PushPlugin.createConfig())

        val client = DuskPush.client()
        assertSame("门面必须返回同一客户端实例", client, DuskPush.client())

        rollback!!.invoke()

        assertThrows(IllegalStateException::class.java) { DuskPush.client() }
    }

    @Test
    fun disabledConfigKeepsClientUnavailable() {
        var rollback: (() -> Unit)? = null
        PushPlugin.install(
            context { rollback = it },
            PushPlugin.createConfig().apply { enabled = false },
        )

        assertThrows(IllegalStateException::class.java) { DuskPush.client() }
        assertFalse("显式关闭不得登记回滚动作", rollback != null)
    }

    private fun context(onRollback: (() -> Unit) -> Unit): DuskPluginContext = object : DuskPluginContext {
        override val application: Application = this@PushPluginTest.application
        override val container: DuskContainer = DuskContainer.current()
        override val source: PluginSource = PluginSource.DEFAULT
        override val isMainProcess: Boolean = true
        override fun onRollback(action: () -> Unit) = onRollback(action)
    }
}
