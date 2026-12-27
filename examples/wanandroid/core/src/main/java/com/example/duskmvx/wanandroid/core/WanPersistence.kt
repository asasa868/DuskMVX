/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/26 19:22
 * @version 2.11.3
 * @description: 类型化存储与串行写入确认
 *
 * 各业务独立排序，单次回执与批量等待都保留实际失败。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.storage.keyvalue.KeyValueCodec
import com.lzq.dusk.storage.keyvalue.KeyValueDecodeException
import com.lzq.dusk.storage.keyvalue.KeyValueKey
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.keyvalue.read
import com.lzq.dusk.storage.keyvalue.write
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer

/** 沿用原键名、序列化器与默认值策略，不在磁盘上添加版本包裹。 */
internal fun <T> wanKey(name: String, serializer: KSerializer<T>) = KeyValueKey(
    name,
    object : KeyValueCodec<T> {
        override fun encode(value: T): String = WanJson.encodeToString(serializer, value)
        override fun decode(raw: String): T = WanJson.decodeFromString(serializer, raw)
    },
)

/** 缺失返回空，损坏与存储故障保留异常类型，取消不参与恢复降级。 */
internal suspend fun <T> KeyValueStore.restore(key: KeyValueKey<T>): T? {
    val context = currentCoroutineContext()
    context.ensureActive()
    return try {
        read(key).also { context.ensureActive() }
    } catch (error: KeyValueDecodeException) {
        if (error.cause is CancellationException) throw error.cause as CancellationException
        reportStorageFailure(error)
        null
    } catch (error: Exception) {
        reportStorageFailure(error)
        null
    }
}

/** 兼容原有容错入口；启动阶段可在调用协程内收集失败，日志不包含原始数据。 */
internal suspend fun reportStorageFailure(error: Throwable) {
    if (error is CancellationException) throw error
    val context = currentCoroutineContext()
    context.ensureActive()
    context[CoroutineExceptionHandler]?.handleException(context, error)
        ?: DuskLog.w("本地存储操作失败：${error.javaClass.simpleName}")
}

/** 只允许等待，不向调用方暴露取消共享写入的能力。 */
internal class WanWrite(val version: Long, private val completion: Deferred<Result<Unit>>) {
    suspend fun await(): Result<Unit> = completion.await().also {
        val error = it.exceptionOrNull()
        if (error is CancellationException) throw error
    }
}

/** 每个实例只管理一个原有写入范围。 */
internal class WanSerialWriter(private val scope: CoroutineScope) {
    private val lock = Any()
    private var version = 0L
    private var tail: CompletableDeferred<Result<Unit>>? = null
    private var firstFailure: Throwable? = null

    fun <T> submit(store: KeyValueStore, key: KeyValueKey<T>, value: T): WanWrite =
        submit { store.write(key, value) }

    fun submit(write: suspend () -> Unit): WanWrite {
        val done = CompletableDeferred<Result<Unit>>()
        val previous: Deferred<Result<Unit>>?
        val target: Long
        synchronized(lock) {
            previous = tail
            tail = done
            target = ++version
        }
        // 先发布回执再启动，立即执行的调度器和已取消的作用域都不会留下悬空等待。
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val result = try {
                previous?.await()
                write()
                Result.success(Unit)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Result.failure(error)
            }
            finish(done, result)
        }.invokeOnCompletion { cause ->
            if (cause != null && !done.isCompleted) {
                finish(done, Result.failure(cause))
            }
        }
        return WanWrite(target, done)
    }

    private fun finish(done: CompletableDeferred<Result<Unit>>, result: Result<Unit>) {
        synchronized(lock) {
            if (firstFailure == null) firstFailure = result.exceptionOrNull()
        }
        done.complete(result)
    }

    /** 插入有序屏障，只消费该屏障之前的首个失败，不受后续写成功影响。 */
    suspend fun flush() {
        if (synchronized(lock) { tail == null }) return
        var failure: Throwable? = null
        submit {
            synchronized(lock) {
                failure = firstFailure
                firstFailure = null
            }
        }.await().getOrThrow()
        failure?.let { reportStorageFailure(it) }
    }
}
