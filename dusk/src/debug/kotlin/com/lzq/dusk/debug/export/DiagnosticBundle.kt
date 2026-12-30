/**
 * @projectName com.lzq.dusk.debug.export
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:08
 * @version 2.7.0
 * @description: 调试诊断归档
 *
 * 仅保留网络时序、日志级别和诊断视图，不读取业务窗口、正文或身份信息。
 */
package com.lzq.dusk.debug.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.widget.TextView
import androidx.core.graphics.createBitmap
import com.lzq.dusk.R
import com.lzq.dusk.core.plugin.builtin.DuskLogSink
import com.lzq.dusk.core.share.DuskShare
import com.lzq.dusk.debug.DuskDebug
import com.lzq.dusk.debug.i18n.localizedDebugResources
import com.lzq.dusk.debug.network.DuskNetworkRecord
import com.lzq.dusk.telemetry.jank.DebugPerformance
import java.io.File
import java.time.Instant
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** 注册到日志插件的可选出口，消息、标签和异常均不入队。 */
class DiagnosticBundle {
    companion object {
        /** 面板使用此实例，宿主可将其日志出口传给日志插件。 */
        val shared = DiagnosticBundle()
    }

    private val lines = ArrayDeque<String>()
    val sink = DuskLogSink { level, _, _, throwable ->
        if (DuskDebug.enabled) synchronized(lines) {
            if (lines.size == 256) lines.removeFirst()
            lines.addLast(Instant.now().toString() + " " + level.name + " 异常=" + (throwable != null))
        }
    }

    /** 将敏感页面替换为只含指标的视图截图，避免通过遮罩缺口泄漏内容。 */
    suspend fun export(context: Context, directory: File = DuskShare.cacheDirectory(context)): File {
        check(DuskDebug.enabled)
        val frame = DebugPerformance.state.value
        val summary = localizedDebugResources(context).getString(
            R.string.dusk_debug_text_diagnostic_summary,
            frame.fullyDrawnMillis?.toString() ?: "—",
            frame.jank,
            frame.frames,
        )
        val image = withContext(Dispatchers.Main.immediate) {
            val view = TextView(context).apply {
                setBackgroundColor(Color.WHITE)
                setTextColor(Color.BLACK)
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 32f)
                setPadding(24, 24, 24, 24)
                text = summary
                measure(View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
                layout(0, 0, measuredWidth, measuredHeight)
            }
            createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        }
        return withContext(Dispatchers.IO) {
            check(DuskDebug.enabled)
            check(directory.isDirectory || directory.mkdirs())
            val file = File(directory, "dusk-" + UUID.randomUUID() + ".zip")
            val log = synchronized(lines) { lines.joinToString("\n") }
            val har = archive(DuskDebug.records().value)
            ZipOutputStream(file.outputStream().buffered()).use { zip ->
                zip.putNextEntry(ZipEntry("network.har"))
                zip.write(har.toByteArray())
                zip.putNextEntry(ZipEntry("logs.txt"))
                zip.write((summary + "\n" + log).toByteArray())
                zip.putNextEntry(ZipEntry("screenshot.png"))
                check(image.compress(Bitmap.CompressFormat.PNG, 100, zip))
            }
            file
        }
    }

    internal fun archive(records: List<DuskNetworkRecord>): String {
        val entries = JSONArray()
        val methods = setOf("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
        records.forEach { record ->
            val method = record.method.takeIf { it in methods } ?: "OTHER"
            val duration = record.durationMillis.coerceAtLeast(0)
            val request = envelope().put("method", method).put("url", "https://redacted.invalid/")
                .put("queryString", JSONArray())
            val response = envelope().put("status", record.statusCode?.takeIf { it in 100..599 } ?: 0)
                .put("statusText", "").put("redirectURL", "")
                .put("content", JSONObject().put("size", 0).put("mimeType", "application/octet-stream"))
            entries.put(JSONObject().put("startedDateTime", Instant.ofEpochMilli(record.atMillis).toString())
                .put("time", duration).put("request", request).put("response", response).put("cache", JSONObject())
                .put("timings", JSONObject().put("send", 0).put("wait", duration).put("receive", 0)))
        }
        val creator = JSONObject().put("name", "DuskMVX").put("version", com.lzq.dusk.core.util.DuskVersion.CURRENT)
        return JSONObject().put("log", JSONObject().put("version", "1.2").put("creator", creator)
            .put("entries", entries)).toString()
    }

    private fun envelope() = JSONObject().put("httpVersion", "").put("cookies", JSONArray())
        .put("headers", JSONArray()).put("headersSize", -1).put("bodySize", -1)
}
