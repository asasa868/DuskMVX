/**
 * @projectName com.example.duskmvx.wanandroid.ui.modules
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:02
 * @version 2.10.0
 * @description: 消息投递和分组测试
 *
 * 模拟通道重投、跨渠道重名和非法标识。
 */
package com.example.duskmvx.wanandroid.ui.modules

import com.example.duskmvx.wanandroid.ui.modules.message.*
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class MessagesTest {
    @Test fun duplicateDeliveryPreservesReadAndSeparatesGroups() = runBlocking<Unit> {
        val inbox = Messages()
        val first = Message("1", "A", "Hello", "")
        inbox.collectFrom { flowOf(first, first.copy(group = "B"), first.copy(id = "2")) }
        inbox.mark("A", true)
        inbox.receive(first.copy(body = "Updated"))
        assertEquals(3, inbox.items.value.size)
        assertEquals(2, inbox.items.value.count { it.read })
        assertEquals("Updated", inbox.items.value.first().body)
        inbox.mark("A", false, "1")
        assertEquals("2", inbox.items.value.single { it.read }.id)
        assertThrows(IllegalArgumentException::class.java) { first.copy(id = " ") }
    }
}
