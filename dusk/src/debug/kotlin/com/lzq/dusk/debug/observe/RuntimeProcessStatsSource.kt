/**
 * @projectName com.lzq.dusk.debug.observe
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 10:20
 * @version 2.11.0
 * @description 进程与应用数据卷数值快照
 *
 * 区分虚拟机堆、进程比例内存和数据卷容量，不扫描应用私有内容。
 */
package com.lzq.dusk.debug.observe

import android.os.Debug
import android.os.StatFs
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class RuntimeProcessStatsSource {
    suspend fun snapshot(dataDirectory: File): RuntimeProcessSnapshot = withContext(Dispatchers.IO) {
        val runtime = Runtime.getRuntime()
        val memory = runCatching { Debug.MemoryInfo().also(Debug::getMemoryInfo) }.getOrNull()
        val volume = runCatching { StatFs(dataDirectory.absolutePath) }.getOrNull()
        RuntimeProcessSnapshot(
            heapUsedBytes = (runtime.totalMemory() - runtime.freeMemory()).coerceAtLeast(0),
            heapTotalBytes = runtime.totalMemory(), heapMaxBytes = runtime.maxMemory(),
            totalPssBytes = memory?.totalPss?.toLong()?.times(1_024),
            javaPssBytes = memory?.dalvikPss?.toLong()?.times(1_024),
            nativePssBytes = memory?.nativePss?.toLong()?.times(1_024),
            volumeTotalBytes = volume?.totalBytes, volumeAvailableBytes = volume?.availableBytes,
            state = if (memory == null || volume == null) LoadState.PARTIAL else LoadState.AVAILABLE,
        )
    }
}
