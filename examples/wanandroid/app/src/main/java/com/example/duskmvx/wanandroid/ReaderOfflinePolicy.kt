/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 10:20
 * @version 2.11.0
 * @description: 阅读页离线回退与缓存正文重建判定
 *
 * 把离线回退条件和缓存正文的重新加载键收敛为纯函数：网络成功但缓存写入失败时
 * 继续展示网络原文，只有离线或回退到磁盘缓存时才切换到离线缓存正文；缓存正文
 * 的链接或 HTML 变化时必须重建网页，避免复用旧页面。
 */
package com.example.duskmvx.wanandroid

import com.example.duskmvx.wanandroid.core.CachedArticle
import com.lzq.dusk.core.state.OfflineDataSource
import com.lzq.dusk.core.state.OfflineState

/**
 * 是否展示离线缓存正文。
 *
 * 设备离线且存在缓存正文时回退；在线时只在刷新失败并保留磁盘缓存（来源为缓存）时回退，
 * 网络已成功但缓存写入失败仍按网络原文展示，避免把新正文误标为离线缓存。
 */
internal fun readerOfflineFallback(
    offlineEnabled: Boolean,
    online: Boolean,
    cached: CachedArticle?,
    state: OfflineState<CachedArticle>,
): Boolean = offlineEnabled && cached != null && (!online || (state.error != null && state.source == OfflineDataSource.CACHE))

/** 离线正文重建键：链接或 HTML 任一变化都必须重建 WebView。 */
internal fun cachedArticleContentKey(cached: CachedArticle): Pair<String, String> = cached.link to cached.html
