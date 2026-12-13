/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: DataStore 调试条目
 *
 * 键值与类型只用于调试面板展示；敏感键的遮罩由面板决定，导出诊断不包含任何值。
 */
package com.lzq.dusk.debug.data

/** 一条 DataStore 键值及其类型名称。 */
data class DuskDataStoreEntry(
    val key: String,
    val value: String,
    val type: String,
)
