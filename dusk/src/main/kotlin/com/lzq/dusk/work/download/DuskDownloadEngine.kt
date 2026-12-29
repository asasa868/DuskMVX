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
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.network.DuskCallCancellation
import com.lzq.dusk.network.http.DuskNetworkRuntime
import com.lzq.dusk.work.runtime.DuskWorkException
import com.lzq.dusk.work.runtime.TAG_LOG
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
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
        // 续传长度也会读到对方写到一半的内容。锁按文件路径登记，最后一个使用者释放后移除条目。
        val lockPath = partFile.absolutePath
        val entry = acquirePartLock(lockPath)
        try {
            return entry.mutex.withLock {
                withContext(Dispatchers.IO) {
                    partFile.parentFile?.mkdirs()
                    val existing = if (resume && partFile.isFile) partFile.length() else 0L
                    try {
                        fetch(url, partFile, headers, existing, onProgress, allowRestart = true)
                        verifyChecksum(partFile, expectedSha256)
                    } catch (error: Throwable) {
                        val context = currentCoroutineContext()
                        if (error is CancellationException || !context.isActive) {
                            // call.cancel() 会先让阻塞读取抛出 IO 异常，只要协程已取消就按取消语义处理：
                            // 删除半截文件并以取消结束，不包装成下载失败。
                            deletePartFile(partFile, "续传下载取消")
                            context.ensureActive()
                            throw error
                        }
                        if (error is DuskWorkException) throw error
                        throw DuskWorkException.fromKey(
                            DuskErrorKey("dusk_error_work_download_failed"),
                            error.message ?: error.javaClass.simpleName,
                            cause = error,
                        )
                    }
                    partFile
                }
            }
        } finally {
            releasePartLock(lockPath, entry)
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
            val call = callFactory().newCall(request)
            // 协程一开始取消就断开连接，唤醒阻塞在 execute 或 read 上的线程。
            val cancelWatch = DuskCallCancellation().register(call)
            val restart = try {
                call.execute().use { response ->
                    when (val code = response.code) {
                        HTTP_RANGE_NOT_SATISFIABLE -> {
                            if (!canRestart) {
                                throw DuskWorkException.fromKey(
                                    DuskErrorKey("dusk_error_download_resume_range_rejected"),
                                    code,
                                )
                            }
                            // 已下载长度超过服务端文件时区间不可满足，丢掉半成品从头再来。
                            deletePartFile(partFile, "服务端拒绝续传区间")
                            true
                        }

                        HTTP_PARTIAL_CONTENT -> {
                            // 206 必须声明合法的 Content-Range 且起始偏移与本地已有长度一致，
                            // 否则会把服务端从头返回的内容拼到旧半成品后面得到损坏文件。
                            val range = parseContentRange(response.header(HEADER_CONTENT_RANGE))
                                ?: throw DuskWorkException.fromKey(
                                    DuskErrorKey("dusk_error_download_range_missing"),
                                )
                            if (range.start != attemptExisting) {
                                throw DuskWorkException.fromKey(
                                    DuskErrorKey("dusk_error_download_range_start_mismatch"),
                                    attemptExisting,
                                    range.start,
                                )
                            }
                            val expectedLength = range.end - range.start + 1L
                            val contentLength = response.body.contentLength()
                            if (contentLength >= 0L && contentLength != expectedLength) {
                                throw DuskWorkException.fromKey(
                                    DuskErrorKey("dusk_error_download_range_length_mismatch"),
                                    expectedLength,
                                    contentLength,
                                )
                            }
                            writeBody(
                                input = response.body.byteStream(),
                                contentLength = contentLength,
                                expectedLength = expectedLength,
                                partFile = partFile,
                                start = attemptExisting,
                                declaredTotal = range.total,
                                onProgress = onProgress,
                            )
                            false
                        }

                        in HTTP_OK..HTTP_LAST_SUCCESS -> {
                            // 服务端忽略 Range 时按完整响应重写，避免旧内容拼接出错误文件。
                            deletePartFile(partFile, "完整响应重写")
                            val contentLength = response.body.contentLength()
                            writeBody(
                                input = response.body.byteStream(),
                                contentLength = contentLength,
                                expectedLength = contentLength.takeIf { it >= 0L },
                                partFile = partFile,
                                start = 0L,
                                declaredTotal = null,
                                onProgress = onProgress,
                            )
                            false
                        }

                        else -> throw DuskWorkException.fromKey(
                            DuskErrorKey("dusk_error_update_download_failed_http"),
                            code,
                        )
                    }
                }
            } finally {
                cancelWatch.detach()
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
     * 按下载专用超时派生客户端，并接入网络插件的容灾与调试 Base URL 覆盖。
     *
     * `newBuilder()` 复用原客户端的连接池、调度器与拦截器，超时只影响本次下载；
     * 统一调用工厂让下载失败同样按策略切换到备用地址、调试切换地址时同步改写。
     */
    private fun callFactory(): Call.Factory {
        val base = (clientProvider ?: { DuskNetworkRuntime.network().client })().newBuilder()
            .connectTimeout(connectTimeoutMillis.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(readTimeoutMillis.toLong(), TimeUnit.MILLISECONDS)
            .build()
        return DuskNetworkRuntime.network().instrumentCallFactory(base)
    }

    /**
     * 把响应体写入 `.part` 文件，进度从已有长度开始单调递增。
     *
     * @param expectedLength 本次响应体应包含的字节数，已知时严格校验。
     * @param declaredTotal 服务端在 Content-Range 中声明的完整总长度，为空时按起始偏移加响应长度推算。
     */
    private suspend fun writeBody(
        input: InputStream,
        contentLength: Long,
        expectedLength: Long?,
        partFile: File,
        start: Long,
        declaredTotal: Long?,
        onProgress: suspend (downloaded: Long, total: Long?) -> Unit,
    ) {
        val total = declaredTotal ?: contentLength.takeIf { it >= 0L }?.let { start + it }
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
        if (expectedLength != null && downloaded - start != expectedLength) {
            throw DuskWorkException.fromKey(
                DuskErrorKey("dusk_error_download_incomplete"),
                expectedLength,
                downloaded - start,
            )
        }
        // 连接被中途截断时读取会提前结束，必须按声明长度校验，避免把残缺文件当成完整下载。
        if (total != null && downloaded != total) {
            throw DuskWorkException.fromKey(
                DuskErrorKey("dusk_error_download_incomplete"),
                total,
                downloaded,
            )
        }
    }

    /** 校验可选 SHA-256，摘要不匹配时删除文件并抛错。 */
    private fun verifyChecksum(file: File, expectedSha256: String?) {
        if (expectedSha256 == null) return
        val actual = sha256Hex(file)
        if (!actual.equals(expectedSha256.trim(), ignoreCase = true)) {
            deletePartFile(file, "SHA-256 校验失败")
            throw DuskWorkException.fromKey(
                DuskErrorKey("dusk_error_download_sha256_mismatch"),
                expectedSha256,
                actual,
            )
        }
    }

    /** 解析 `Content-Range: bytes start-end/total`；单位、区间或总量非法时返回空。 */
    private fun parseContentRange(header: String?): ContentRange? {
        val match = CONTENT_RANGE_PATTERN.matchEntire(header?.trim().orEmpty()) ?: return null
        val (unit, startText, endText, totalText) = match.destructured
        if (!unit.equals(CONTENT_RANGE_UNIT, ignoreCase = true)) return null
        val start = startText.toLongOrNull() ?: return null
        val end = endText.toLongOrNull() ?: return null
        val total = if (totalText == CONTENT_RANGE_UNKNOWN_TOTAL) {
            null
        } else {
            totalText.toLongOrNull() ?: return null
        }
        if (start < 0L || end < start) return null
        if (total != null && total <= end) return null
        return ContentRange(start, end, total)
    }

    /** 已解析的 Content-Range。 */
    private data class ContentRange(val start: Long, val end: Long, val total: Long?)

    /** 同一 `.part` 文件的写锁与使用者计数，计数归零后从登记表移除。 */
    private class PartLockEntry {
        val mutex: Mutex = Mutex()
        var users: Int = 0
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

        /** 同一 .part 文件的写锁登记表；最后一个使用者释放时移除条目，避免长期运行无界增长。 */
        private val partLocks = ConcurrentHashMap<String, PartLockEntry>()

        /** 取得指定路径的锁条目并登记一个使用者。 */
        private fun acquirePartLock(path: String): PartLockEntry =
            partLocks.compute(path) { _, existing ->
                (existing ?: PartLockEntry()).also { it.users += 1 }
            }!!

        /** 释放一个使用者；计数归零时原子移除条目。 */
        private fun releasePartLock(path: String, entry: PartLockEntry) {
            partLocks.computeIfPresent(path) { _, current ->
                if (current !== entry) return@computeIfPresent current
                current.users -= 1
                if (current.users <= 0) null else current
            }
        }

        /** 当前登记的锁条目数量；供测试确认使用结束后已回收。 */
        internal fun activePartLockCount(): Int = partLocks.size
    }
}


/** 删除 `.part` 临时文件，存在但删除失败时记录日志便于定位残留问题。 */
internal fun deletePartFile(file: File, reason: String): Boolean {
    if (!file.exists()) return true
    val deleted = file.delete()
    if (!deleted) {
        DuskLog.w(TAG_LOG, "删除下载临时文件失败（$reason）：${file.name}")
    }
    return deleted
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

/** 部分响应内容范围头。 */
private const val HEADER_CONTENT_RANGE = "Content-Range"

/** Content-Range 单位。 */
private const val CONTENT_RANGE_UNIT = "bytes"

/** Content-Range 总长未知的占位符。 */
private const val CONTENT_RANGE_UNKNOWN_TOTAL = "*"

/** Content-Range 格式：单位 + 起始 + 结束 + 总量或星号。 */
private val CONTENT_RANGE_PATTERN = Regex("""([A-Za-z]+)\s+(\d+)-(\d+)/(\d+|\*)""")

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
