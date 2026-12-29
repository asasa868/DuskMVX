/**
 * @projectName com.lzq.dusk.debug.observe
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 10:30
 * @version 2.11.0
 * @description 当前可见分区的结构化快照加载
 *
 * 不启动常驻任务，同一时刻只允许一次刷新，失败仅更新目标分区。
 */
package com.lzq.dusk.debug.observe

import android.content.Context
import android.os.SystemClock
import com.lzq.dusk.R
import com.lzq.dusk.core.share.DuskShare
import com.lzq.dusk.debug.DuskDebug
import com.lzq.dusk.debug.i18n.localizedDebugResources
import com.lzq.dusk.debug.plugin.DebugRuntime
import com.lzq.dusk.network.http.DuskNetworkRuntime
import com.lzq.dusk.storage.plugin.RuntimeLocalData
import com.lzq.dusk.storage.plugin.RuntimeLocalDataSnapshot
import com.lzq.dusk.telemetry.plugin.TelemetryRuntime
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

internal data class RuntimeDataSources(
    val performance: (() -> PerformanceWindowSnapshot)? = null,
    val cache: (suspend () -> List<RuntimeCacheStat>)? = null,
    val localData: (suspend () -> RuntimeLocalDataSnapshot)? = null,
    val background: (suspend () -> RuntimeBackgroundSnapshot)? = null,
)

internal class RuntimeSnapshotLoader(context: Context, private val sources: RuntimeDataSources = RuntimeDataSources()) {
    private val host = context.applicationContext ?: context
    private val mutableState = MutableStateFlow(RuntimeSnapshot())
    val state = mutableState.asStateFlow()
    private val gate = Mutex()
    private var performanceSource: RuntimePerformanceSource? = null
    private val fileSource = RuntimeFileStatsSource()
    private val processSource = RuntimeProcessStatsSource()
    private var generation = 0L

    suspend fun refresh(section: RuntimeSection): Boolean {
        if (!DuskDebug.enabled || !gate.tryLock()) return false
        val currentGeneration = generation
        try {
            val old = mutableState.value
            val next = when (section) {
                RuntimeSection.PERFORMANCE -> {
                    val sample = sources.performance?.invoke() ?: run {
                        val source = performanceSource ?: RuntimePerformanceSource().also { performanceSource = it }
                        source.snapshot()
                    }
                    val status = when {
                        !sample.available -> LoadState.NOT_INSTALLED
                        !sample.consented || !sample.active -> LoadState.DISABLED
                        else -> LoadState.AVAILABLE
                    }
                    old.copy(performance = RuntimePartition(status, sample))
                }
                RuntimeSection.CACHE -> {
                    val cache = if (sources.cache != null) withTimeout(2_000) { sources.cache.invoke() } else loadCaches()
                    old.copy(cache = RuntimePartition(
                        if (cache.any { it.partial || it.state == LoadState.ERROR }) LoadState.PARTIAL else LoadState.AVAILABLE, cache))
                }
                RuntimeSection.LOCAL_DATA -> {
                    val local = sources.localData?.invoke() ?: RuntimeLocalData.load { DebugRuntime.enabled }
                    old.copy(localData = RuntimePartition(LoadState.valueOf(local.state.name), local))
                }
                RuntimeSection.BACKGROUND -> old.copy(background = RuntimePartition(LoadState.AVAILABLE, sources.background?.invoke() ?: loadBackground()))
            }
            currentCoroutineContext().ensureActive()
            if (currentGeneration == generation && DuskDebug.enabled) publish(next)
            return true
        } catch (timeout: kotlinx.coroutines.TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (currentGeneration == generation) fail(section, "TIMEOUT")
            return false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (currentGeneration == generation) fail(section, "READ_FAILED")
            return false
        } finally {
            gate.unlock()
        }
    }

    suspend fun refreshProcess() {
        if (!DuskDebug.enabled || !gate.tryLock()) return
        val currentGeneration = generation
        try {
            val old = mutableState.value
            val background = old.background.data ?: return
            val process = processSource.snapshot(host.filesDir)
            if (currentGeneration == generation && DuskDebug.enabled) {
                publish(old.copy(background = old.background.copy(data = background.copy(process = process))))
            }
        } finally {
            gate.unlock()
        }
    }

    fun stopPerformance() {
        performanceSource?.close()
        performanceSource = null
    }

    fun clearPerformance() {
        stopPerformance()
        publish(mutableState.value.copy(performance = RuntimePartition(LoadState.DISABLED)))
    }

    fun clear() {
        generation++
        stopPerformance()
        mutableState.value = RuntimeSnapshot()
    }

    private fun publish(next: RuntimeSnapshot) {
        if (next.copy(asOfElapsedMillis = 0) != mutableState.value.copy(asOfElapsedMillis = 0)) {
            mutableState.value = next.copy(asOfElapsedMillis = SystemClock.elapsedRealtime())
        }
    }

    private fun fail(section: RuntimeSection, classification: String) {
        val failure = RuntimeFailure(classification, true)
        val old = mutableState.value
        val next = when (section) {
            RuntimeSection.PERFORMANCE -> old.copy(performance = old.performance.copy(state = LoadState.ERROR, failure = failure))
            RuntimeSection.CACHE -> old.copy(cache = old.cache.copy(state = LoadState.ERROR, failure = failure))
            RuntimeSection.LOCAL_DATA -> old.copy(localData = old.localData.copy(state = LoadState.ERROR, failure = failure))
            RuntimeSection.BACKGROUND -> old.copy(background = old.background.copy(state = LoadState.ERROR, failure = failure))
        }
        publish(next)
    }

    private suspend fun loadCaches(): List<RuntimeCacheStat> = withContext(Dispatchers.IO) {
        val resources = localizedDebugResources(host)
        val buffer = DebugRuntime.bufferStatus()
        val cacheRoot = host.cacheDir.canonicalFile
        val filesRoot = host.filesDir.canonicalFile
        val progress = mutableListOf<RuntimeCacheStat>()
        try {
            withTimeout(2_000) {
                val network = DuskNetworkRuntime.debugSnapshotIfCreated()
                progress.apply {
                    add(
                        RuntimeCacheStat(
                            resources.getString(R.string.dusk_debug_text_cache_category_image_host_unavailable),
                            LoadState.NOT_PROVIDED,
                        ),
                    )
                    add(
                        RuntimeCacheStat(
                            resources.getString(R.string.dusk_debug_text_cache_category_network_disk),
                            when {
                                !network.created -> LoadState.NOT_INITIALIZED
                                network.cacheConfigured != true -> LoadState.NOT_PROVIDED
                                network.cacheError != null -> LoadState.ERROR
                                else -> LoadState.AVAILABLE
                            },
                            bytes = network.cacheBytes,
                            limitBytes = network.cacheMaxBytes,
                        ),
                    )
                    add(
                        RuntimeCacheStat(
                            resources.getString(R.string.dusk_debug_text_cache_category_capture_memory_estimate),
                            LoadState.AVAILABLE,
                            buffer.count.toLong(),
                            buffer.estimatedPayloadBytes,
                            estimated = true,
                        ),
                    )
                    add(
                        fileSource.scan(
                            File(cacheRoot, "dusk-images"),
                            resources.getString(R.string.dusk_debug_text_cache_category_image_temp_files),
                        ),
                    )
                    add(
                        fileSource.scan(
                            File(cacheRoot, DuskShare.cacheDirectory(host).name),
                            resources.getString(R.string.dusk_debug_text_cache_category_diagnostic_bundles),
                        ) { RuntimeFileStatsSource.diagnosticName.matches(it) },
                    )
                    add(
                        fileSource.scan(
                            File(cacheRoot, DuskShare.cacheDirectory(host).name),
                            resources.getString(R.string.dusk_debug_text_cache_category_other_share_temp_files),
                        ) { !RuntimeFileStatsSource.diagnosticName.matches(it) },
                    )
                    add(
                        fileSource.scan(
                            File(cacheRoot, "dusk-work/downloads"),
                            resources.getString(R.string.dusk_debug_text_cache_category_download_temp_files),
                        ) { it.endsWith(".part") },
                    )
                    add(
                        fileSource.scan(
                            File(filesRoot, DuskShare.filesDirectory(host).name),
                            resources.getString(R.string.dusk_debug_text_cache_category_persistent_shared_files),
                        ),
                    )
                }
            }
        } catch (timeout: kotlinx.coroutines.TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            progress.add(
                RuntimeCacheStat(
                    resources.getString(R.string.dusk_debug_text_cache_category_incomplete_directory_scan),
                    LoadState.PARTIAL,
                    partial = true,
                ),
            )
        }
        progress.toList()
    }

    private suspend fun loadBackground(): RuntimeBackgroundSnapshot {
        val telemetry = TelemetryRuntime.state().debugStatus()
        val flags = DebugRuntime.runtimeFlags()
        val capture = DebugRuntime.bufferStatus()
        return RuntimeBackgroundSnapshot(
            plugins = DuskDebug.initializationSnapshot()?.plugins?.values.orEmpty().take(200).map {
                RuntimePluginSnapshot(it.id.take(128), it.state.name, it.stage.name, it.durationMs)
            },
            telemetryInstalled = telemetry.installed, telemetryEnabled = telemetry.enabled,
            consent = telemetry.consent, sinkCount = telemetry.sinkCount, monitoring = telemetry.monitorActive,
            flagState = if (flags == null) LoadState.NOT_PROVIDED else LoadState.AVAILABLE,
            flags = flags?.values.orEmpty().toMap(), flagOverrideCount = flags?.overrideCount,
            flagRefreshedAtMillis = flags?.lastRefreshAtMillis, captureActive = capture.captureActive,
            captureCount = capture.count, captureCapacity = capture.capacity,
            process = processSource.snapshot(host.filesDir),
        )
    }
}
