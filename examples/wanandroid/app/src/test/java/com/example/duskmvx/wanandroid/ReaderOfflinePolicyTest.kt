/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 11:40
 * @version 2.11.0
 * @description: 阅读页离线回退与缓存正文重建键回归
 *
 * 覆盖离线回退的开关、网络状态、缓存与错误来源组合，以及缓存正文重建键随链接或 HTML 变化。
 */
package com.example.duskmvx.wanandroid

import com.example.duskmvx.wanandroid.core.CachedArticle
import com.lzq.dusk.core.state.OfflineDataSource
import com.lzq.dusk.core.state.OfflineState
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 阅读页离线策略回归。 */
class ReaderOfflinePolicyTest {
    private val cached = CachedArticle("https://example.com/a", "文章", "<p>缓存正文</p>", 1000L)

    private fun state(
        source: OfflineDataSource?,
        error: Throwable? = null,
        data: CachedArticle? = cached,
    ): OfflineState<CachedArticle> = OfflineState(data, source, 1000L, false, error)

    @Test
    fun offlineDeviceWithCachedBodyFallsBackEvenWithoutError() {
        assertTrue(readerOfflineFallback(true, online = false, cached = cached, state = state(OfflineDataSource.CACHE)))
    }

    @Test
    fun onlineRefreshFailureWithDiskCacheFallsBack() {
        assertTrue(
            readerOfflineFallback(
                true,
                online = true,
                cached = cached,
                state = state(OfflineDataSource.CACHE, error = IOException("连接失败")),
            ),
        )
    }

    @Test
    fun networkSuccessWithCacheWriteFailureStaysOnNetworkPath() {
        assertFalse(
            "网络已成功、仅缓存写入失败时不能把新正文误标为离线缓存",
            readerOfflineFallback(
                true,
                online = true,
                cached = cached,
                state = state(OfflineDataSource.NETWORK, error = IOException("磁盘已满")),
            ),
        )
    }

    @Test
    fun disabledSwitchOrMissingCacheNeverFallsBack() {
        assertFalse(readerOfflineFallback(false, online = false, cached = cached, state = state(OfflineDataSource.CACHE)))
        assertFalse(
            readerOfflineFallback(
                true,
                online = false,
                cached = null,
                state = state(OfflineDataSource.CACHE, data = null),
            ),
        )
    }

    @Test
    fun onlineHealthyStateStaysOnNetworkPath() {
        assertFalse(readerOfflineFallback(true, online = true, cached = cached, state = state(OfflineDataSource.NETWORK)))
    }

    @Test
    fun contentKeyChangesWhenLinkOrHtmlChangesButIgnoresStoredTime() {
        assertEquals(cachedArticleContentKey(cached), cachedArticleContentKey(cached.copy(storedAtMillis = 2000L)))
        assertNotEquals(cachedArticleContentKey(cached), cachedArticleContentKey(cached.copy(html = "<p>新正文</p>")))
        assertNotEquals(cachedArticleContentKey(cached), cachedArticleContentKey(cached.copy(link = "https://example.com/b")))
    }
}
