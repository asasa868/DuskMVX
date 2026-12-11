/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 16:49
 * @version 2.0.0
 * @description: 插件注册来源
 *
 * 仅提供当前阶段公开契约，调用方负责显式配置与生命周期管理。
 */
package com.lzq.dusk.core.plugin

/** 区分内置默认、宿主覆盖与宿主新增的注册来源。 */
enum class PluginSource { DEFAULT, HOST_OVERRIDE, HOST_CUSTOM }
