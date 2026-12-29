/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 02:38
 * @version 2.11.3
 * @description: 离线操作请求的消费边界测试
 */
package com.lzq.dusk.work

import com.lzq.dusk.work.operation.DuskOperationRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DuskOperationRequestTest {
    @Test
    fun favoriteKeysFitTheFrameworkBoundaryAt256Characters() {
        // 示例会原样传递上限以内的收藏键，超长键须由调用方缩短。
        val prefix = "favorite:7:link:https://example.com/"
        val suffix = ":collect"
        val path = "a".repeat(256 - prefix.length - suffix.length)
        val exactKey = prefix + path + suffix
        val oversizedKey = prefix + path + "a" + suffix

        assertEquals(exactKey, DuskOperationRequest(exactKey, "favorite").idempotencyKey)
        val error = assertThrows(IllegalArgumentException::class.java) {
            DuskOperationRequest(oversizedKey, "favorite")
        }
        assertEquals("dusk_error_work_operation_idempotency_key_too_long", error.message)
    }

    @Test
    fun handlerIdentifiersHaveAnIndependent256CharacterBoundary() {
        val exactId = "处".repeat(256)

        assertEquals(exactId, DuskOperationRequest("favorite:7:collect", exactId).handlerId)
        val error = assertThrows(IllegalArgumentException::class.java) {
            DuskOperationRequest("favorite:7:collect", exactId + "理")
        }
        assertEquals("dusk_error_work_operation_handler_id_too_long", error.message)
    }
}
