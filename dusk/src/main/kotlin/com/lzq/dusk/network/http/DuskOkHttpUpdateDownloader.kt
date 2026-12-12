/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 22:10
 * @version 2.1.0
 * @description: 基于 OkHttp 的安装包下载实现
 *
 * 复用框架已配置的 `OkHttpClient`（认证、代理、TLS、日志与连接池保持一致），
 * 只通过 `newBuilder()` 覆盖连接与读取超时；失败或取消时删除半截文件。
 */
package com.lzq.dusk.network.http

import com.lzq.dusk.core.update.DuskUpdateDownloader
import com.lzq.dusk.core.update.DuskUpdateError
import com.lzq.dusk.core.update.DuskUpdateException
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 基于 OkHttp 的安装包下载实现。
 *
 * 直接写入调用方给定的 [File]，非 2xx 响应、回调异常、IO 失败与协程取消都会删除该文件；
 * 协程取消时主动 `call.cancel()`，让阻塞中的读取立即抛错并进入清理分支。
 *
 * @param clientProvider 客户端工厂，默认复用网络插件登记的单例客户端；
 * 工厂只在真正开始下载时调用，安装期不创建任何连接池或线程。
 * @param connectTimeoutMillis 建立连接超时毫秒数。
 * @param readTimeoutMillis 单次读取超时毫秒数。
 */
class DuskOkHttpUpdateDownloader(
    private val clientProvider: () -> OkHttpClient = { DuskNetworkRuntime.network().client },
    private val connectTimeoutMillis: Int = DEFAULT_CONNECT_TIMEOUT_MILLIS,
    private val readTimeoutMillis: Int = DEFAULT_READ_TIMEOUT_MILLIS,
) : DuskUpdateDownloader {

    override suspend fun download(
        url: String,
        target: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ) {
        withContext(Dispatchers.IO) {
            // 地址非法时 OkHttp 的构建器直接抛 IllegalArgumentException，这里转成更新异常。
            val request = try {
                Request.Builder().url(url).get().build()
            } catch (error: IllegalArgumentException) {
                throw DuskUpdateException(DuskUpdateError.DOWNLOAD_FAILED, "下载地址不合法：$url", error)
            }
            // newBuilder 复用原客户端的连接池、调度器与拦截器，只覆盖下载专用超时。
            val client = try {
                clientProvider().newBuilder()
                    .connectTimeout(connectTimeoutMillis.toLong(), TimeUnit.MILLISECONDS)
                    .readTimeout(readTimeoutMillis.toLong(), TimeUnit.MILLISECONDS)
                    .build()
            } catch (error: Throwable) {
                currentCoroutineContext().ensureActive()
                throw DuskUpdateException(DuskUpdateError.DOWNLOAD_FAILED, "无法创建下载客户端", error)
            }
            val call = client.newCall(request)
            // 取消时主动断开连接，唤醒阻塞在 read 上的线程。
            val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                if (cause != null) call.cancel()
            }
            try {
                target.parentFile?.mkdirs()
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        throw DuskUpdateException(
                            DuskUpdateError.DOWNLOAD_FAILED,
                            "下载失败：HTTP ${response.code}",
                        )
                    }
                    val body = response.body
                    val contentLength = body.contentLength()
                    val total = contentLength.takeIf { it >= 0L }
                    var downloaded = 0L
                    onProgress(downloaded, total)
                    FileOutputStream(target).use { output ->
                        body.byteStream().use { input ->
                            val buffer = ByteArray(BUFFER_SIZE)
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
                    // 连接被中途截断时读取会提前结束，必须按声明长度校验，避免把残缺文件当成完整下载。
                    if (total != null && downloaded != total) {
                        throw DuskUpdateException(
                            DuskUpdateError.DOWNLOAD_FAILED,
                            "下载不完整：期望 $total 字节，实际 $downloaded 字节",
                        )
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
            }
        }
    }

    companion object {
        /** 建立连接超时：15 秒。 */
        private const val DEFAULT_CONNECT_TIMEOUT_MILLIS = 15_000

        /** 单次读取超时：30 秒。 */
        private const val DEFAULT_READ_TIMEOUT_MILLIS = 30_000

        /** 读写缓冲区大小：8 KiB。 */
        private const val BUFFER_SIZE = 8 * 1024
    }
}
