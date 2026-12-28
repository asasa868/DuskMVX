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
import java.util.Collections
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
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
    fun immediateRegistrationFailureStopsCollectorsAndCleansPartialRegistrationOnce() {
        val client = client()
        val events = mutableListOf<DuskPushMessage>()
        client.messages.collectInto(events)
        client.clicks.collectInto(events)
        client.install()
        val broken = FakeAdapter("a", onRegister = {
            emitToken("partial")
            error("部分注册失败")
        })

        client.register(broken)
        client.unregister(broken.id)
        broken.emitMessage(DuskPushMessage(broken.id, body = "失效消息"))
        broken.emitClick(DuskPushMessage(broken.id, clickUri = "dusk://article/stale"))

        assertEquals(1, broken.registerCalls)
        assertEquals(1, broken.unregisterCalls)
        assertEquals(0, broken.messageSubscribers)
        assertTrue(client.tokens.value.isEmpty())
        assertTrue(events.isEmpty())
        assertTrue(routed.isEmpty())
    }

    @Test
    fun reentrantUnregisterDuringInstallPreventsQueuedRegistration() {
        val client = client()
        val queued = FakeAdapter("queued")
        val first = FakeAdapter("first", onRegister = { client.unregister(queued.id) })
        client.register(first)
        client.register(queued)

        client.install()

        assertEquals(1, first.registerCalls)
        assertEquals(0, queued.registerCalls)
        assertEquals(0, queued.unregisterCalls)
        assertEquals(0, queued.messageSubscribers)
    }

    @Test
    fun lateRegistrationFailureCannotRemoveReplacementWithSameId() {
        val client = client()
        client.install()
        val release = CompletableDeferred<Unit>()
        val old = FakeAdapter("same", onRegister = {
            emitToken("old")
            withContext(NonCancellable) {
                release.await()
                emitToken("stale")
                error("迟到的注册失败")
            }
        })
        val replacement = FakeAdapter(old.id, onRegister = { emitToken("new") })
        client.register(old)
        assertEquals("old", client.tokens.value[old.id])

        client.unregister(old.id)
        client.register(replacement)
        assertEquals("new", client.tokens.value[old.id])
        assertEquals(0, old.unregisterCalls)
        release.complete(Unit)

        assertEquals("new", client.tokens.value[old.id])
        assertEquals(1, old.unregisterCalls)
        assertEquals(0, old.messageSubscribers)
        assertEquals(0, replacement.unregisterCalls)
        assertEquals(1, replacement.messageSubscribers)
        replacement.emitToken("newer")
        assertEquals("newer", client.tokens.value[old.id])
    }

    @Test
    fun rebindingSameAdapterWaitsForPreviousUnregister() {
        val client = client()
        client.install()
        val release = CompletableDeferred<Unit>()
        val adapter = FakeAdapter("same", onRegister = { emitToken("token-$registerCalls") }, onUnregister = {
            release.await()
            emitToken(null)
        })
        client.register(adapter)

        client.unregister(adapter.id)
        client.register(adapter)

        assertEquals(1, adapter.registerCalls)
        assertEquals(1, adapter.unregisterCalls)
        assertTrue(client.tokens.value.isEmpty())
        release.complete(Unit)

        assertEquals(2, adapter.registerCalls)
        assertEquals(1, adapter.unregisterCalls)
        assertEquals("token-2", client.tokens.value[adapter.id])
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
    fun clickAndMessageBeforeSubscriberAreDeliveredExactlyOnce() {
        val client = client(autoRouteClicks = false)
        client.install()
        val adapter = FakeAdapter("a")
        client.register(adapter)

        // 冷启动由通知点击拉起：适配器先发出事件，宿主随后才订阅。
        adapter.emitClick(DuskPushMessage("a", clickUri = "dusk://article/cold"))
        adapter.emitMessage(DuskPushMessage("a", body = "cold-message"))

        val clicks = mutableListOf<DuskPushMessage>()
        val messages = mutableListOf<DuskPushMessage>()
        val firstClick = scope.launch { client.clicks.collect { clicks += it } }
        val firstMessage = scope.launch { client.messages.collect { messages += it } }

        assertEquals("订阅前到达的点击不得丢失", listOf("dusk://article/cold"), clicks.map { it.clickUri })
        assertEquals("订阅前到达的消息不得丢失", listOf("cold-message"), messages.map { it.body })

        // 已消费的事件不得再投递给后续订阅者，避免页面重建后重复导航。
        firstClick.cancel()
        firstMessage.cancel()
        val again = mutableListOf<DuskPushMessage>()
        client.clicks.collectInto(again)
        client.messages.collectInto(again)
        assertTrue("已消费的事件不得重复补发：$again", again.isEmpty())
    }

    @Test
    fun pendingEventsAreDrainedInOrderWhenSubscriberAppears() {
        val client = client(autoRouteClicks = false)
        client.install()
        val adapter = FakeAdapter("a", messageBufferCapacity = 256)
        client.register(adapter)

        repeat(5) { index -> adapter.emitMessage(DuskPushMessage("a", body = "queued-$index")) }
        val received = mutableListOf<DuskPushMessage>()
        client.messages.collectInto(received)

        assertEquals(
            "等待订阅期间积压的事件必须按到达顺序补发",
            (0 until 5).map { "queued-$it" },
            received.map { it.body },
        )
    }

    @Test
    fun messagesAreBackpressuredInsteadOfDroppedForSlowConsumer() = runBlocking {
        val client = client(autoRouteClicks = false)
        val received = Collections.synchronizedList(mutableListOf<String>())
        val gate = CompletableDeferred<Unit>()
        scope.launch {
            client.messages.collect { message ->
                if (message.body == "0") gate.await()
                received += message.body.orEmpty()
            }
        }
        client.install()
        val adapter = FakeAdapter("a", messageBufferCapacity = 256)
        client.register(adapter)

        repeat(100) { index -> adapter.emitMessage(DuskPushMessage("a", body = index.toString())) }
        gate.complete(Unit)
        withTimeout(5_000) {
            while (received.size < 100) delay(10)
        }

        assertEquals("慢消费者下不得丢弃任何消息", 100, received.size)
        assertEquals((0 until 100).map(Int::toString), received.toList())
    }

    @Test
    fun registerCancellationDoesNotDetachBinding() {
        val client = client()
        client.install()
        val adapter = FakeAdapter("a", registerCancellation = true)

        client.register(adapter)
        adapter.emitToken("still-bound")

        assertEquals("取消异常不得被当作注册失败而解绑", "still-bound", client.tokens.value["a"])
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
        private val registerCancellation: Boolean = false,
        private val messageBufferCapacity: Int = 8,
        private val onRegister: suspend FakeAdapter.() -> Unit = {},
        private val onUnregister: suspend FakeAdapter.() -> Unit = {},
    ) : DuskPushChannelAdapter {
        private val mutableToken = MutableStateFlow<String?>(null)
        override val token: StateFlow<String?> = mutableToken
        private val mutableMessages = MutableSharedFlow<DuskPushMessage>(extraBufferCapacity = messageBufferCapacity)
        override val messages: SharedFlow<DuskPushMessage> = mutableMessages
        private val mutableClicks = MutableSharedFlow<DuskPushMessage>(extraBufferCapacity = 8)
        override val clicks: SharedFlow<DuskPushMessage> = mutableClicks

        var registerCalls = 0
        var unregisterCalls = 0
        val messageSubscribers: Int get() = mutableMessages.subscriptionCount.value

        override suspend fun register() {
            registerCalls += 1
            if (registerCancellation) throw CancellationException("协程取消")
            if (failRegister) throw IllegalStateException("通道不可用")
            onRegister()
        }

        override suspend fun unregister() {
            unregisterCalls += 1
            onUnregister()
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
