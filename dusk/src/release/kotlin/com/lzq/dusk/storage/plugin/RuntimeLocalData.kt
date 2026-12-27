/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 10:31
 * @version 2.11.0
 * @description 发布变体的本地数据登记空实现
 */
package com.lzq.dusk.storage.plugin

internal object RuntimeLocalData {
    @Suppress("UNUSED_PARAMETER")
    fun registerOrder(isEnabled: () -> Boolean, database: String, table: String, column: String) = Unit

    fun reset() = Unit
}
