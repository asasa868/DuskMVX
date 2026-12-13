/**
 * @projectName com.example.dusk.consumer24
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 2.4 调试能力的外部消费示例
 *
 * 所有入口只在 Debug 构建可用；Release 下 `enabled` 恒为 false，
 * 抓包、本地数据与导出都返回空结果，导出永不含令牌、Cookie 与本地数据原值。
 */
package com.example.dusk.consumer24

import com.lzq.dusk.Dusk

/** 调试能力的消费示例。 */
object DebugSample {
    // region snippet:debug.usage
    /** 读取抓包、写入功能开关覆盖并切换运行期 Base URL。 */
    fun snapshot(): String {
        if (!Dusk.debug().enabled) return "调试能力未启用"
        val records = Dusk.debug().records().value
        Dusk.debug().overrideFlag("offline.reading", "true")
        Dusk.debug().setBaseUrl("https://staging.example.com/")
        return "抓包 " + records.size + " 条；导出 " + Dusk.debug().exportDiagnostics().length + " 字"
    }
    // endregion

    // region snippet:debug.local-data
    /** 本地数据面板的数据源：DataStore 名称、Room 表名与前 100 行。 */
    fun localDataSummary(): String {
        val stores = Dusk.debug().dataStoreNames()
        val databases = Dusk.debug().roomDatabaseNames()
        val tables = databases.flatMap { name -> Dusk.debug().roomTables(name) }
        val rows = databases.sumOf { name ->
            Dusk.debug().roomTables(name).sumOf { table -> Dusk.debug().roomRows(name, table).size }
        }
        return "DataStore " + stores.size + " 个；Room " + databases.size + " 个 / " + tables.size + " 张表 / " + rows + " 行"
    }
    // endregion
}
