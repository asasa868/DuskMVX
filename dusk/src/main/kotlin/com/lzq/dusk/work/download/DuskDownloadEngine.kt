/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:34
 * @version 2.1.0
 * @description: 断点续传下载实现
 *
 * 基于 OkHttp 实现，复用网络插件的客户端配置；先写应用缓存目录下的 `.part` 文件，
 * 再用 `Range` 头向服务端续传：206 追加写入、200 从头重写、416 丢弃半成品重下一次；
 * 完成后校验可选 SHA-256，失败或取消时按语义清理临时文件。
 */
package com.lzq.dusk.work.download

import android.content.Context
import com.lzq.dusk.network.http.DuskNetworkRuntime
import com.lzq.dusk.work.runtime.DuskWorkException
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 断点续传下载实现。
 *
 * 只负责「把远端字节安全落到本地 `.part` 文件」，不感知 `WorkManager` 与通知；
 * 取消时删除半截文件，普通失败保留文件供下一次续传。
 *
 * @param clientProvider 客户端工厂，为空时复用网络插件登记的单例客户端；
 * 工厂只在真正开始下载时调用，框架用 `newBuilder()` 覆盖下载专用超时并复用连接池。
 * @param connectTimeoutMillis 建立连接超时毫秒数。
 * @param readTimeoutMillis 单次读取超时毫秒数。
 */
internal class DuskDownloadEngine(
    private val clientProvider: (() -> OkHttpClient)? = null,
    private val connectTimeoutMillis: Int = DEFAULT_CONNECT_TIMEOUT_MILLIS,
    private val readTimeoutMillis: Int = DEFAULT_READ_TIMEOUT_MILLIS,
) {
    /**
     * 下载 [url] 到 [partFile]。
     *
     * @param headers 附加请求头，`Range` 由本实现按已有长度自行追加。
     * @param resume 是否复用已有 [partFile] 续传。
     * @param expectedSha256 可选的 SHA-256 十六进制摘要，不匹配时删除文件并抛错。
     * @param onProgress 进度回调，参数为已下载字节数与总字节数（长度未知时为空）。
     * @return 已完整写入的 [partFile]。
     * @throws DuskWorkException 下载失败或校验失败时抛出。
     */
    suspend fun download(
        url: String,
        partFile: File,
        headers: Map<String, String>,
        resume: Boolean,
        expectedSha256: String?,
        onProgress: suspend (downloaded: Long, total: Long?) -> Unit,
    ): File {
        // 同一个 .part 文件必须串行写入：两路并发各写各的偏移会互相截断，
        // 续传长度也会读到对方写到一半的内容。锁按文件路径登记，进程内全局共享。
        val lock = partLocks.computeIfAbsent(partFile.absolutePath) { Mutex() }
        return lock.withLock {
            withContext(Dispatchers.IO) {
                partFile.parentFile?.mkdirs()
                val existing = if (resume && partFile.isFile) partFile.length() else 0L
                try {
                    fetch(url, partFile, headers, existing, onProgress, allowRestart = true)
                    verifyChecksum(partFile, expectedSha256)
                } catch (cancelled: CancellationException) {
                    // 取消说明这次任务不会再有下一次尝试，半截文件没有复用价值。
                    partFile.delete()
                    throw cancelled
                } catch (error: Throwable) {
                    // 连接被取消触发的中断优先按取消处理，避免被包装成下载失败。
                    currentCoroutineContext().ensureActive()
                    if (error is DuskWorkException) throw error
                    throw DuskWorkException("下载失败：${error.message ?: error.javaClass.simpleName}", error)
                }
                partFile
            }
        }
    }

    /** 发起请求并按响应码决定续传、重写还是失败；416 时丢掉半成品再下一次。 */
    private suspend fun fetch(
        url: String,
        partFile: File,
        headers: Map<String, String>,
        existing: Long,
        onProgress: suspend (downloaded: Long, total: Long?) -> Unit,
        allowRestart: Boolean,
    ) {
        var attemptExisting = existing
        var canRestart = allowRestart
        while (true) {
            val request = buildRequest(url, headers, attemptExisting)
            val call = client().newCall(request)
            // 取消时主动断开连接，唤醒阻塞在 read 上的线程。
            val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                if (cause != null) call.cancel()
            }
            val restart = try {
                call.execute().use { response ->
                    when (val code = response.code) {
                        HTTP_RANGE_NOT_SATISFIABLE -> {
                            if (!canRestart) throw DuskWorkException("服务端拒绝续传区间（HTTP $code）")
                            // 已下载长度超过服务端文件时区间不可满足，丢掉半成品从头再来。
                            partFile.delete()
                            true
                        }

                        HTTP_PARTIAL_CONTENT -> {
                            writeBody(response.body.byteStream(), response.body.contentLength(), partFile, attemptExisting, onProgress)
                            false
                        }

                        in HTTP_OK..HTTP_LAST_SUCCESS -> {
                            // 服务端忽略 Range 时按完整响应重写，避免旧内容拼接出错误文件。
                            partFile.delete()
                            writeBody(response.body.byteStream(), response.body.contentLength(), partFile, 0L, onProgress)
                            false
                        }

                        else -> throw DuskWorkException("下载失败：HTTP $code")
                    }
                }
            } finally {
                cancelHandle?.dispose()
            }
            if (!restart) return
            attemptExisting = 0L
            canRestart = false
        }
    }

    /** 组装下载请求：附加请求头，并在已有内容时带上续传区间。 */
    private fun buildRequest(url: String, headers: Map<String, String>, existing: Long): Request {
        val builder = Request.Builder().url(url).get()
        headers.forEach { (name, value) -> builder.header(name, value) }
        if (existing > 0L) {
            builder.header(HEADER_RANGE, "$RANGE_UNIT$existing-")
        }
        return builder.build()
    }

    /**
     * 按下载专用超时派生客户端。
     *
     * `newBuilder()` 复用原客户端的连接池、调度器与拦截器，超时只影响本次下载。
     */
    private fun client(): OkHttpClient =
        (clientProvider ?: { DuskNetworkRuntime.network().client })().newBuilder()
            .connectTimeout(connectTimeoutMillis.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(readTimeoutMillis.toLong(), TimeUnit.MILLISECONDS)
            .build()

    /** 把响应体写入 `.part` 文件，进度从已有长度开始单调递增。 */
    private suspend fun writeBody(
        input: InputStream,
        contentLength: Long,
        partFile: File,
        start: Long,
        onProgress: suspend (downloaded: Long, total: Long?) -> Unit,
    ) {
        val total = if (contentLength >= 0L) start + contentLength else null
        var downloaded = start
        onProgress(downloaded, total)
        FileOutputStream(partFile, start > 0L).use { output ->
            input.use { stream ->
                val buffer = ByteArray(BUFFER_SIZE)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = stream.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    downloaded += read
                    onProgress(downloaded, total)
                }
            }
        }
        // 连接被中途截断时读取会提前结束，必须按声明长度校验，避免把残缺文件当成完整下载。
        if (total != null && downloaded != total) {
            throw DuskWorkException("下载不完整：期望 $total 字节，实际 $downloaded 字节")
        }
    }

    /** 校验可选 SHA-256，摘要不匹配时删除文件并抛错。 */
    private fun verifyChecksum(file: File, expectedSha256: String?) {
        if (expectedSha256 == null) return
        val actual = sha256Hex(file)
        if (!actual.equals(expectedSha256.trim(), ignoreCase = true)) {
            file.delete()
            throw DuskWorkException("SHA-256 校验失败：期望 $expectedSha256，实际 $actual")
        }
    }

    companion object {
        /** 下载临时目录，位于应用缓存目录下，系统可在空间紧张时回收。 */
        const val DOWNLOAD_DIRECTORY: String = "dusk-work/downloads"

        /**
         * 由一次下载的完整身份推导 `.part` 文件。
         *
         * 只用地址做键会让「同地址、不同目标/不同身份头/不同摘要」的下载共用同一个半成品，
         * 续传时拼出别人的内容。因此把地址、目标 Uri、期望摘要与全部请求头一起纳入键：
         * 同一份输入始终映射到同一文件（续传能命中），任一维度不同就是不同文件。
         * 请求头按名称（忽略大小写）与值排序，顺序不同不影响结果；`Range` 由引擎自行追加，不参与。
         *
         * @param headers 本次下载的附加请求头。
         * @param target 目标 Uri 的字符串形式，为空表示只按其余维度区分。
         * @param expectedSha256 期望的 SHA-256 摘要，为空表示不校验。
         */
        fun partFile(
            context: Context,
            url: String,
            headers: Map<String, String> = emptyMap(),
            target: String? = null,
            expectedSha256: String? = null,
        ): File = File(
            File(context.cacheDir, DOWNLOAD_DIRECTORY),
            sha256Hex(partKey(url, headers, target, expectedSha256)).take(PART_NAME_LENGTH) + PART_SUFFIX,
        )

        /** 拼出稳定的 .part 键：各维度分段写入，避免不同组合拼出同一字符串。 */
        private fun partKey(
            url: String,
            headers: Map<String, String>,
            target: String?,
            expectedSha256: String?,
        ): String = buildString {
            append(KEY_VERSION).append('\n')
            append(url).append('\n')
            append(target.orEmpty()).append('\n')
            append(expectedSha256.orEmpty().trim().lowercase()).append('\n')
            headers.entries
                .filterNot { (name, _) -> name.equals(HEADER_RANGE, ignoreCase = true) }
                .map { (name, value) -> name.lowercase() to value }
                .sortedWith(compareBy({ it.first }, { it.second }))
                .forEach { (name, value) -> append(name).append(':').append(value).append('\n') }
        }

        /** 同一 .part 文件的写锁，进程内共享；条目只与下载路径数量同阶，不主动回收。 */
        private val partLocks = java.util.concurrent.ConcurrentHashMap<String, Mutex>()
    }
}

/** 计算文件内容的 SHA-256 十六进制摘要。 */
private fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().toHex()
}

/** 计算字符串的 SHA-256 十六进制摘要。 */
private fun sha256Hex(value: String): String =
    MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)).toHex()

/** 把字节数组转为小写十六进制字符串。 */
private fun ByteArray.toHex(): String = joinToString(separator = "") { byte -> "%02x".format(byte) }

/** 建立连接超时：15 秒。 */
private const val DEFAULT_CONNECT_TIMEOUT_MILLIS = 15_000

/** 单次读取超时：30 秒。 */
private const val DEFAULT_READ_TIMEOUT_MILLIS = 30_000

/** 读写缓冲区大小：8 KiB。 */
private const val BUFFER_SIZE = 8 * 1024

/** `.part` 文件名的摘要长度。 */
private const val PART_NAME_LENGTH = 32

/** `.part` 文件后缀。 */
private const val PART_SUFFIX = ".part"

/** `.part` 键格式版本；键维度变化时递增，避免旧半成品被错误复用。 */
private const val KEY_VERSION = "v2"

/** 续传请求头名称。 */
private const val HEADER_RANGE = "Range"

/** 续传请求头单位。 */
private const val RANGE_UNIT = "bytes="

/** 部分内容响应码。 */
private const val HTTP_PARTIAL_CONTENT = 206

/** 请求区间不可满足响应码。 */
private const val HTTP_RANGE_NOT_SATISFIABLE = 416

/** 成功响应码下界。 */
private const val HTTP_OK = 200

/** 成功响应码上界。 */
private const val HTTP_LAST_SUCCESS = 299
