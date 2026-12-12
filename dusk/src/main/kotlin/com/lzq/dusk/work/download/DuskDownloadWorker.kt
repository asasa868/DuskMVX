/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:40
 * @version 2.1.0
 * @description: 断点续传下载 Worker
 *
 * 只做编排：解析入队参数 → 调 [DuskDownloadEngine] 落 `.part` → 复制到目标 Uri，
 * 过程中把进度写进 `setProgress`，按需展示数据同步类型的前台服务通知。
 */
package com.lzq.dusk.work.download

import android.content.Context
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.work.notification.DuskWorkNotifications
import com.lzq.dusk.work.runtime.DuskWorkException
import com.lzq.dusk.work.runtime.DuskWorkRuntime
import com.lzq.dusk.work.runtime.NOT_INSTALLED_MESSAGE
import com.lzq.dusk.work.runtime.TAG_LOG
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 断点续传下载 Worker。
 *
 * 由 [DuskWork.enqueueDownload] 入队；宿主不应直接实例化。
 */
class DuskDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val options = DuskWorkRuntime.options()
            ?: return Result.failure(failureData(NOT_INSTALLED_MESSAGE))
        val url = inputData.getString(INPUT_URL)
            ?: return Result.failure(failureData("缺少下载地址"))
        val target = inputData.getString(INPUT_TARGET)?.let(Uri::parse)
            ?: return Result.failure(failureData("缺少目标地址"))
        val headers = decodeHeaders(inputData.getNullableStringArray(INPUT_HEADERS))
        val expectedSha256 = inputData.getString(INPUT_SHA256)
        val resume = inputData.getBoolean(INPUT_RESUME, true)
        // .part 键必须包含本次下载的完整身份，避免同地址不同请求共用半成品。
        val partFile = DuskDownloadEngine.partFile(
            context = applicationContext,
            url = url,
            headers = headers,
            target = target.toString(),
            expectedSha256 = expectedSha256,
        )
        val title = DOWNLOAD_TITLE
        val summary = Uri.parse(url).host ?: url
        var shownPercent = UNKNOWN_PERCENT
        return try {
            if (options.progressNotificationEnabled) {
                showForeground(
                    DuskWorkNotifications.foregroundInfo(applicationContext, options, title, summary),
                )
            }
            val file = DuskDownloadEngine(clientProvider = options.clientProvider)
                .download(url, partFile, headers, resume, expectedSha256) { done, total ->
                setProgress(progressData(done, total))
                if (options.progressNotificationEnabled) {
                    val percent = percentOf(done, total)
                    if (percent != shownPercent) {
                        shownPercent = percent
                        showForeground(
                            DuskWorkNotifications.foregroundInfo(
                                context = applicationContext,
                                options = options,
                                title = title,
                                text = progressText(summary, percent),
                                progress = percent,
                                max = PERCENT_MAX,
                            ),
                        )
                    }
                }
            }
            withContext(Dispatchers.IO) { copyToTarget(file, target) }
            file.delete()
            Result.success(progressData(1L, 1L))
        } catch (cancelled: CancellationException) {
            // 任务被取消时不会再有下一次尝试，半截文件没有复用价值。
            partFile.delete()
            throw cancelled
        } catch (error: Throwable) {
            DuskLog.w(TAG_LOG, "下载任务失败：$url", error)
            val canRetry = runAttemptCount < options.maxDownloadRetries
            if (canRetry) {
                Result.retry()
            } else {
                // 达到重试上限后清理临时文件，避免缓存目录长期残留半成品。
                partFile.delete()
                Result.failure(failureData(error.message ?: error.javaClass.simpleName))
            }
        } finally {
            DuskWorkNotifications.cancel(applicationContext)
        }
    }

    /** 展示前台服务通知；系统拒绝后台启动前台服务时降级为纯后台执行。 */
    private suspend fun showForeground(info: ForegroundInfo) {
        try {
            setForeground(info)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (refused: RuntimeException) {
            // Android 12 起后台启动前台服务可能被系统拒绝，此时任务仍可继续在后台执行。
            DuskLog.w(TAG_LOG, "前台通知展示失败，任务继续在后台执行", refused)
        }
    }

    /** 把已完成的 `.part` 文件复制到目标 Uri，目标只会在下载完整后收到内容。 */
    private fun copyToTarget(source: File, target: Uri) {
        val output = applicationContext.contentResolver.openOutputStream(target, WRITE_MODE)
            ?: throw DuskWorkException("无法打开目标地址：$target")
        output.use { sink ->
            source.inputStream().use { input -> input.copyTo(sink) }
        }
    }

    /** 构造进度数据，总长度未知时不写入总量键。内部可见以便单测直接核对数据映射。 */
    internal fun progressData(downloaded: Long, total: Long?): Data =
        Data.Builder()
            .putLong(PROGRESS_KEY, downloaded)
            .apply { if (total != null && total >= 0L) putLong(TOTAL_KEY, total) }
            .build()

    /** 构造失败数据，异常信息截断到 `Data` 可承载的长度。 */
    private fun failureData(message: String?): Data = Data.Builder()
        .putString(ERROR_KEY, message?.take(MAX_ERROR_LENGTH) ?: "未知错误")
        .build()

    /** 计算百分比，总量未知时返回 [UNKNOWN_PERCENT]。 */
    private fun percentOf(downloaded: Long, total: Long?): Int {
        if (total == null || total <= 0L) return UNKNOWN_PERCENT
        return ((downloaded * PERCENT_MAX) / total).toInt().coerceIn(0, PERCENT_MAX)
    }

    /** 生成进度文案。 */
    private fun progressText(summary: String, percent: Int): String =
        if (percent == UNKNOWN_PERCENT) "$summary · 正在下载" else "$summary · 已下载 $percent%"

    /** 还原入队时编码的请求头；数组元素可能为空，空元素直接跳过。 */
    private fun decodeHeaders(encoded: Array<String?>?): Map<String, String> {
        if (encoded.isNullOrEmpty()) return emptyMap()
        return encoded.mapNotNull { line ->
            if (line == null) return@mapNotNull null
            val separator = line.indexOf(HEADER_SEPARATOR)
            if (separator <= 0) return@mapNotNull null
            line.substring(0, separator) to line.substring(separator + HEADER_SEPARATOR.length)
        }.toMap()
    }

    companion object {
        /** 进度数据键：已下载字节数。 */
        const val PROGRESS_KEY: String = "dusk_work_progress"

        /** 进度数据键：总字节数，长度未知时不存在。 */
        const val TOTAL_KEY: String = "dusk_work_total"

        /** 失败原因数据键。 */
        const val ERROR_KEY: String = "dusk_work_error"

        /** 入队参数键：下载地址。 */
        internal const val INPUT_URL: String = "dusk_work_input_url"

        /** 入队参数键：目标 Uri。 */
        internal const val INPUT_TARGET: String = "dusk_work_input_target"

        /** 入队参数键：请求头。 */
        internal const val INPUT_HEADERS: String = "dusk_work_input_headers"

        /** 入队参数键：期望的 SHA-256。 */
        internal const val INPUT_SHA256: String = "dusk_work_input_sha256"

        /** 入队参数键：是否允许续传。 */
        internal const val INPUT_RESUME: String = "dusk_work_input_resume"

        /** 请求头编码分隔符。 */
        internal const val HEADER_SEPARATOR: String = ": "

        /** 进度通知标题。 */
        private const val DOWNLOAD_TITLE: String = "正在下载"

        /** 进度百分比上限。 */
        private const val PERCENT_MAX: Int = 100

        /** 未知进度标记。 */
        private const val UNKNOWN_PERCENT: Int = -1

        /** 目标 Uri 写入模式。 */
        private const val WRITE_MODE: String = "w"

        /** 失败信息最大长度。 */
        private const val MAX_ERROR_LENGTH: Int = 512
    }
}
