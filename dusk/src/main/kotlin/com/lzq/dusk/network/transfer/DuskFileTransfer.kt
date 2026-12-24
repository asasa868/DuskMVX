/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 20:30
 * @version 2.0.0
 * @description: 前景流式下载与上传
 *
 * 下载先写同目录临时文件，完成后原子替换目标文件；取消或失败时删除半截文件。
 * 上传通过包装请求体逐块回报进度。两类传输都以 `Flow` 暴露进度并在收集取消时立即取消连接。
 */
package com.lzq.dusk.network.transfer

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.Buffer
import okio.BufferedSink
import okio.ForwardingSink
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.atomic.AtomicLong
import com.lzq.dusk.network.http.DuskHttpStatusException
import com.lzq.dusk.network.http.DuskNetwork
import com.lzq.dusk.network.http.DuskNetworkTimeoutException
import okio.buffer

/** 一次传输进度。 */
data class DuskTransferProgress(
    /** 已传输字节数。 */
    val bytesTransferred: Long,
    /** 总字节数，服务端未提供长度时为空。 */
    val totalBytes: Long? = null,
    /** 是否已经完整结束。 */
    val done: Boolean = false,
)

/**
 * 流式下载与上传。
 *
 * @param client 复用的 OkHttp 客户端。
 * @param ioDispatcher 阻塞读写使用的调度器。
 */
class DuskFileTransfer(
    private val client: OkHttpClient,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /** 实际发起调用的工厂；直接传入客户端时就是客户端本身，从网络派生的实例带容灾与调试覆盖。 */
    private var callFactory: Call.Factory = client

    /** 直接从网络客户端配置派生。 */
    constructor(network: DuskNetwork) : this(network.client, network.configuration.ioDispatcher) {
        callFactory = network.effectiveCallFactory
    }

    /**
     * 下载到本地文件。
     *
     * 目标文件在完整下载前不会被写入，`.part` 临时文件在取消或失败时删除。
     */
    fun download(request: Request, target: File): Flow<DuskTransferProgress> = downloadFlow(request) { call, emit ->
        val part = File(target.absoluteFile.parentFile, target.name + PART_SUFFIX)
        // 同一目标的临时文件必须串行写入：并发下载各写各的偏移会互相截断并把半成品发布为目标。
        val lock = partLocks.computeIfAbsent(part.absolutePath) { Mutex() }
        lock.withLock {
            try {
                target.absoluteFile.parentFile?.mkdirs()
                part.outputStream().use { output ->
                    streamBody(call) { total, transferred, buffer, read ->
                        output.write(buffer, 0, read)
                        output.flush()
                        emit(DuskTransferProgress(transferred, total, false))
                    }
                }
                moveAtomically(part, target)
                val size = target.length()
                emit(DuskTransferProgress(size, size, true))
            } finally {
                if (part.exists()) part.delete()
            }
        }
    }

    /**
     * 下载到内容 `Uri`。
     *
     * Android 内容提供者不支持原子替换，因此先下载到 [tempDir] 下的临时文件，
     * 完整成功后再一次性拷贝到目标流；取消或失败时临时文件一定被删除。
     */
    fun downloadToUri(
        request: Request,
        target: Uri,
        resolver: ContentResolver,
        tempDir: File,
    ): Flow<DuskTransferProgress> = downloadFlow(request) { call, emit ->
        tempDir.mkdirs()
        val temp = File.createTempFile("dusk-download-", ".part", tempDir)
        try {
            temp.outputStream().use { output ->
                streamBody(call) { total, transferred, buffer, read ->
                    output.write(buffer, 0, read)
                    output.flush()
                    emit(DuskTransferProgress(transferred, total, false))
                }
            }
            val output = resolver.openOutputStream(target, "w")
                ?: throw IllegalStateException("无法打开目标输出流：$target")
            output.use { stream ->
                temp.inputStream().use { input -> input.copyTo(stream) }
                stream.flush()
            }
            val size = temp.length()
            emit(DuskTransferProgress(size, size, true))
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    /**
     * 上传请求体并回报进度。
     *
     * 进度事件允许合并：写线程无法挂起，缓冲满时较旧进度会被丢弃，但不会丢失最终完成事件。
     */
    fun upload(request: Request): Flow<DuskTransferProgress> = channelFlow {
        val original = requireNotNull(request.body) { "上传请求必须携带请求体" }
        val total = original.contentLength().takeIf { it >= 0 }
        val transferred = AtomicLong(0L)
        val progressBody = object : RequestBody() {
            override fun contentType() = original.contentType()

            override fun contentLength(): Long = original.contentLength()

            override fun isOneShot(): Boolean = original.isOneShot()

            // 双工请求体必须原样转发，否则 OkHttp 会按普通请求体处理，流式上传被降级。
            override fun isDuplex(): Boolean = original.isDuplex()

            override fun writeTo(sink: BufferedSink) {
                val counter = object : ForwardingSink(sink) {
                    override fun write(source: Buffer, byteCount: Long) {
                        super.write(source, byteCount)
                        val current = transferred.addAndGet(byteCount)
                        trySend(DuskTransferProgress(current, total, false))
                    }
                }
                val buffered = counter.buffer()
                original.writeTo(buffered)
                buffered.flush()
            }
        }
        val uploadRequest = request.newBuilder().method(request.method, progressBody).build()
        val call = callFactory.newCall(uploadRequest)
        val watchdog = launch {
            try {
                awaitCancellation()
            } finally {
                call.cancel()
            }
        }
        try {
            withContext(ioDispatcher) {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        throw DuskHttpStatusException(response.code, "上传失败：HTTP ${response.code}")
                    }
                }
            }
            val size = transferred.get()
            send(DuskTransferProgress(size, total ?: size, true))
        } catch (timeout: SocketTimeoutException) {
            if (!currentCoroutineContext().isActive) return@channelFlow
            throw DuskNetworkTimeoutException("上传超时", timeout)
        } catch (closed: IOException) {
            if (currentCoroutineContext().isActive) throw closed
        } finally {
            watchdog.cancel()
            call.cancel()
        }
    }

    private fun downloadFlow(
        request: Request,
        block: suspend ProducerScope<DuskTransferProgress>.(call: Call, emit: suspend (DuskTransferProgress) -> Unit) -> Unit,
    ): Flow<DuskTransferProgress> = channelFlow {
        val call = callFactory.newCall(request)
        val watchdog = launch {
            try {
                awaitCancellation()
            } finally {
                call.cancel()
            }
        }
        try {
            withContext(ioDispatcher) { block(call) { progress -> send(progress) } }
        } catch (timeout: SocketTimeoutException) {
            if (!currentCoroutineContext().isActive) return@channelFlow
            throw DuskNetworkTimeoutException("下载超时", timeout)
        } catch (timeout: InterruptedIOException) {
            if (!currentCoroutineContext().isActive) return@channelFlow
            throw DuskNetworkTimeoutException("下载调用超时", timeout)
        } catch (closed: IOException) {
            if (currentCoroutineContext().isActive) throw closed
        } finally {
            watchdog.cancel()
            call.cancel()
        }
    }

    private suspend fun streamBody(
        call: Call,
        onChunk: suspend (total: Long?, transferred: Long, buffer: ByteArray, read: Int) -> Unit,
    ) {
        call.execute().use { response ->
            if (!response.isSuccessful) {
                throw DuskHttpStatusException(response.code, "下载失败：HTTP ${response.code}")
            }
            val total = response.body.contentLength().takeIf { it >= 0 }
            val buffer = ByteArray(BUFFER_SIZE)
            var transferred = 0L
            response.body.byteStream().use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    transferred += read
                    onChunk(total, transferred, buffer, read)
                }
            }
        }
    }

    /** 优先原子替换，文件系统不支持时退化为普通替换。 */
    private fun moveAtomically(source: File, target: File) {
        val sourcePath = source.toPath()
        val targetPath = target.toPath()
        try {
            Files.move(sourcePath, targetPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(sourcePath, targetPath, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private companion object {
        /** 下载临时文件后缀。 */
        const val PART_SUFFIX: String = ".part"

        /** 单次读写缓冲区大小。 */
        const val BUFFER_SIZE: Int = 8 * 1024

        /** 同一目标 `.part` 文件写锁，进程内共享；条目只与下载路径数量同阶，不主动回收。 */
        val partLocks = java.util.concurrent.ConcurrentHashMap<String, Mutex>()
    }
}
