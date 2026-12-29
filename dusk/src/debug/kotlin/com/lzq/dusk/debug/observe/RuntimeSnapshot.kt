/**
 * @projectName com.lzq.dusk.debug.observe
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 10:20
 * @version 2.11.0
 * @description 运行观测不可变快照
 *
 * 只保留有界值和分类，不持有平台对象或原始异常。未知数值与零明确区分。
 */
package com.lzq.dusk.debug.observe

import android.content.res.Resources
import com.lzq.dusk.R
import com.lzq.dusk.storage.plugin.RuntimeLocalDataSnapshot

internal enum class LoadState {
    AVAILABLE, DISABLED, NOT_INSTALLED, NOT_INITIALIZED, NOT_PROVIDED, UNSUPPORTED,
    LOADING, ERROR, PARTIAL,
}

internal enum class RuntimeSection { PERFORMANCE, CACHE, LOCAL_DATA, BACKGROUND }

internal data class RuntimeFailure(val classification: String, val retryable: Boolean)

internal data class RuntimePartition<T>(
    val state: LoadState = LoadState.NOT_INITIALIZED,
    val data: T? = null,
    val failure: RuntimeFailure? = null,
)

internal data class RuntimeCacheStat(
    val category: String,
    val state: LoadState,
    val count: Long? = null,
    val bytes: Long? = null,
    val estimated: Boolean = false,
    val partial: Boolean = false,
    val limitBytes: Long? = null,
)

internal data class RuntimeProcessSnapshot(
    val heapUsedBytes: Long?,
    val heapTotalBytes: Long?,
    val heapMaxBytes: Long?,
    val totalPssBytes: Long?,
    val javaPssBytes: Long?,
    val nativePssBytes: Long?,
    val volumeTotalBytes: Long?,
    val volumeAvailableBytes: Long?,
    val state: LoadState = LoadState.AVAILABLE,
)

internal data class RuntimePluginSnapshot(
    val id: String, val state: String, val stage: String, val durationMillis: Long,
)

internal data class RuntimeBackgroundSnapshot(
    val plugins: List<RuntimePluginSnapshot>,
    val workState: LoadState = LoadState.NOT_PROVIDED,
    val coroutineState: LoadState = LoadState.NOT_PROVIDED,
    val telemetryInstalled: Boolean,
    val telemetryEnabled: Boolean,
    val consent: Boolean,
    val sinkCount: Int,
    val monitoring: Boolean,
    val telemetryBufferState: LoadState = LoadState.NOT_PROVIDED,
    val flagState: LoadState,
    val flags: Map<String, String>,
    val flagOverrideCount: Int?,
    val flagRefreshedAtMillis: Long?,
    val captureActive: Boolean,
    val captureCount: Int,
    val captureCapacity: Int,
    val process: RuntimeProcessSnapshot,
)

internal data class RuntimeSnapshot(
    val asOfElapsedMillis: Long = 0,
    val performance: RuntimePartition<PerformanceWindowSnapshot> = RuntimePartition(),
    val cache: RuntimePartition<List<RuntimeCacheStat>> = RuntimePartition(),
    val localData: RuntimePartition<RuntimeLocalDataSnapshot> = RuntimePartition(),
    val background: RuntimePartition<RuntimeBackgroundSnapshot> = RuntimePartition(),
)

internal fun RuntimeSection.stateIn(snapshot: RuntimeSnapshot): LoadState = when (this) {
    RuntimeSection.PERFORMANCE -> snapshot.performance.state
    RuntimeSection.CACHE -> snapshot.cache.state
    RuntimeSection.LOCAL_DATA -> snapshot.localData.state
    RuntimeSection.BACKGROUND -> snapshot.background.state
}

internal fun LoadState.labelRes(): Int = when (this) {
    LoadState.AVAILABLE -> R.string.dusk_debug_text_state_available
    LoadState.DISABLED -> R.string.dusk_debug_text_state_disabled
    LoadState.NOT_INSTALLED -> R.string.dusk_debug_text_state_not_installed
    LoadState.NOT_INITIALIZED -> R.string.dusk_debug_text_state_not_initialized
    LoadState.NOT_PROVIDED -> R.string.dusk_debug_text_state_not_provided
    LoadState.UNSUPPORTED -> R.string.dusk_debug_text_state_unsupported
    LoadState.LOADING -> R.string.dusk_debug_text_state_loading
    LoadState.ERROR -> R.string.dusk_debug_text_state_error_retryable
    LoadState.PARTIAL -> R.string.dusk_debug_text_state_partial
}

internal fun LoadState.label(resources: Resources): String = resources.getString(labelRes())

internal fun runtimeValue(value: String?, reveal: Boolean): String =
    if (reveal) value?.take(256) ?: "NULL" else "••••"
