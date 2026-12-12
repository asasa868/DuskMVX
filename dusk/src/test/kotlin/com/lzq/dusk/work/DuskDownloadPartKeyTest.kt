/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 12:45
 * @version 2.3.1
 * @description: 下载半成品键测试
 *
 * `.part` 文件必须按「地址 + 目标 + 摘要 + 请求头」完整身份区分：
 * 同一身份稳定映射（续传才能命中），任一维度不同就换文件（不会拼出别人的内容）。
 */
package com.lzq.dusk.work

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.work.download.DuskDownloadEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskDownloadPartKeyTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val url = "https://example.com/file.bin"

    @Test
    fun sameIdentityMapsToSamePartFile() {
        val first = DuskDownloadEngine.partFile(
            application,
            url,
            linkedMapOf("Authorization" to "Bearer a", "X-Trace" to "1"),
            "content://downloads/1",
            "abc123",
        )
        val second = DuskDownloadEngine.partFile(
            application,
            url,
            linkedMapOf("X-Trace" to "1", "authorization" to "Bearer a"),
            "content://downloads/1",
            "ABC123",
        )

        assertEquals("请求头顺序与摘要大小写不得影响续传命中", first, second)
    }

    @Test
    fun differentTargetOrIdentityHeaderMapsToDifferentPartFile() {
        val base = DuskDownloadEngine.partFile(application, url, emptyMap(), "content://downloads/1", null)
        val otherTarget = DuskDownloadEngine.partFile(application, url, emptyMap(), "content://downloads/2", null)
        val otherUrl = DuskDownloadEngine.partFile(application, "https://example.com/other.bin", emptyMap(), "content://downloads/1", null)
        val withAuth = DuskDownloadEngine.partFile(application, url, mapOf("Authorization" to "Bearer a"), "content://downloads/1", null)
        val withOtherAuth = DuskDownloadEngine.partFile(application, url, mapOf("Authorization" to "Bearer b"), "content://downloads/1", null)
        val withSha = DuskDownloadEngine.partFile(application, url, emptyMap(), "content://downloads/1", "abc")

        val keys = listOf(base, otherTarget, otherUrl, withAuth, withOtherAuth, withSha)
        assertEquals("不同下载身份不得共用半成品", keys.size, keys.toSet().size)
        assertNotEquals("同地址不同账号的半成品必须分开", withAuth.name, withOtherAuth.name)
    }

    @Test
    fun rangeHeaderDoesNotAffectPartKey() {
        val plain = DuskDownloadEngine.partFile(application, url, emptyMap(), "content://downloads/1", null)
        val ranged = DuskDownloadEngine.partFile(application, url, mapOf("Range" to "bytes=10-"), "content://downloads/1", null)

        assertEquals("Range 由引擎按已有长度追加，不得参与键计算", plain, ranged)
    }
}
