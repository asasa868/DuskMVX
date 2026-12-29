/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 调试能力运行时
 *
 * 只有在 `Core.debug == true` 且配置未显式关闭时才登记网络钩子、缓冲抓包并允许
 * Base URL 覆盖；Release 构建下所有入口保持关闭。导出诊断统一脱敏。
 */
package com.lzq.dusk.debug.plugin

import com.lzq.dusk.core.plugin.DuskCapabilityResetRegistry
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.plugin.DuskInitializationRuntime
import com.lzq.dusk.core.plugin.DuskInitializationSnapshot
import com.lzq.dusk.core.state.FeatureFlags
import com.lzq.dusk.debug.data.DuskDataStoreEntry
import com.lzq.dusk.debug.di.DuskDIBinding
import com.lzq.dusk.debug.network.DuskNetworkRecord
import com.lzq.dusk.network.http.DuskNetworkDebugEvent
import com.lzq.dusk.network.http.DuskNetworkDebugHooks
import com.lzq.dusk.network.http.DuskNetworkDebugObserver
import com.lzq.dusk.network.http.DuskNetworkDebugPhase
import com.lzq.dusk.network.http.DuskNetworkRuntime
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** 调试运行时，仅包内与测试可见。 */
internal object DebugRuntime {
    private const val MAX_CAPTURE_LIMIT = 10_000
    private const val MAX_PREVIEW_BYTES = 64 * 1024
    private const val DEFAULT_CAPTURE_LIMIT = 200
    private const val DEFAULT_PREVIEW_BYTES = 1024
    private const val DEFAULT_ROW_LIMIT = 100
    private const val MAX_ROW_LIMIT = 500
    private const val MAX_FLAG_ENTRIES = 200
    private const val MAX_FLAG_KEY_LENGTH = 128
    private const val MAX_FLAG_VALUE_LENGTH = 512
    private const val MAX_CAPTURE_PAYLOAD_BYTES = 8L * 1024 * 1024
    private const val MAX_EXPORT_BODY_CHARS = 2048

    private val lock = Any()
    private val nextId = AtomicLong(0)
    private val mutableRecords = MutableStateFlow<List<DuskNetworkRecord>>(emptyList())
    private val mutableEnabled = MutableStateFlow(false)
    private val mutableSession = MutableStateFlow(0L)
    private val captureBuffer = CaptureBuffer()
    private var generation = 0L
    private var previewLimit = DEFAULT_PREVIEW_BYTES

    @Volatile
    private var container: DuskContainer? = null

    @Volatile
    private var effective: Boolean = false

    @Volatile
    private var captureLimit: Int = DEFAULT_CAPTURE_LIMIT

    private var observer: DuskNetworkDebugObserver? = null

    /** 当前是否启用调试能力。 */
    val enabled: Boolean
        get() = effective

    /** 生效状态变化供界面取消采集与恢复遮罩，不增加轮询。 */
    internal val enabledState: StateFlow<Boolean> = mutableEnabled.asStateFlow()
    internal val sessionVersion: StateFlow<Long> = mutableSession.asStateFlow()

    /** 是否已在首次网络请求前挂载抓包拦截器。 */
    val captureActive: Boolean
        get() = synchronized(lock) { captureActiveLocked() }

    /** 抓包记录流。 */
    fun records(): StateFlow<List<DuskNetworkRecord>> = mutableRecords.asStateFlow()

    /** 清空抓包记录。 */
    fun clearRecords() {
        synchronized(lock) { clearRecordsLocked() }
    }

    /** 返回增量维护的缓冲数值，不扫描或序列化抓包内容。 */
    internal fun bufferStatus(): NetworkCaptureBufferStatus = synchronized(lock) {
        NetworkCaptureBufferStatus(
            count = mutableRecords.value.size,
            capacity = captureLimit,
            estimatedPayloadBytes = captureBuffer.estimatedPayloadBytes,
            payloadBudgetBytes = MAX_CAPTURE_PAYLOAD_BYTES,
            captureActive = captureActiveLocked(),
            previewLimit = previewLimit,
        )
    }

    /** 仅读取容器内已存在的开关中心，不解析依赖或拉取远端。 */
    internal fun runtimeFlags(): RuntimeFlagsSnapshot? = synchronized(lock) {
        if (!effective) return@synchronized null
        val flags = container?.featureFlags ?: return@synchronized null
        val values = flags.values.value.entries.asSequence().take(MAX_FLAG_ENTRIES).associate {
            it.key.take(MAX_FLAG_KEY_LENGTH) to it.value.take(MAX_FLAG_VALUE_LENGTH)
        }
        RuntimeFlagsSnapshot(
            values = Collections.unmodifiableMap(values),
            overrideCount = flags.overrideSnapshot().size,
            lastRefreshAtMillis = flags.lastRefreshAtMillis(),
        )
    }

    /** 按生效判定安装调试能力。 */
    fun install(container: DuskContainer, config: DebugConfig) {
        if (!com.lzq.dusk.telemetry.jank.DEBUG_TOOLS) return
        synchronized(lock) {
            resetInternal()
            if (!container.isDebug || config.enabled == false) return
            this.container = container
            DuskCapabilityResetRegistry.register(this, ::reset)
            effective = true
            captureLimit = config.captureLimit.coerceIn(1, MAX_CAPTURE_LIMIT)
            previewLimit = config.captureBodyPreviewBytes.coerceIn(1, MAX_PREVIEW_BYTES)
            DuskNetworkDebugHooks.bodyPreviewBytes = previewLimit
            com.lzq.dusk.telemetry.jank.debugSample(enabled = true)
            // 每代独立保存观察者，旧请求即使完成也不能写回新缓冲。
            val installedGeneration = generation
            observer = DuskNetworkDebugObserver { event -> record(event, installedGeneration) }
            val canCapture = DuskNetworkRuntime.isInstalled && DuskNetworkRuntime.clientInitializations == 0
            if (canCapture) DuskNetworkDebugHooks.observer = observer
            mutableEnabled.value = true
        }
    }

    /** 回滚并清空全部调试状态。 */
    fun reset() {
        synchronized(lock) { resetInternal() }
    }

    /** 返回初始化快照；未启用时为空。 */
    fun initializationSnapshot(): DuskInitializationSnapshot? = when {
        !effective -> null
        else -> DuskInitializationRuntime.snapshot()
    }

    /** 返回依赖绑定快照；未启用时为空列表。 */
    fun diBindings(): List<DuskDIBinding> = when {
        !effective -> emptyList()
        else -> container?.di?.bindingSnapshot().orEmpty().map { info ->
            DuskDIBinding(type = info.type, tag = info.tag, kind = info.kind)
        }
    }

    /** 写入或清除一个功能开关调试覆盖。 */
    fun overrideFlag(key: String, value: String?) {
        if (!effective || key.isBlank()) return
        val _ = runCatching { featureFlags()?.override(key, value) }
    }

    /** 当前功能开关调试覆盖。 */
    fun featureFlagOverrides(): Map<String, String> = when {
        !effective -> emptyMap()
        else -> featureFlags()?.overrideSnapshot().orEmpty()
    }

    /** 设置运行期 Base URL；未启用或 network 插件未安装时返回 false。 */
    fun setBaseUrl(url: String): Boolean = synchronized(lock) {
        if (!effective || !DuskNetworkRuntime.isInstalled) return@synchronized false
        val normalized = normalizeBaseUrl(url) ?: return@synchronized false
        // 覆盖只改写与主 baseUrl 同主机的请求；主地址缺失或非法时覆盖不会生效，直接拒绝。
        normalizeBaseUrl(DuskNetworkRuntime.primaryBaseUrl().orEmpty()) ?: return@synchronized false
        DuskNetworkDebugHooks.baseUrlOverride = normalized
        true
    }

    /** 清除运行期 Base URL；没有覆盖或未启用时返回 false。 */
    fun clearBaseUrl(): Boolean = synchronized(lock) {
        if (!effective) return@synchronized false
        val existed = DuskNetworkDebugHooks.baseUrlOverride != null
        DuskNetworkDebugHooks.baseUrlOverride = null
        existed
    }

    /** 已创建的 DataStore 名称；未启用时为空。 */
    fun dataStoreNames(): List<String> = when {
        !effective -> emptyList()
        else -> DuskStorageRuntime.dataStoreSnapshot().keys.toList()
    }

    /** 读取指定 DataStore 的全部键值；未启用或名称不存在时为空。 */
    suspend fun dataStoreEntries(name: String): List<DuskDataStoreEntry> {
        if (!effective) return emptyList()
        val store = DuskStorageRuntime.dataStoreSnapshot()[name] ?: return emptyList()
        return withContext(Dispatchers.IO) {
            store.data.first().asMap()
                .map { (key, value) ->
                    DuskDataStoreEntry(
                        key = key.name,
                        value = dataStoreText(value),
                        type = dataStoreType(value),
                    )
                }
                .sortedBy { it.key }
        }
    }

    /** 已登记的 Room 数据库名称；未启用时为空。 */
    fun roomDatabaseNames(): List<String> = when {
        !effective -> emptyList()
        else -> DuskStorageRuntime.databaseSnapshot().keys.toList()
    }

    /** 指定数据库的业务表；未启用或数据库未登记时为空。 */
    fun roomTables(name: String): List<String> {
        if (!effective) return emptyList()
        return runCatching { DuskStorageRuntime.debugTables(name) }.getOrDefault(emptyList())
    }

    /**
     * 读取指定表的前 [limit] 行。
     *
     * BLOB 只显示字节数，NULL 显示为 `null`；表名必须来自 sqlite_master 枚举结果，
     * 避免把外部输入直接拼进 SQL。
     */
    fun roomRows(name: String, table: String, limit: Int = DEFAULT_ROW_LIMIT): List<Map<String, String?>> {
        if (!effective) return emptyList()
        val bounded = when {
            limit <= 0 -> DEFAULT_ROW_LIMIT
            else -> limit.coerceAtMost(MAX_ROW_LIMIT)
        }
        return runCatching { DuskStorageRuntime.debugRows(name, table, bounded) }.getOrDefault(emptyList())
    }

    /** 导出脱敏诊断文本。 */
    fun exportDiagnostics(): String {
        fun message(key: String, vararg args: Any?): String = DuskErrorText.resolveKey(key, *args)
        if (!effective) return message("dusk_text_debug_export_duskmvx_debugging_disabled_n")
        val snapshot = DuskInitializationRuntime.snapshot()
        val bindings = diBindings()
        val flags = featureFlagOverrides()
        val records = mutableRecords.value
        return buildString {
            appendLine(message("dusk_text_debug_export_duskmvx_diagnostic_report"))
            appendLine(message("dusk_text_debug_export_exported", timeText(System.currentTimeMillis())))
            appendLine(message("dusk_text_debug_export_debugging_enabled_yes"))
            appendLine(message("dusk_text_debug_export_capture_active", captureActive))
            appendLine()
            appendLine(message("dusk_text_debug_export_plugins"))
            snapshot.plugins.values.sortedBy { it.id }.forEach { plugin ->
                appendLine("${plugin.id} | ${plugin.stage} | ${plugin.source} | ${plugin.state} | ${plugin.durationMs}ms")
            }
            appendLine()
            appendLine(message("dusk_text_debug_export_di_bindings", bindings.size))
            bindings.forEach { binding ->
                appendLine("${binding.type} | tag=${binding.tag ?: "-"} | ${binding.kind}")
            }
            appendLine()
            appendLine(message("dusk_text_debug_export_featureflags_overrides"))
            if (flags.isEmpty()) {
                appendLine(message("dusk_text_debug_export_none"))
            } else {
                flags.toSortedMap().forEach { (key, value) ->
                    appendLine("${DiagnosticsRedactor.maskName(key)} = ${DiagnosticsRedactor.maskValue(value)}")
                }
            }
            appendLine()
            appendLine(message("dusk_text_debug_export_network_capture_records", records.size))
            records.forEach { record ->
                appendLine("#${record.id} ${record.method} ${DiagnosticsRedactor.maskUrl(record.url)}")
                appendLine(
                    message(
                        "dusk_text_debug_export_status_duration_ms_time",
                        record.statusCode ?: message("dusk_text_debug_export_failed"),
                        record.durationMillis,
                        timeText(record.atMillis),
                    ),
                )
                if (record.requestHeaders.isNotEmpty()) {
                    appendLine(message("dusk_text_debug_export_request_headers"))
                    record.requestHeaders.toSortedMap().forEach { (name, value) ->
                        appendLine("  ${DiagnosticsRedactor.maskName(name)}: ${DiagnosticsRedactor.maskHeaderValue(name, value)}")
                    }
                }
                if (record.responseHeaders.isNotEmpty()) {
                    appendLine(message("dusk_text_debug_export_response_headers"))
                    record.responseHeaders.toSortedMap().forEach { (name, value) ->
                        appendLine("  ${DiagnosticsRedactor.maskName(name)}: ${DiagnosticsRedactor.maskHeaderValue(name, value)}")
                    }
                }
                record.bodyPreview?.let { preview ->
                    appendLine(
                        message(
                            "dusk_text_debug_export_response_preview",
                            DiagnosticsRedactor.maskBody(preview).take(MAX_EXPORT_BODY_CHARS),
                        ),
                    )
                }
                appendLine()
            }
            appendLine(message("dusk_text_debug_export_local_data_names_table_names_counts_only"))
            val storeNames = dataStoreNames()
            appendLine(message("dusk_text_debug_export_datastore_stores", storeNames.size))
            storeNames.forEach { name ->
                // 同步导出不读取磁盘；调用方改走异步本地数据读取时可获得真实计数。
                appendLine(
                    message(
                        "dusk_text_debug_export_keys",
                        name,
                        message("dusk_text_debug_export_not_ready"),
                    ),
                )
            }
            val databaseNames = roomDatabaseNames()
            appendLine(message("dusk_text_debug_export_room_databases", databaseNames.size))
            databaseNames.forEach { name ->
                val tables = runCatching { DuskStorageRuntime.debugTables(name) }.getOrDefault(emptyList())
                appendLine(
                    message(
                        "dusk_text_debug_export_tables_names",
                        name,
                        tables.size,
                        tables.joinToString(","),
                    ),
                )
            }
        }
    }

    /** 当前是否是需要打码的敏感键名。 */
    internal fun isSensitiveKey(name: String): Boolean = DiagnosticsRedactor.isSensitiveKey(name)

    private fun dataStoreText(value: Any): String = when (value) {
        is Set<*> -> value.joinToString(",")
        else -> value.toString()
    }

    private fun dataStoreType(value: Any): String = when (value) {
        is Boolean -> "Boolean"
        is Int -> "Int"
        is Long -> "Long"
        is Float -> "Float"
        is Double -> "Double"
        is String -> "String"
        is Set<*> -> "Set"
        else -> value::class.simpleName ?: "Unknown"
    }


    private fun resetInternal() {
        DuskCapabilityResetRegistry.unregister(this)
        generation += 1
        mutableSession.value = generation
        effective = false
        container = null
        clearRecordsLocked()
        nextId.set(0)
        captureLimit = DEFAULT_CAPTURE_LIMIT
        previewLimit = DEFAULT_PREVIEW_BYTES
        val registeredObserver = DuskNetworkDebugHooks.observer
        if (registeredObserver == null || registeredObserver === observer) {
            DuskNetworkDebugHooks.reset()
        } else {
            DuskNetworkDebugHooks.baseUrlOverride = null
        }
        observer = null
        mutableEnabled.value = false
        if (com.lzq.dusk.telemetry.jank.DEBUG_TOOLS) com.lzq.dusk.storage.plugin.RuntimeLocalData.reset()
        if (com.lzq.dusk.telemetry.jank.DEBUG_TOOLS) com.lzq.dusk.telemetry.jank.debugSample(enabled = false)
    }

    private fun captureActiveLocked(): Boolean =
        effective && observer != null && DuskNetworkDebugHooks.observer === observer

    private fun clearRecordsLocked() {
        captureBuffer.clear()
        mutableRecords.value = emptyList()
    }

    private fun featureFlags(): FeatureFlags? =
        container?.featureFlags ?: container?.di?.findOrNull(FeatureFlags::class)

    private fun record(event: DuskNetworkDebugEvent, observedGeneration: Long) {
        if (event.phase == DuskNetworkDebugPhase.STARTED) return
        synchronized(lock) {
            if (!effective || observedGeneration != generation) return
            val record = DuskNetworkRecord(
                id = nextId.incrementAndGet(),
                method = event.method,
                url = event.url,
                statusCode = event.statusCode,
                durationMillis = event.durationMillis,
                requestHeaders = Collections.unmodifiableMap(LinkedHashMap(event.requestHeaders)),
                responseHeaders = Collections.unmodifiableMap(LinkedHashMap(event.responseHeaders)),
                bodyPreview = event.bodyPreview,
                atMillis = event.atMillis,
            )
            mutableRecords.value = captureBuffer.append(
                mutableRecords.value, record, captureLimit, MAX_CAPTURE_PAYLOAD_BYTES,
            )
        }
    }

    private fun normalizeBaseUrl(url: String): String? {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return null
        val parsed = trimmed.toHttpUrlOrNull() ?: return null
        if (parsed.host.isBlank()) return null
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return null
        if (parsed.query != null || parsed.fragment != null) return null
        val normalized = parsed.toString()
        return if (normalized.endsWith("/")) normalized else "$normalized/"
    }

    private fun timeText(atMillis: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT).format(Date(atMillis))


}

/** 抓包缓冲数值；载荷字节仅为字符串的编码估算。 */
internal data class NetworkCaptureBufferStatus(
    val count: Int,
    val capacity: Int,
    val estimatedPayloadBytes: Long,
    val payloadBudgetBytes: Long,
    val captureActive: Boolean,
    val previewLimit: Int,
)

/** 已存在功能开关中心的有界副本，不触发远端刷新。 */
internal data class RuntimeFlagsSnapshot(
    val values: Map<String, String>,
    val overrideCount: Int,
    val lastRefreshAtMillis: Long?,
)
