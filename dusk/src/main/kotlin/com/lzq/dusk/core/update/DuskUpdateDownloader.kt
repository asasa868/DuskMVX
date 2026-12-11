/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 18:49
 * @version 2.1.0
 * @description: 安装包下载边界与默认实现
 *
 * `core` 不依赖任何网络客户端，默认实现直接使用 JDK `HttpURLConnection`；
 * 需要断点续传等能力时，宿主或 `work` 包可实现本接口替换默认实现。
 */
package com.lzq.dusk.core.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * 安装包下载边界。
 *
 * 实现必须把完整字节写入 [target]，并在失败或协程取消时删除未完成的 [target]，
 * 不得留下半截文件。[DuskUpdater] 会把 [target] 指向同目录的 `.part` 暂存文件，
 * 校验通过后再原子改名为正式安装包。
 */
fun interface DuskUpdateDownloader {
    /**
     * 下载 [url] 到 [target]。
     *
     * @param url 安装包地址；协议白名单由 [DuskUpdater] 在调用前强制执行。
     * @param target 下载目标文件，父目录由调用方保证存在。
     * @param onProgress 进度回调，参数为已下载字节数与总字节数（长度未知时为空）。
     * 可能在后台上执行，宿主需自行切换到主线程再更新界面。
     * @throws DuskUpdateException 下载失败时抛出，且不得留下半截文件。
     */
    suspend fun download(url: String, target: File, onProgress: (downloaded: Long, total: Long?) -> Unit)
}

/**
 * 基于 JDK [HttpURLConnection] 的默认下载实现。
 *
 * 直接写入调用方给定的 [target]，失败与取消时删除该文件；协程取消时主动断开连接，
 * 让阻塞中的读取立即抛错并进入清理分支。
 *
 * @param connectTimeoutMillis 建立连接超时毫秒数。
 * @param readTimeoutMillis 单次读取超时毫秒数。
 */
class HttpUrlConnectionUpdateDownloader(
    private val connectTimeoutMillis: Int = DEFAULT_CONNECT_TIMEOUT_MILLIS,
    private val readTimeoutMillis: Int = DEFAULT_READ_TIMEOUT_MILLIS,
) : DuskUpdateDownloader {

    override suspend fun download(
        url: String,
        target: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ) {
        withContext(Dispatchers.IO) {
            val connection = try {
                (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = connectTimeoutMillis
                    readTimeout = readTimeoutMillis
                    instanceFollowRedirects = true
                    requestMethod = "GET"
                }
            } catch (error: Throwable) {
                currentCoroutineContext().ensureActive()
                throw DuskUpdateException(DuskUpdateError.DOWNLOAD_FAILED, "无法创建下载连接：$url", error)
            }
            // 取消时主动断开连接，唤醒阻塞在 read 上的线程。
            val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                if (cause != null) connection.disconnect()
            }
            try {
                target.parentFile?.mkdirs()
                val responseCode = connection.responseCode
                if (responseCode !in 200..299) {
                    throw DuskUpdateException(DuskUpdateError.DOWNLOAD_FAILED, "下载失败：HTTP $responseCode")
                }
                val total = connection.contentLengthLong.takeIf { it >= 0L }
                var downloaded = 0L
                target.outputStream().use { output ->
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, total)
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                target.delete()
                throw cancelled
            } catch (error: Throwable) {
                target.delete()
                // 连接被取消触发的中断优先按取消处理，避免被包装成下载失败。
                currentCoroutineContext().ensureActive()
                if (error is DuskUpdateException) throw error
                throw DuskUpdateException(
                    DuskUpdateError.DOWNLOAD_FAILED,
                    "下载安装包失败：${error.message ?: error.javaClass.simpleName}",
                    error,
                )
            } finally {
                cancelHandle?.dispose()
                connection.disconnect()
            }
        }
    }
}

/** 建立连接超时：15 秒。 */
private const val DEFAULT_CONNECT_TIMEOUT_MILLIS = 15_000

/** 单次读取超时：30 秒。 */
private const val DEFAULT_READ_TIMEOUT_MILLIS = 30_000

/** 读写缓冲区大小：8 KiB。 */
private const val DOWNLOAD_BUFFER_SIZE = 8 * 1024
