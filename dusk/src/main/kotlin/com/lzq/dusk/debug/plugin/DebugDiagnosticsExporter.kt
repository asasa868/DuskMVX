/**
 * @projectName com.lzq.dusk.debug.plugin
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 17:27"
 * @version 2.11.5
 * @description 调试诊断文本格式化
 *
 * 只根据门面传入的快照构造脱敏诊断文本，不在导出过程中读取实时运行状态。
 */
package com.lzq.dusk.debug.plugin

import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.plugin.DuskInitializationSnapshot
import com.lzq.dusk.debug.di.DuskDIBinding
import com.lzq.dusk.debug.network.DuskNetworkRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 诊断文本导出辅助，所有输入均来自调用时取得的快照。 */
internal object DebugDiagnosticsExporter {
    private const val MAX_EXPORT_BODY_CHARS = 2048

    /** 根据快照构造脱敏诊断文本。 */
    fun export(
        snapshot: DuskInitializationSnapshot,
        bindings: List<DuskDIBinding>,
        flags: Map<String, String>,
        records: List<DuskNetworkRecord>,
        captureActive: Boolean,
        dataStoreNames: List<String>,
        databaseTables: Map<String, List<String>>,
        exportedAtMillis: Long,
    ): String {
        fun message(key: String, vararg args: Any?): String = DuskErrorText.resolveKey(key, *args)
        return buildString {
            appendLine(message("dusk_text_debug_export_duskmvx_diagnostic_report"))
            appendLine(message("dusk_text_debug_export_exported", timeText(exportedAtMillis)))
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
            appendLine(message("dusk_text_debug_export_datastore_stores", dataStoreNames.size))
            dataStoreNames.forEach { name ->
                // 同步导出不读取磁盘；调用方改走异步本地数据读取时可获得真实计数。
                appendLine(
                    message(
                        "dusk_text_debug_export_keys",
                        name,
                        message("dusk_text_debug_export_not_ready"),
                    ),
                )
            }
            appendLine(message("dusk_text_debug_export_room_databases", databaseTables.size))
            databaseTables.forEach { (name, tables) ->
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

    private fun timeText(atMillis: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT).format(Date(atMillis))
}
