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

import com.lzq.dusk.core.di.DuskContainer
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
import java.util.ArrayDeque
import java.util.Collections
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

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

    private val lock = Any()
    private val nextId = AtomicLong(0)
    private val mutableRecords = MutableStateFlow<List<DuskNetworkRecord>>(emptyList())
    private val mutableEnabled = MutableStateFlow(false)
    private val mutableSession = MutableStateFlow(0L)
    private val recordPayloadBytes = ArrayDeque<Long>()
    private var estimatedPayloadBytes = 0L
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
            estimatedPayloadBytes = estimatedPayloadBytes,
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
        runCatching { featureFlags()?.override(key, value) }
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
        return runBlocking(Dispatchers.IO) {
            runCatching { DuskStorageRuntime.debugTables(name) }.getOrDefault(emptyList())
        }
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
        return runBlocking(Dispatchers.IO) {
            runCatching { DuskStorageRuntime.debugRows(name, table, bounded) }.getOrDefault(emptyList())
        }
    }

    /** 导出脱敏诊断文本。 */
    fun exportDiagnostics(): String {
        if (!effective) return "DuskMVX 调试未启用\n"
        val snapshot = DuskInitializationRuntime.snapshot()
        val bindings = diBindings()
        val flags = featureFlagOverrides()
        val records = mutableRecords.value
        return buildString {
            appendLine("DuskMVX 调试诊断")
            appendLine("导出时间：${timeText(System.currentTimeMillis())}")
            appendLine("调试启用：true")
            appendLine("抓包激活：$captureActive")
            appendLine()
            appendLine("[插件]")
            snapshot.plugins.values.sortedBy { it.id }.forEach { plugin ->
                appendLine("${plugin.id} | ${plugin.stage} | ${plugin.source} | ${plugin.state} | ${plugin.durationMs}ms")
            }
            appendLine()
            appendLine("[DI 绑定] 共 ${bindings.size} 条（不含实例值）")
            bindings.forEach { binding ->
                appendLine("${binding.type} | tag=${binding.tag ?: "-"} | ${binding.kind}")
            }
            appendLine()
            appendLine("[FeatureFlags 覆盖]")
            if (flags.isEmpty()) {
                appendLine("无")
            } else {
                flags.toSortedMap().forEach { (key, value) ->
                    appendLine("${maskName(key)} = ${maskValue(value)}")
                }
            }
            appendLine()
            appendLine("[网络抓包] 共 ${records.size} 条")
            records.forEach { record ->
                appendLine("#${record.id} ${record.method} ${maskUrl(record.url)}")
                appendLine("状态=${record.statusCode ?: "失败"} 耗时=${record.durationMillis}ms 时间=${timeText(record.atMillis)}")
                if (record.requestHeaders.isNotEmpty()) {
                    appendLine("请求头:")
                    record.requestHeaders.toSortedMap().forEach { (name, value) ->
                        appendLine("  ${maskName(name)}: ${maskHeaderValue(name, value)}")
                    }
                }
                if (record.responseHeaders.isNotEmpty()) {
                    appendLine("响应头:")
                    record.responseHeaders.toSortedMap().forEach { (name, value) ->
                        appendLine("  ${maskName(name)}: ${maskHeaderValue(name, value)}")
                    }
                }
                record.bodyPreview?.let { preview ->
                    appendLine("响应预览: ${maskBody(preview).take(2048)}")
                }
                appendLine()
            }
            appendLine("[本地数据]（只含名称、表名与计数，不含任何原始值）")
            val storeNames = dataStoreNames()
            appendLine("DataStore：${storeNames.size} 个")
            storeNames.forEach { name ->
                appendLine("- $name | 键数=${dataStoreEntryCount(name)}")
            }
            val databaseNames = roomDatabaseNames()
            appendLine("Room：${databaseNames.size} 个")
            databaseNames.forEach { name ->
                val tables = runCatching {
                    runBlocking(Dispatchers.IO) { DuskStorageRuntime.debugTables(name) }
                }.getOrDefault(emptyList())
                appendLine("- $name | 表数=${tables.size} | 表=${tables.joinToString(",")}")
            }
        }
    }

    /** 当前是否是需要打码的敏感键名。 */
    internal fun isSensitiveKey(name: String): Boolean = SENSITIVE_NAME.containsMatchIn(name)

    private fun dataStoreEntryCount(name: String): Int {
        val store = DuskStorageRuntime.dataStoreSnapshot()[name] ?: return 0
        return runCatching { runBlocking(Dispatchers.IO) { store.data.first().asMap().size } }.getOrDefault(0)
    }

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
        recordPayloadBytes.clear()
        estimatedPayloadBytes = 0L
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
            val payloadBytes = payloadBytes(record)
            val current = mutableRecords.value
            val retained = if (current.size == captureLimit) {
                estimatedPayloadBytes -= recordPayloadBytes.removeFirst()
                current.drop(1)
            } else {
                current
            }
            recordPayloadBytes.addLast(payloadBytes)
            estimatedPayloadBytes += payloadBytes
            mutableRecords.value = Collections.unmodifiableList(retained + record)
        }
    }

    // 仅计算保留的字符串载荷，不宣称包含对象头、集合与运行时堆开销。
    private fun payloadBytes(record: DuskNetworkRecord): Long {
        fun String.utf8Bytes(): Long = toByteArray(Charsets.UTF_8).size.toLong()
        var bytes = record.method.utf8Bytes() + record.url.utf8Bytes() +
            (record.bodyPreview?.utf8Bytes() ?: 0L)
        record.requestHeaders.forEach { (key, value) -> bytes += key.utf8Bytes() + value.utf8Bytes() }
        record.responseHeaders.forEach { (key, value) -> bytes += key.utf8Bytes() + value.utf8Bytes() }
        return bytes
    }

    private fun normalizeBaseUrl(url: String): String? {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return null
        val parsed = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return null
        if (parsed.host.isNullOrBlank()) return null
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }

    private fun timeText(atMillis: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT).format(Date(atMillis))

    private fun maskName(name: String): String = name

    private fun maskHeaderValue(name: String, value: String): String =
        if (SENSITIVE_NAME.containsMatchIn(name)) maskValue(value) else value

    private fun maskValue(value: String): String = "***（长度 ${value.length}）"

    private fun maskUrl(raw: String): String {
        val queryIndex = raw.indexOf('?')
        if (queryIndex < 0) return raw
        val base = raw.substring(0, queryIndex)
        val query = raw.substring(queryIndex + 1)
        val masked = query.split('&').joinToString("&") { pair ->
            val separator = pair.indexOf('=')
            if (separator <= 0) {
                pair
            } else {
                val name = pair.substring(0, separator)
                val value = pair.substring(separator + 1)
                if (SENSITIVE_NAME.containsMatchIn(name)) "$name=${maskValue(value)}" else pair
            }
        }
        return "$base?$masked"
    }

    private fun maskBody(body: String): String =
        BODY_SECRET.replace(body) { match -> "${match.groupValues[1]}\"***\"" }

    private val SENSITIVE_NAME = Regex("(?i)(authorization|cookie|set-cookie|token|secret|password)")

    private val BODY_SECRET = Regex(
        "(?i)(\"?(?:authorization|cookie|set-cookie|token|secret|password)\"?\\s*[:=]\\s*)\"[^\"]*\"",
    )
}

/** 抓包缓冲数值；载荷字节仅为字符串的编码估算。 */
internal data class NetworkCaptureBufferStatus(
    val count: Int,
    val capacity: Int,
    val estimatedPayloadBytes: Long,
    val captureActive: Boolean,
    val previewLimit: Int,
)

/** 已存在功能开关中心的有界副本，不触发远端刷新。 */
internal data class RuntimeFlagsSnapshot(
    val values: Map<String, String>,
    val overrideCount: Int,
    val lastRefreshAtMillis: Long?,
)
