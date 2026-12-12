/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 16:10
 * @version 2.3.1
 * @description: 目的地结果邮箱持久化测试
 *
 * 结果快照交给 rememberSaveable 后要能原样恢复：目的地标识、结果键或载荷里出现 NUL
 * 这类分隔符字符时不得截断或错位，格式非法的单条记录只丢弃自己。
 */
package com.lzq.dusk.navigation.controller

import com.lzq.dusk.navigation.route.DuskRouteResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskNavResultStoreTest {
    @Test
    fun encodingRoundTripsTargetKeyAndPayloadContainingNul() {
        val cases = listOf(
            Triple("target\u0000id", DuskRouteResult("result\u0000key", "payload\u0000with\u0000nul"), "payload\u0000with\u0000nul"),
            Triple("target", DuskRouteResult("empty", null), null),
            Triple("plain", DuskRouteResult("plain", ""), ""),
        )

        cases.forEach { (target, result, payload) ->
            val encoded = DuskNavResultStore.encode(target, result)
            val decoded = requireNotNull(DuskNavResultStore.decode(encoded))

            assertEquals(target, decoded.first)
            assertEquals(result.key, decoded.second)
            assertEquals(payload, decoded.third)
        }
    }

    @Test
    fun restoreRebuildsStoreFromEncodedItems() {
        val store = DuskNavResultStore()
        store.publish("target\u0000id", DuskRouteResult("result\u0000key", "payload\u0000with\u0000nul"))
        store.publish("target\u0000id", DuskRouteResult("empty", null))
        store.publish("plain", DuskRouteResult("plain", ""))

        val saved = store.snapshot().flatMap { (target, results) ->
            results.map { result -> DuskNavResultStore.encode(target, result) }
        }
        val restored = requireNotNull(DuskNavResultStore.Saver.restore(saved))

        assertEquals("含 NUL 的结果必须完整往返", store.snapshot(), restored.snapshot())
    }

    @Test
    fun malformedSavedItemIsDroppedWithoutLosingOthers() {
        val saved = listOf("garbage", DuskNavResultStore.encode("abc", DuskRouteResult("2", "payload")))

        val restored = requireNotNull(DuskNavResultStore.Saver.restore(saved))

        assertEquals(
            mapOf("abc" to listOf(DuskRouteResult("2", "payload"))),
            restored.snapshot(),
        )
    }

    @Test
    fun restoredStoreKeepsQueueOrderPerTarget() {
        val store = DuskNavResultStore()
        store.publish("list", DuskRouteResult("first", "1"))
        store.publish("list", DuskRouteResult("second", "2"))

        val saved = store.snapshot().flatMap { (target, results) ->
            results.map { result -> DuskNavResultStore.encode(target, result) }
        }
        val restored = requireNotNull(DuskNavResultStore.Saver.restore(saved))

        assertEquals(DuskRouteResult("first", "1"), restored.take("list"))
        assertEquals(DuskRouteResult("second", "2"), restored.take("list"))
        assertTrue("恢复后不应残留更多结果", restored.take("list") == null)
    }
}
