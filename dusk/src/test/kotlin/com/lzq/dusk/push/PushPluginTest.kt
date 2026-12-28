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
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.DuskBuiltInPlugins
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskDefaultPlugins
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage
import com.lzq.dusk.core.plugin.PluginInstallState
import com.lzq.dusk.core.plugin.PluginSource
import com.lzq.dusk.core.plugin.builtin.CorePlugin
import com.lzq.dusk.push.adapter.DuskPushChannelAdapter
import com.lzq.dusk.push.event.DuskPushMessage
import com.lzq.dusk.push.plugin.PushPlugin
import com.lzq.dusk.push.plugin.PushRuntime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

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
    fun deferredFailureUnregistersCompletedAndPartialRegistrationsAndAllowsRetry() {
        val active = RecordingAdapter("active")
        val partial = RecordingAdapter("partial", onRegister = { awaitCancellation() })
        val late = RecordingAdapter("late")
        val failing = object : DuskPlugin<Unit> {
            override val id = "failing"
            override val stage = InitStage.DEFERRED
            override val dependencies = setOf(PushPlugin.id)
            var failure: IllegalStateException? = IllegalStateException("推送之后的插件失败")

            override fun createConfig() = Unit

            override fun install(context: DuskPluginContext, config: Unit) {
                val client = DuskPush.client()
                client.register(active)
                if (failure != null) client.register(partial)
                failure?.let { throw it }
            }
        }
        var oldClient: com.lzq.dusk.push.client.DuskPushClient? = null
        val capture = object : DuskPlugin<Unit> {
            override val id = "capture"
            override val stage = InitStage.DEFERRED
            override val dependencies = setOf(PushPlugin.id)

            override fun createConfig() = Unit

            override fun install(context: DuskPluginContext, config: Unit) {
                oldClient = DuskPush.client()
            }
        }
        DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(CorePlugin)
            install(PushPlugin)
            install(capture)
            install(failing)
        }

        val error = assertThrows(IllegalStateException::class.java) { DuskMVX.activateDeferred() }
        shadowOf(Looper.getMainLooper()).idle()

        assertSame(failing.failure, error)
        assertEquals(PluginInstallState.ROLLED_BACK, DuskMVX.snapshot().plugins.getValue(PushPlugin.id).state)
        assertThrows(IllegalStateException::class.java) { DuskPush.client() }
        listOf(active, partial).forEach { adapter ->
            assertEquals(1, adapter.registerCalls)
            assertEquals(1, adapter.unregisterCalls)
            assertEquals(0, adapter.messages.subscriptionCount.value)
        }
        val rolledBackClient = checkNotNull(oldClient)
        assertTrue(rolledBackClient.tokens.value.isEmpty())
        rolledBackClient.register(late)
        assertEquals(0, late.registerCalls)

        failing.failure = null
        val retried = DuskMVX.activateDeferred()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(retried.isDeferredActivated)
        assertNotSame(rolledBackClient, DuskPush.client())
        assertEquals(mapOf(active.id to "token-2"), DuskPush.client().tokens.value)
        assertEquals(2, active.registerCalls)
        assertEquals(1, active.unregisterCalls)
    }

    @Test
    fun staleRollbackDoesNotCloseNewClientAndRetryWaitsForSameAdapterCleanup() {
        val release = CompletableDeferred<Unit>()
        val adapter = RecordingAdapter("same", onUnregister = { release.await() })
        val callbacks = mutableListOf<() -> Unit>()
        val context = context { callbacks += it }
        PushPlugin.install(context, PushPlugin.createConfig())
        val original = DuskPush.client()
        original.register(adapter)
        shadowOf(Looper.getMainLooper()).idle()

        val oldRollback = callbacks.single()
        oldRollback()
        PushPlugin.install(context, PushPlugin.createConfig())
        val replacement = DuskPush.client()
        replacement.register(adapter)
        oldRollback()
        shadowOf(Looper.getMainLooper()).idle()

        assertSame(replacement, DuskPush.client())
        assertEquals(1, adapter.registerCalls)
        assertEquals(1, adapter.unregisterCalls)
        assertTrue(original.tokens.value.isEmpty())
        assertTrue(replacement.tokens.value.isEmpty())
        release.complete(Unit)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(2, adapter.registerCalls)
        assertEquals("token-2", replacement.tokens.value[adapter.id])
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

    private class RecordingAdapter(
        override val id: String,
        private val onRegister: suspend () -> Unit = {},
        private val onUnregister: suspend () -> Unit = {},
    ) : DuskPushChannelAdapter {
        override val token = MutableStateFlow<String?>(null)
        override val messages = MutableSharedFlow<DuskPushMessage>()
        override val clicks = MutableSharedFlow<DuskPushMessage>()
        var registerCalls = 0
        var unregisterCalls = 0

        override suspend fun register() {
            registerCalls++
            token.value = "token-$registerCalls"
            onRegister()
        }

        override suspend fun unregister() {
            unregisterCalls++
            onUnregister()
            token.value = null
        }
    }
}
