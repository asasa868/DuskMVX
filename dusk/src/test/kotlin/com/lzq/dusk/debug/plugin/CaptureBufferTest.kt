/**
 * @projectName com.lzq.dusk.debug.plugin
 * @author Lzq
 * @date Created by Lzq on 2026/12/27 10:00
 * @version 2.11.3
 * @description 验证抓包缓存的条数、字节边界与诊断遮罩策略
 */
package com.lzq.dusk.debug.plugin

import com.lzq.dusk.debug.network.DuskNetworkRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureBufferTest {
    @Test
    fun appendEvictsOldestAtCountAndByteLimits() {
        val buffer = CaptureBuffer()
        val first = record(1, body = "1234")
        val second = record(2, body = "5678")

        val one = buffer.append(emptyList(), first, limit = 2, payloadBudgetBytes = 20)
        val two = buffer.append(one, second, limit = 2, payloadBudgetBytes = 20)
        assertEquals(listOf(first, second), two)
        assertEquals(16L, buffer.estimatedPayloadBytes)

        val third = record(3, body = "abcd")
        val bounded = buffer.append(two, third, limit = 2, payloadBudgetBytes = 16)
        assertEquals(listOf(second, third), bounded)
        assertEquals(16L, buffer.estimatedPayloadBytes)

        val last = record(4, body = "x")
        val newest = buffer.append(bounded, last, limit = 1, payloadBudgetBytes = 20)
        assertEquals(listOf(last), newest)
        assertEquals(5L, buffer.estimatedPayloadBytes)
    }

    @Test
    fun clearResetsByteAccounting() {
        val buffer = CaptureBuffer()
        buffer.append(emptyList(), record(1, body = "secret"), limit = 3, payloadBudgetBytes = 20)

        buffer.clear()

        assertEquals(0L, buffer.estimatedPayloadBytes)
        val records = buffer.append(emptyList(), record(2), limit = 3, payloadBudgetBytes = 20)
        assertEquals(1, records.size)
        assertEquals(4L, buffer.estimatedPayloadBytes)
    }

    @Test
    fun oversizedRecordIsRejectedAfterEvictingOlderPayload() {
        val buffer = CaptureBuffer()
        val existing = buffer.append(emptyList(), record(1, body = "x"), limit = 3, payloadBudgetBytes = 20)

        val result = buffer.append(existing, record(2, body = "too-large"), limit = 3, payloadBudgetBytes = 8)

        assertTrue(result.isEmpty())
        assertEquals(0L, buffer.estimatedPayloadBytes)
    }

    @Test
    fun redactorMasksSensitiveValuesAcrossFormatsAndPreservesSafeValues() {
        val bodies = listOf(
            """{"token":"json-secret","name":"alice"}""",
            "access_token=form-secret&user=alice",
            "<password>xml-secret</password><user>alice</user>",
            "Authorization: Bearer line-secret",
            "%74oken=encoded-secret&user=alice",
            "redirect=https://example.test/callback?token=nested-secret&safe=ok",
        )

        val masked = bodies.map(DiagnosticsRedactor::maskBody).joinToString(" ")

        listOf("json-secret", "form-secret", "xml-secret", "line-secret", "encoded-secret", "nested-secret").forEach {
            assertFalse(masked.contains(it))
        }
        assertTrue(masked.contains("alice"))
        assertFalse(DiagnosticsRedactor.maskUrl("https://example.test/reset/path-secret?page=2").contains("path-secret"))
        assertTrue(DiagnosticsRedactor.maskBody("ordinary value").contains("ordinary value"))
        assertTrue(DiagnosticsRedactor.maskUrl("not a url").contains("无法解析 URL"))
    }

    @Test
    fun locationHeaderMasksEveryRedirectQueryValue() {
        val masked = DiagnosticsRedactor.maskHeaderValue(
            "Location",
            "https://example.test/continue?state=redirect-secret&next=%2Ffinish%3Ftoken%3Dnested-secret",
        )

        assertFalse(masked.contains("redirect-secret"))
        assertFalse(masked.contains("nested-secret"))
        assertTrue(masked.contains("state=***"))
    }

    private fun record(id: Long, body: String? = null) = DuskNetworkRecord(
        id = id,
        method = "GET",
        url = "/",
        statusCode = 200,
        durationMillis = 1,
        requestHeaders = emptyMap(),
        responseHeaders = emptyMap(),
        bodyPreview = body,
        atMillis = id,
    )
}
