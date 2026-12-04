package com.lzq.dawn.page

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedSendChannelException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

/**
 * 零容量广播向本次订阅快照并发交接，不受订阅顺序影响，不保留订阅前事件。
 * 发送等待全部仍活跃订阅者接收，不等待业务处理确认；慢订阅者仍对发送方形成背压。
 */
@OptIn(ExperimentalForInheritanceCoroutinesApi::class)
internal class TransientEffectFlow<T> {
    private class Subscription<T> {
        val channel = Channel<T>(Channel.RENDEZVOUS)
    }

    private val subscriptions = CopyOnWriteArrayList<Subscription<T>>()

    val flow: SharedFlow<T> = object : SharedFlow<T> {
        override val replayCache: List<T> get() = emptyList()

        @OptIn(InternalCoroutinesApi::class)
        override suspend fun collect(collector: FlowCollector<T>): Nothing {
            val subscription = Subscription<T>()
            subscriptions.add(subscription)
            try {
                for (value in subscription.channel) collector.emit(value)
            } finally {
                subscriptions.remove(subscription)
                subscription.channel.cancel()
            }
            awaitCancellation()
        }
    }

    suspend fun emit(value: T) {
        currentCoroutineContext().ensureActive()
        // 固定本次投递的订阅集合，新订阅者不接收已经开始投递的旧事件。
        val pending = subscriptions.toList()
        coroutineScope {
            for (subscription in pending) {
                launch {
                    try {
                        subscription.channel.send(value)
                    } catch (_: ClosedSendChannelException) {
                        currentCoroutineContext().ensureActive()
                    } catch (_: CancellationException) {
                        // 订阅者离开只释放自己的交接，发送者取消则必须继续传播。
                        currentCoroutineContext().ensureActive()
                    }
                }
            }
        }
        currentCoroutineContext().ensureActive()
    }
}
