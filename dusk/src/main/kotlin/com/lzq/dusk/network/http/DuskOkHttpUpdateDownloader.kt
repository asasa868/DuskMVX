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
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 基于 OkHttp 的安装包下载实现。
 *
 * 直接写入调用方给定的 [File]，非 2xx 响应、回调异常、IO 失败与协程取消都会删除该文件；
 * 协程取消时主动 `call.cancel()`，让阻塞中的读取立即抛错并进入清理分支。
 * 请求经网络插件统一入口发出，因此同样遵循域名容灾与调试 Base URL 覆盖；
 * 宿主自定义 `clientProvider` 时只套用这两项地址策略，调试抓包拦截器仍取决于该客户端自身配置。
 * 下载客户端关闭跨协议重定向：安装包地址由更新校验强制为 https，跟随降级到明文违背这一校验，
 * 因此 https→http 的跳转不跟随并按下载失败处理，同协议重定向照常跟随。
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
            // newBuilder 复用原客户端的连接池、调度器与拦截器，只覆盖下载专用超时；
            // 再经网络层统一入口套上容灾与调试 Base URL 覆盖，避免下载绕过插件的地址改写。
            val call = try {
                val base = clientProvider().newBuilder()
                    .connectTimeout(connectTimeoutMillis.toLong(), TimeUnit.MILLISECONDS)
                    .readTimeout(readTimeoutMillis.toLong(), TimeUnit.MILLISECONDS)
                    // 安装包地址已强制为 https，禁止跟随跨协议重定向，避免被降级到明文下载。
                    .followSslRedirects(false)
                    .build()
                DuskNetworkRuntime.network().instrumentCallFactory(base).newCall(request)
            } catch (error: Throwable) {
                currentCoroutineContext().ensureActive()
                throw DuskUpdateException(DuskUpdateError.DOWNLOAD_FAILED, "无法创建下载客户端", error)
            }
            // 协程一开始取消就断开连接，唤醒阻塞在 execute 或 read 上的线程。
            val cancelWatch = cancelOnCancellation(call)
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
                cancelWatch.close()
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

/** 更新下载取消回调的登记凭据：关闭即解除回调并结束子任务。 */
private class CancelWatch(private val watch: Job, private val handle: DisposableHandle) {
    /** 先解除取消回调再结束子任务，之后协程取消不再影响已结束的请求。 */
    fun close() {
        handle.dispose()
        watch.cancel()
    }
}

/**
 * 当前协程被取消时立即取消 [call]。
 *
 * 不能直接在当前协程的任务上 `invokeOnCompletion`：该回调只在任务终态触发，
 * 而任务要等阻塞中的 `execute` 或 `read` 返回才会进入终态，回调几乎永远不会在需要时执行。
 * 这里改为挂一个子任务：父任务一开始取消，子任务立刻完成并触发回调，断开连接唤醒阻塞线程。
 */
private suspend fun cancelOnCancellation(call: Call): CancelWatch {
    val watch = Job(currentCoroutineContext().job)
    return CancelWatch(watch, watch.invokeOnCompletion { call.cancel() })
}
