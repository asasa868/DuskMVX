/**
 * @projectName com.lzq.dusk.telemetry.jank
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:42
 * @version 2.6.0
 * @description: 调试构建的主线程与慢帧告警
 *
 * 每次只向主线程投递一个心跳，阻塞持续期间只告警一次，离开前台立即撤销。
 */
package com.lzq.dusk.telemetry.jank

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

internal class DebugAlerts(
    private val stallMillis: Long,
    private val frameMillis: Long,
    private val emit: (String, Map<String, String>) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private var executor: ScheduledExecutorService? = null
    private var sent: Long? = null
    private var warned = false
    private val heartbeat = Runnable { synchronized(this) { sent = null } }

    @Synchronized
    fun start() {
        if (stallMillis <= 0 || executor != null) return
        val worker = Executors.newSingleThreadScheduledExecutor()
        executor = worker
        worker.scheduleWithFixedDelay({
            val duration = synchronized(this) {
                if (executor !== worker) null else tick(SystemClock.uptimeMillis())
            }
            if (duration != null) alert("dusk.main.stall", duration, stallMillis)
        }, 0, (stallMillis / 4).coerceIn(10, 250), TimeUnit.MILLISECONDS)
    }

    internal fun tick(now: Long): Long? {
        val start = sent
        if (start == null) {
            sent = now
            warned = false
            main.post(heartbeat)
        } else if (!warned && now - start >= stallMillis) {
            warned = true
            return now - start
        }
        return null
    }

    fun frame(nanos: Long) {
        val duration = nanos / 1_000_000
        if (frameMillis > 0 && duration >= frameMillis) alert("dusk.frame.slow", duration, frameMillis)
    }

    private fun alert(name: String, duration: Long, threshold: Long) {
        emit(name, mapOf("durationMs" to duration.toString(), "thresholdMs" to threshold.toString()))
    }

    @Synchronized
    fun stop() {
        executor?.shutdownNow()
        executor = null
        main.removeCallbacks(heartbeat)
        sent = null
    }
}

/** 发布构建编译期关闭调试入口。 */
internal const val DEBUG_TOOLS = true
