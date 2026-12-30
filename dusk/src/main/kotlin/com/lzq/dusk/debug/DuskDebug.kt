/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 调试能力入口
 *
 * 所有能力只在 `Core.debug == true` 且未显式关闭时可用；Release 构建下
 * 本门面恒为关闭状态，不挂载拦截器、不缓冲抓包、不允许 Base URL 覆盖，
 * 本地数据枚举也一律返回空列表。
 */
package com.lzq.dusk.debug

import androidx.annotation.AnyThread
import androidx.annotation.WorkerThread
import com.lzq.dusk.core.plugin.DuskInitializationSnapshot
import com.lzq.dusk.debug.data.DuskDataStoreEntry
import com.lzq.dusk.debug.di.DuskDIBinding
import com.lzq.dusk.debug.network.DuskNetworkRecord
import com.lzq.dusk.debug.plugin.DebugRuntime
import kotlinx.coroutines.flow.StateFlow

/** 调试能力门面。 */
object DuskDebug {
    /** 当前是否启用调试能力。 */
    @get:AnyThread
    val enabled: Boolean
        get() = DebugRuntime.enabled

    /** 是否已挂载抓包拦截器；客户端在插件安装前已创建时为 false。 */
    @get:AnyThread
    val captureActive: Boolean
        get() = DebugRuntime.captureActive

    /** 最近抓包记录，严格受 `captureLimit` 限制。 */
    @AnyThread
    fun records(): StateFlow<List<DuskNetworkRecord>> = DebugRuntime.records()

    /** 清空抓包记录。 */
    @AnyThread
    fun clearRecords() = DebugRuntime.clearRecords()

    /** 返回初始化快照；未启用时为空。 */
    @AnyThread
    fun initializationSnapshot(): DuskInitializationSnapshot? = DebugRuntime.initializationSnapshot()

    /** 返回依赖绑定快照；未启用时为空列表，且永不包含实例值。 */
    @AnyThread
    fun diBindings(): List<DuskDIBinding> = DebugRuntime.diBindings()

    /** 写入或清除一个功能开关调试覆盖；未启用或宿主未登记开关中心时无动作。 */
    @AnyThread
    fun overrideFlag(key: String, value: String?) = DebugRuntime.overrideFlag(key, value)

    /** 运行期切换 Base URL；未启用或 network 插件未安装时返回 false。 */
    @AnyThread
    fun setBaseUrl(url: String): Boolean = DebugRuntime.setBaseUrl(url)

    /** 清除运行期 Base URL；原有覆盖不存在时返回 false。 */
    @AnyThread
    fun clearBaseUrl(): Boolean = DebugRuntime.clearBaseUrl()

    /** 已创建的 DataStore 名称；未启用时为空列表。 */
    @AnyThread
    fun dataStoreNames(): List<String> = DebugRuntime.dataStoreNames()

    /** 读取指定 DataStore 的全部键值；未启用时为空列表。 */
    suspend fun dataStoreEntries(name: String): List<DuskDataStoreEntry> = DebugRuntime.dataStoreEntries(name)

    /** 已登记的 Room 数据库名称；未启用时为空列表。 */
    @AnyThread
    fun roomDatabaseNames(): List<String> = DebugRuntime.roomDatabaseNames()

    /**
     * 指定数据库的业务表；未启用、数据库未登记或已关闭时为空列表。
     *
     * 同步读取已有数据库实例，不重开已关闭数据库；耗时读取建议在后台线程调用。
     */
    @WorkerThread
    fun roomTables(name: String): List<String> = DebugRuntime.roomTables(name)

    /**
     * 读取指定表的前 [limit] 行；上限 500，非正数按 100 处理。
     *
     * 同步读取已有数据库实例，BLOB 只返回字节数，超长文本截断；耗时读取建议在后台线程调用。
     */
    @WorkerThread
    fun roomRows(name: String, table: String, limit: Int = 100): List<Map<String, String?>> =
        DebugRuntime.roomRows(name, table, limit)

    /**
     * 为已登记数据库的表登记最近行排序列，仅在调试启用时保存在当前进程。
     *
     * 排序列必须来自真实表结构，顺序固定降序并以主键确定次序；不接收查询片段或路径。
     * 重置调试状态后登记失效，发布构建无动作。
     */
    @AnyThread
    fun registerRoomPreviewOrder(database: String, table: String, column: String) {
        if (com.lzq.dusk.telemetry.jank.DEBUG_TOOLS && DebugRuntime.enabled) {
            com.lzq.dusk.storage.plugin.RuntimeLocalData.registerOrder({ DebugRuntime.enabled }, database, table, column)
        }
    }

    /** 在后台线程同步导出脱敏诊断文本，可能读取已登记数据库的表，可交给系统分享。 */
    @WorkerThread
    fun exportDiagnostics(): String = DebugRuntime.exportDiagnostics()
}
