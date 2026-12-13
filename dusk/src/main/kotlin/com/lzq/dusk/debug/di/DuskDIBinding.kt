/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 依赖绑定快照
 *
 * 只暴露类型、tag 与绑定种类；实例值永不进入调试模型。
 */
package com.lzq.dusk.debug.di

/** 一条依赖绑定快照。 */
data class DuskDIBinding(
    /** 类型全名。 */
    val type: String,
    /** 注册 tag，未使用 tag 时为空。 */
    val tag: String?,
    /** 绑定种类：INSTANCE / LAZY / FACTORY。 */
    val kind: String,
)
