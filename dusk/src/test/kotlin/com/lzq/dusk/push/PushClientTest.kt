/**
 * @projectName com.lzq.dusk.push
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 推送客户端行为测试
 *
 * 覆盖注册队列、安装容错、Token/消息/点击汇聚、注销、点击路由开关与权限协同。
 */
package com.lzq.dusk.push

import android.Manifest
import com.lzq.dusk.core.system.PermissionRequester
import com.lzq.dusk.core.system.PermissionStatus
import com.lzq.dusk.push.adapter.DuskPushChannelAdapter
import com.lzq.dusk.push.client.DuskPushClient
import com.lzq.dusk.push.event.DuskPushMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PushClientTest {
    private lateinit var scope: CoroutineScope
    private val routed = mutableListOf<String>()
    private var routeResult = true

    @Before
    fun setUp() {
        scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher())
        routed.clear()
        routeResult = true
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun client(autoRouteClicks: Boolean = true, sdkInt: Int = 26): DuskPushClient =
        DuskPushClient(
            scope = scope,
            router = { uri -> routed += uri; routeResult },
            sdkInt = sdkInt,
            autoRouteClicks = autoRouteClicks,
        )

    @Test
    fun registerBeforeInstallQueuesUntilInstall() {
        val client = client()
        val adapter = FakeAdapter("a")

        client.register(adapter)

        assertEquals("安装前不得调用 adapter.register()", 0, adapter.registerCalls)
        assertTrue(client.tokens.value.isEmpty())

        client.install()

        assertEquals(1, adapter.registerCalls)
    }

    @Test
    fun registerAfterInstallRunsImmediately() {
        val client = client()
        client.install()
        val adapter = FakeAdapter("a")

        client.register(adapter)

        assertEquals(1, adapter.registerCalls)
    }

    @Test
    fun installFailureDoesNotBlockOtherAdapters() {
        val client = client()
        val broken = FakeAdapter("broken", failRegister = true)
        val healthy = FakeAdapter("healthy")
        client.register(broken)
        client.register(healthy)

        client.install()

        assertEquals(1, healthy.registerCalls)
        broken.emitToken("broken-token")
        healthy.emitToken("healthy-token")
        assertNull("注册失败的通道不得进入 Token 汇聚", client.tokens.value["broken"])
        assertEquals("healthy-token", client.tokens.value["healthy"])
    }

    @Test
    fun tokensAggregateAndUnregisterRemovesAdapter() {
        val client = client()
        client.install()
        val first = FakeAdapter("a")
        val second = FakeAdapter("b")
        client.register(first)
        client.register(second)

        first.emitToken("ta")
        second.emitToken("tb")
        assertEquals(mapOf("a" to "ta", "b" to "tb"), client.tokens.value)

        client.unregister("a")

        assertFalse(client.tokens.value.containsKey("a"))
        assertEquals(1, first.unregisterCalls)
        first.emitToken("ta2")
        assertFalse("注销后不得再汇聚 Token", client.tokens.value.containsKey("a"))
    }

    @Test
    fun unregisterBeforeInstallRemovesFromQueue() {
        val client = client()
        val adapter = FakeAdapter("a")
        client.register(adapter)
        client.unregister("a")

        client.install()

        assertEquals(0, adapter.registerCalls)
        assertEquals(0, adapter.unregisterCalls)
    }

    @Test
    fun messagesAndClicksMergeAcrossAdapters() {
        val client = client()
        val messages = mutableListOf<DuskPushMessage>()
        val clicks = mutableListOf<DuskPushMessage>()
        client.messages.collectInto(messages)
        client.clicks.collectInto(clicks)
        client.install()
        val first = FakeAdapter("a")
        val second = FakeAdapter("b")
        client.register(first)
        client.register(second)

        first.emitMessage(DuskPushMessage("a", body = "one"))
        second.emitMessage(DuskPushMessage("b", body = "two"))
        first.emitClick(DuskPushMessage("a", clickUri = "dusk://article/1"))
        second.emitClick(DuskPushMessage("b"))

        assertEquals(listOf("one", "two"), messages.map { it.body })
        assertEquals(2, clicks.size)
    }

    @Test
    fun clickEmitsBeforeRoutingAndSkipsNullUri() {
        val client = client()
        val clicks = mutableListOf<DuskPushMessage>()
        client.clicks.collectInto(clicks)
        client.install()
        val adapter = FakeAdapter("a")
        client.register(adapter)

        adapter.emitClick(DuskPushMessage("a", clickUri = "dusk://article/7"))
        adapter.emitClick(DuskPushMessage("a"))

        assertEquals(2, clicks.size)
        assertEquals(listOf("dusk://article/7"), routed)
    }

    @Test
    fun autoRouteDisabledStillEmitsClicks() {
        val client = client(autoRouteClicks = false)
        val clicks = mutableListOf<DuskPushMessage>()
        client.clicks.collectInto(clicks)
        client.install()
        val adapter = FakeAdapter("a")
        client.register(adapter)

        adapter.emitClick(DuskPushMessage("a", clickUri = "dusk://article/7"))

        assertEquals(1, clicks.size)
        assertTrue("关闭自动路由后不得触碰路由表", routed.isEmpty())
    }

    @Test
    fun handleClickUriReturnsRouterResult() {
        val client = client()
        routeResult = true
        assertTrue(client.handleClickUri("dusk://article/1"))

        routeResult = false
        assertFalse(client.handleClickUri("dusk://article/2"))
        assertEquals(listOf("dusk://article/1", "dusk://article/2"), routed)
    }

    @Test
    fun notificationPermissionBelow33IsGrantedImmediately() {
        val client = client(sdkInt = 26)
        val requester = RecordingRequester()
        var result: PermissionStatus? = null

        client.requestNotificationPermission(requester) { result = it }

        assertEquals(PermissionStatus.GRANTED, result)
        assertTrue("API 33 以下不得发起运行时请求", requester.requests.isEmpty())
    }

    @Test
    fun notificationPermissionAt33DelegatesToRequester() {
        val client = client(sdkInt = 33)
        val requester = RecordingRequester(
            result = mapOf(Manifest.permission.POST_NOTIFICATIONS to PermissionStatus.DENIED),
        )
        var result: PermissionStatus? = null

        client.requestNotificationPermission(requester) { result = it }

        assertEquals(listOf(listOf(Manifest.permission.POST_NOTIFICATIONS)), requester.requests)
        assertEquals(PermissionStatus.DENIED, result)
    }

    private fun <T> SharedFlow<T>.collectInto(target: MutableList<T>) {
        scope.launch { collect { target += it } }
    }

    private class RecordingRequester(
        private val result: Map<String, PermissionStatus> = emptyMap(),
    ) : PermissionRequester {
        val requests = mutableListOf<List<String>>()

        override fun request(permissions: List<String>, onResult: (Map<String, PermissionStatus>) -> Unit) {
            requests += permissions
            onResult(result)
        }
    }

    private class FakeAdapter(
        override val id: String,
        private val failRegister: Boolean = false,
    ) : DuskPushChannelAdapter {
        private val mutableToken = MutableStateFlow<String?>(null)
        override val token: StateFlow<String?> = mutableToken
        private val mutableMessages = MutableSharedFlow<DuskPushMessage>(extraBufferCapacity = 8)
        override val messages: SharedFlow<DuskPushMessage> = mutableMessages
        private val mutableClicks = MutableSharedFlow<DuskPushMessage>(extraBufferCapacity = 8)
        override val clicks: SharedFlow<DuskPushMessage> = mutableClicks

        var registerCalls = 0
        var unregisterCalls = 0

        override suspend fun register() {
            registerCalls += 1
            if (failRegister) throw IllegalStateException("通道不可用")
        }

        override suspend fun unregister() {
            unregisterCalls += 1
        }

        fun emitToken(value: String?) {
            mutableToken.value = value
        }

        fun emitMessage(message: DuskPushMessage) {
            mutableMessages.tryEmit(message)
        }

        fun emitClick(message: DuskPushMessage) {
            mutableClicks.tryEmit(message)
        }
    }
}
