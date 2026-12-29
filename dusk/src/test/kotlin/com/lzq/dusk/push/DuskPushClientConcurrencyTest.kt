/**
 * @projectName com.lzq.dusk.push
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 18:20
 * @version 2.11.5
 * @description: 推送客户端并发注册、注销、重绑与回调汇聚测试
 */
package com.lzq.dusk.push

import com.lzq.dusk.push.adapter.DuskPushChannelAdapter
import com.lzq.dusk.push.client.DuskPushClient
import com.lzq.dusk.push.event.DuskPushMessage
import com.lzq.dusk.support.awaitUntil
import com.lzq.dusk.support.runConcurrently
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskPushClientConcurrencyTest {
    private lateinit var scope: CoroutineScope

    @Before
    fun setUp() {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun concurrentRegisterUnregisterAndCallbacksKeepExactFinalState() {
        val routed = CopyOnWriteArrayList<String>()
        val client = DuskPushClient(
            scope = scope,
            router = { uri ->
                routed += uri
                true
            },
            sdkInt = 34,
            autoRouteClicks = true,
        )
        try {
            client.install()
            val messages = CopyOnWriteArrayList<DuskPushMessage>()
            val clicks = CopyOnWriteArrayList<DuskPushMessage>()
            val messageJob = scope.launch { client.messages.collect { messages += it } }
            val clickJob = scope.launch { client.clicks.collect { clicks += it } }

            val adapters = (0 until 8).map { index ->
                ConcurrentFakeAdapter("channel-$index").apply {
                    onRegister = { emitToken("token-$index") }
                }
            }

            runConcurrently(adapters.size) { index -> client.register(adapters[index]) }
            awaitUntil("所有推送通道都应完成注册") { adapters.all { it.registerCalls.get() == 1 } }
            awaitUntil("所有通道 Token 都应汇聚") { client.tokens.value.size == adapters.size }
            assertEquals(
                adapters.mapIndexed { index, adapter -> adapter.id to "token-$index" }.toMap(),
                client.tokens.value,
            )

            runConcurrently(adapters.size) { index ->
                val adapter = adapters[index]
                repeat(10) { item ->
                    adapter.emitMessage(DuskPushMessage(adapter.id, body = "${adapter.id}-m$item"))
                }
                repeat(5) { item ->
                    adapter.emitClick(
                        DuskPushMessage(adapter.id, clickUri = "dusk://concurrency/${adapter.id}/$item"),
                    )
                }
            }
            awaitUntil("所有消息回调都应送达") { messages.size == adapters.size * 10 }
            awaitUntil("所有点击回调都应送达") { clicks.size == adapters.size * 5 }
            awaitUntil("所有点击都应尝试路由") { routed.size == adapters.size * 5 }
            assertEquals(adapters.size * 10, messages.map { it.body }.toSet().size)
            assertEquals(adapters.size * 5, clicks.map { it.clickUri }.toSet().size)

            val evenAdapters = adapters.filterIndexed { index, _ -> index % 2 == 0 }
            runConcurrently(adapters.size) { index ->
                if (index % 2 == 0) {
                    client.unregister(evenAdapters[index / 2].id)
                } else {
                    adapters[index].emitToken("token-odd-$index")
                }
            }
            waitForUnregister(client, evenAdapters)

            val expectedTokens = adapters.filterIndexed { index, _ -> index % 2 == 1 }
                .associate { adapter ->
                    val index = adapters.indexOf(adapter)
                    adapter.id to "token-odd-$index"
                }
            awaitUntil("剩余通道的 Token 应更新") { expectedTokens.all { (id, token) -> client.tokens.value[id] == token } }
            assertEquals(expectedTokens, client.tokens.value)

            messageJob.cancel()
            clickJob.cancel()
        } finally {
            client.close()
        }
    }

    @Test
    fun concurrentRebindWaitsForPreviousUnregisterAndUnregisterIsIdempotent() {
        val client = DuskPushClient(scope = scope, router = { true }, sdkInt = 34)
        try {
            client.install()
            val unregisterStarted = CompletableDeferred<Unit>()
            val releaseUnregister = CompletableDeferred<Unit>()
            val adapter = ConcurrentFakeAdapter("rebind").apply {
                onRegister = { emitToken("token-${registerCalls.get()}") }
                onUnregister = {
                    unregisterStarted.complete(Unit)
                    releaseUnregister.await()
                }
            }

            client.register(adapter)
            awaitUntil("首次注册应完成") {
                adapter.registerCalls.get() == 1 && client.tokens.value[adapter.id] == "token-1"
            }

            runConcurrently(2) { thread ->
                if (thread == 0) {
                    client.unregister(adapter.id)
                } else {
                    runBlocking { withTimeout(5_000) { unregisterStarted.await() } }
                }
            }
            assertNull("旧绑定注销开始后 Token 应清理", client.tokens.value[adapter.id])

            client.register(adapter)
            assertEquals("旧注销未完成前不得再次注册适配器", 1, adapter.registerCalls.get())
            assertNull("重绑未完成前不得发布新 Token", client.tokens.value[adapter.id])

            releaseUnregister.complete(Unit)
            awaitUntil("重绑应等待旧注销完成后再次注册") { adapter.registerCalls.get() == 2 }
            awaitUntil("重绑完成后 Token 应更新") { client.tokens.value[adapter.id] == "token-2" }
            assertEquals(1, adapter.unregisterCalls.get())

            runConcurrently(8) { client.unregister(adapter.id) }
            awaitUntil("并发注销只应额外触发一次适配器注销") { adapter.unregisterCalls.get() == 2 }
            awaitUntil("注销后 Token 应清空") { client.tokens.value[adapter.id] == null }
            assertTrue("注销后适配器订阅必须全部释放", adapter.messageSubscribers == 0)
        } finally {
            client.close()
        }
    }

    private fun waitForUnregister(client: DuskPushClient, adapters: List<ConcurrentFakeAdapter>) {
        awaitUntil("注销后通道绑定应清理") { adapters.all { client.tokens.value[it.id] == null } }
        awaitUntil("注销应在适配器退出后调用 unregister") {
            adapters.all { it.unregisterCalls.get() == 1 && it.messageSubscribers == 0 }
        }
    }

    private class ConcurrentFakeAdapter(override val id: String) : DuskPushChannelAdapter {
        private val mutableToken = MutableStateFlow<String?>(null)
        override val token: StateFlow<String?> = mutableToken
        private val mutableMessages = MutableSharedFlow<DuskPushMessage>(extraBufferCapacity = 512)
        override val messages: SharedFlow<DuskPushMessage> = mutableMessages
        private val mutableClicks = MutableSharedFlow<DuskPushMessage>(extraBufferCapacity = 64)
        override val clicks: SharedFlow<DuskPushMessage> = mutableClicks

        val registerCalls = AtomicInteger()
        val unregisterCalls = AtomicInteger()
        var onRegister: suspend () -> Unit = {}
        var onUnregister: suspend () -> Unit = {}
        val messageSubscribers: Int get() = mutableMessages.subscriptionCount.value

        override suspend fun register() {
            registerCalls.incrementAndGet()
            onRegister()
        }

        override suspend fun unregister() {
            unregisterCalls.incrementAndGet()
            onUnregister()
        }

        fun emitToken(value: String?) {
            mutableToken.value = value
        }

        fun emitMessage(message: DuskPushMessage) {
            check(mutableMessages.tryEmit(message))
        }

        fun emitClick(message: DuskPushMessage) {
            check(mutableClicks.tryEmit(message))
        }
    }
}
