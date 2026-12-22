/**
 * @projectName com.example.dusk.consumer27
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 10:50
 * @version 2.10.0
 * @description: 2.7 业务模块在 2.10 的发布边界回归
 *
 * 按公开制品版本核对旧模块符号在移除前后是否与契约一致。
 */
package com.example.dusk.consumer27

import org.junit.Assert.assertEquals
import org.junit.Test

class Modules27BoundaryTest {
    @Test
    fun legacyModuleSymbolsFollowPublishedBoundary() {
        val version = System.getProperty("duskVersion").orEmpty().ifBlank { "2.9.0" }
        val parts = version.split('.', '-').take(2).map { it.toIntOrNull() ?: 0 }
        val removedIn210 = parts[0] > 2 || parts[0] == 2 && parts[1] >= 10
        val legacyTypes = listOf(
            "com.lzq.dusk.ui.modules.account.Accounts",
            "com.lzq.dusk.ui.modules.favorite.Favorites",
            "com.lzq.dusk.ui.modules.history.History",
            "com.lzq.dusk.ui.modules.message.Messages",
            "com.lzq.dusk.ui.modules.search.Search",
            "com.lzq.dusk.ui.modules.settings.MemorySettings",
            "com.lzq.dusk.ui.modules.store.RecordStore",
        )

        legacyTypes.forEach { type ->
            val present = runCatching { Class.forName(type) }.isSuccess
            assertEquals("$version $type", !removedIn210, present)
        }
    }
}
