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
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.i18n.DuskLocalizedException
import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.work.notification.DuskWorkNotifications
import com.lzq.dusk.work.runtime.DuskWorkRuntime
import com.lzq.dusk.work.runtime.DuskWorkerNotReadyPolicy
import com.lzq.dusk.work.runtime.TAG_LOG
import com.lzq.dusk.work.runtime.WORK_ERROR_KEY
import com.lzq.dusk.work.runtime.failureData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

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
            ?: return DuskWorkerNotReadyPolicy.result(
                applicationContext,
                DuskWorkRuntime.isDisabled,
                runAttemptCount,
            )
        val url = inputData.getString(INPUT_URL)
            ?: return Result.failure(
                failureData(
                    DuskErrorText.resolveKey(
                        applicationContext,
                        "dusk_error_work_download_missing_download_url",
                    ),
                ),
            )
        val target = inputData.getString(INPUT_TARGET)?.let(Uri::parse)
            ?: return Result.failure(
                failureData(
                    DuskErrorText.resolveKey(
                        applicationContext,
                        "dusk_error_work_download_missing_target_uri",
                    ),
                ),
            )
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
        val title = DuskErrorText.resolveKey(
            applicationContext,
            "dusk_text_work_download_downloading_2",
        )
        val summary = Uri.parse(url).host ?: url
        val safeUrl = redactDownloadUrl(url)
        val notificationId = DuskWorkNotifications.acquireNotificationId()
        val throttle = DuskDownloadProgressThrottle()
        var shownPercent = UNKNOWN_PERCENT
        var foregroundAllowed = options.progressNotificationEnabled
        var notificationShown = false
        return try {
            if (foregroundAllowed) {
                val info = DuskWorkNotifications.foregroundInfo(
                    context = applicationContext,
                    options = options,
                    title = title,
                    text = summary,
                    notificationId = notificationId,
                )
                if (showForeground(info)) {
                    notificationShown = true
                } else {
                    foregroundAllowed = false
                }
            }
            val file = DuskDownloadEngine(clientProvider = options.clientProvider)
                .download(url, partFile, headers, resume, expectedSha256) { done, total ->
                    // 进度回调节流：避免每 8 KiB 就写一次 WorkManager 数据库并刷新通知。
                    if (!throttle.shouldReport(done, total)) return@download
                    setProgress(progressData(done, total))
                    if (foregroundAllowed) {
                        val percent = percentOf(done, total)
                        if (percent != shownPercent) {
                            shownPercent = percent
                            val info = DuskWorkNotifications.foregroundInfo(
                                context = applicationContext,
                                options = options,
                                title = title,
                                text = progressText(summary, percent),
                                progress = percent,
                                max = PERCENT_MAX,
                                notificationId = notificationId,
                            )
                            if (showForeground(info)) {
                                notificationShown = true
                            } else {
                                foregroundAllowed = false
                            }
                        }
                    }
                }
            withContext(Dispatchers.IO) {
                DuskTargetCopier.copy(file, target, applicationContext.contentResolver)
            }
            deletePartFile(file, "下载完成后")
            Result.success(progressData(1L, 1L))
        } catch (cancelled: CancellationException) {
            // 任务被取消时不会再有下一次尝试，半截文件没有复用价值。
            deletePartFile(partFile, "任务取消")
            throw cancelled
        } catch (error: Throwable) {
            val rawMessage = when (error) {
                is DuskLocalizedException -> error.localizedMessage(applicationContext)
                else -> error.message
            }?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
            // 错误文本可能带完整地址，替换为脱敏地址后再记录与写入失败数据。
            val safeMessage = rawMessage.replace(url, safeUrl)
            // 异常消息本身包含完整地址时不附着原始异常，避免签名参数进入日志。
            val loggable = error.takeUnless { it.containsRawUrl(url) }
            DuskLog.w(TAG_LOG, "下载任务失败：$safeUrl（$safeMessage）", loggable)
            val canRetry = runAttemptCount < options.maxDownloadRetries
            if (canRetry) {
                Result.retry()
            } else {
                // 达到重试上限后清理临时文件，避免缓存目录长期残留半成品。
                deletePartFile(partFile, "重试耗尽")
                Result.failure(failureData(safeMessage))
            }
        } finally {
            // 只取消本次任务自己的通知，不能影响仍在运行的其它并发下载。
            if (notificationShown) DuskWorkNotifications.cancel(applicationContext, notificationId)
        }
    }

    /** 展示前台服务通知；系统拒绝后台启动前台服务时降级为纯后台执行，后续不再重复尝试。 */
    private suspend fun showForeground(info: ForegroundInfo): Boolean = try {
        setForeground(info)
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (refused: RuntimeException) {
        // Android 12 起后台启动前台服务可能被系统拒绝，此时任务仍可继续在后台执行。
        DuskLog.w(TAG_LOG, "前台通知展示失败，任务继续在后台执行", refused)
        false
    }

    /** 构造进度数据，总长度未知时不写入总量键。内部可见以便单测直接核对数据映射。 */
    internal fun progressData(downloaded: Long, total: Long?): Data =
        Data.Builder()
            .putLong(PROGRESS_KEY, downloaded)
            .apply { if (total != null && total >= 0L) putLong(TOTAL_KEY, total) }
            .build()

    /** 计算百分比，总量未知时返回 [UNKNOWN_PERCENT]。 */
    private fun percentOf(downloaded: Long, total: Long?): Int {
        if (total == null || total <= 0L) return UNKNOWN_PERCENT
        return ((downloaded * PERCENT_MAX) / total).toInt().coerceIn(0, PERCENT_MAX)
    }

    /** 生成进度文案。 */
    private fun progressText(summary: String, percent: Int): String =
        if (percent == UNKNOWN_PERCENT) {
            DuskErrorText.resolveKey(
                applicationContext,
                "dusk_text_work_download_downloading",
                summary,
            )
        } else {
            DuskErrorText.resolveKey(
                applicationContext,
                "dusk_text_work_download_downloaded",
                summary,
                percent,
            )
        }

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

    /** 判断异常或其原因链的消息是否包含原始完整地址。 */
    private fun Throwable.containsRawUrl(url: String): Boolean {
        val visited = HashSet<Throwable>()
        var current: Throwable? = this
        while (current != null && visited.add(current)) {
            if (current.message?.contains(url) == true) return true
            current = current.cause
        }
        return false
    }

    companion object {
        /** 进度数据键：已下载字节数。 */
        const val PROGRESS_KEY: String = "dusk_work_progress"

        /** 进度数据键：总字节数，长度未知时不存在。 */
        const val TOTAL_KEY: String = "dusk_work_total"

        /** 失败原因数据键。 */
        const val ERROR_KEY: String = WORK_ERROR_KEY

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

        /** 进度百分比上限。 */
        private const val PERCENT_MAX: Int = 100

        /** 未知进度标记。 */
        private const val UNKNOWN_PERCENT: Int = -1
    }
}

/**
 * 去掉 URL 中的用户信息、查询串与片段，仅保留 scheme/host/port/path 用于日志。
 *
 * 预签名地址、临时 token 等敏感参数一律不进入日志与失败数据。
 * 地址非法、OkHttp 无法解析时按文本处理，同样去掉这三部分。
 */
internal fun redactDownloadUrl(url: String): String {
    val parsed = url.toHttpUrlOrNull()
        ?: return USER_INFO_PATTERN.replace(url.substringBefore('?').substringBefore('#'), "$1")
    return parsed.newBuilder()
        .username("")
        .password("")
        .query(null)
        .fragment(null)
        .build()
        .toString()
}

/** 非法地址里的用户信息：协议之后、第一个 `@` 之前。 */
private val USER_INFO_PATTERN = Regex("""^([A-Za-z][A-Za-z0-9+.\-]*://)[^/@]*@""")

/**
 * 下载进度回调节流器。
 *
 * 首次回调与最终完成必定放行；其余按时间间隔合并，减少 WorkManager 数据库写入与通知刷新。
 *
 * @param intervalMillis 两次上报之间的最小间隔毫秒数。
 * @param nowMillis 单调时钟，测试可注入。
 */
internal class DuskDownloadProgressThrottle(
    private val intervalMillis: Long = PROGRESS_INTERVAL_MILLIS,
    private val nowMillis: () -> Long = { System.nanoTime() / NANOS_PER_MILLI },
) {
    private var lastReportedAt: Long? = null

    /** 判断本次进度是否需要上报。 */
    fun shouldReport(downloaded: Long, total: Long?): Boolean {
        val now = nowMillis()
        val first = lastReportedAt == null
        val completed = total != null && total > 0L && downloaded >= total
        if (!first && !completed && now - lastReportedAt!! < intervalMillis) return false
        lastReportedAt = now
        return true
    }

    private companion object {
        /** 最小上报间隔：200 毫秒。 */
        const val PROGRESS_INTERVAL_MILLIS: Long = 200L

        /** 纳秒到毫秒的换算。 */
        const val NANOS_PER_MILLI: Long = 1_000_000L
    }
}
