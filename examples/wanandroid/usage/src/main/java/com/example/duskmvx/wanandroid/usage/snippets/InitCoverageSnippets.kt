/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 14:00
 * @version 1.7.0
 * @description: 初始化配置与快照覆盖示例
 *
 * 覆盖 Dawn 初始化配置、插件键与初始化快照各字段的公开成员。
 */
package com.example.duskmvx.wanandroid.usage.snippets

import com.lzq.dawn.Core
import com.lzq.dawn.CoreConfiguration
import com.lzq.dawn.DawnConfiguration
import com.lzq.dawn.DawnInitializationResult
import com.lzq.dawn.DawnInitializationSnapshot
import com.lzq.dawn.DawnInitializationSource
import com.lzq.dawn.DawnPluginKey
import com.lzq.dawn.DawnProcessRole
import com.lzq.dawn.Logging
import com.lzq.dawn.LoggingConfiguration

/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 14:20
 * @version 1.7.0
 * @description: 初始化配置、冻结结果与脱敏快照的完整公开入口片段
 *
 * 覆盖宿主装配初始化时必须触达的公开成员：两种插件配置、构建器安装、
 * 结果与来源枚举、进程角色以及快照的全部只读字段。
 */

// region snippet:coverage.init
/** 构造核心与日志配置，冻结为不可变组合并读取全部插件键。 */
fun initConfigurationSurface(): DawnConfiguration {
    val core = CoreConfiguration(debug = true)
    check(core.debug)

    val logging = LoggingConfiguration(enabled = true)
    check(logging.enabled)

    val configuration = DawnConfiguration.Builder()
        .install(Core) { debug = true }
        .install(Logging) { enabled = true }
        .build()
    check(configuration.core.debug)
    check(configuration.logging?.enabled == true)
    check(configuration.pluginKeys == setOf(DawnPluginKey.CORE, DawnPluginKey.LOGGING))
    return configuration
}

/** 读取脱敏快照的全部字段，并清点结果、来源与进程角色的公开取值。 */
fun initSnapshotSurface(): DawnInitializationSnapshot {
    val snapshot = DawnInitializationSnapshot(
        bound = true,
        source = DawnInitializationSource.EXPLICIT,
        committedConfiguration = initConfigurationSurface(),
        debugEnabled = true,
        currentLogEnabled = null,
        lifecycleRegistered = true,
        processRole = DawnProcessRole.MAIN,
        lastResult = DawnInitializationResult.APPLIED,
        initializationInProgress = false,
        rollbackFailed = false,
    )
    check(snapshot.bound)
    check(snapshot.committedConfiguration != null)
    check(snapshot.debugEnabled)
    check(snapshot.currentLogEnabled == null)
    check(snapshot.lifecycleRegistered == true)
    check(snapshot.processRole == DawnProcessRole.MAIN)
    check(snapshot.lastResult == DawnInitializationResult.APPLIED)
    check(!snapshot.initializationInProgress)
    check(!snapshot.rollbackFailed)
    check(snapshot.source == DawnInitializationSource.EXPLICIT)

    val results = setOf(
        DawnInitializationResult.APPLIED,
        DawnInitializationResult.ALREADY_APPLIED,
        DawnInitializationResult.CONFIGURATION_CONFLICT,
        DawnInitializationResult.HOST_CONFLICT,
        DawnInitializationResult.IN_PROGRESS,
        DawnInitializationResult.INITIALIZATION_FAILED,
        DawnInitializationResult.ROLLBACK_FAILED,
    )
    check(results.size == DawnInitializationResult.values().size)

    val sources = setOf(
        DawnInitializationSource.NONE,
        DawnInitializationSource.AUTOMATIC,
        DawnInitializationSource.LEGACY,
        DawnInitializationSource.EXPLICIT,
    )
    check(sources.size == DawnInitializationSource.values().size)

    val roles = setOf(DawnProcessRole.UNKNOWN, DawnProcessRole.MAIN, DawnProcessRole.SECONDARY)
    check(roles.size == DawnProcessRole.values().size)

    val keys = setOf(DawnPluginKey.CORE, DawnPluginKey.LOGGING)
    check(keys.size == DawnPluginKey.values().size)
    return snapshot
}
// endregion snippet:coverage.init
