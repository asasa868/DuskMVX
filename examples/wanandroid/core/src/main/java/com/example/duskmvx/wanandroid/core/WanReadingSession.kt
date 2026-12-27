/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 15:02
 * @version 2.11.3
 * @description 阅读页的进程恢复记录
 *
 * 阅读页打开后保存「正在读哪篇、读到哪里」，进程被杀后重新启动时据此回到原文章与位置。
 * 用户离开阅读页或结束页面时清除，之后的冷启动不会误恢复。
 */
package com.example.duskmvx.wanandroid.core

import kotlinx.serialization.Serializable

/** 阅读位置的文章身份：文章摘要加来源页，与导航层的阅读引用一一对应。 */
@Serializable
data class ReadingReference(val article: Article, val source: PageKey?)

/** 阅读进度：网页的滚动位置，以及保存时还能向下滚动多远的估计值（内容高度减去可视高度，都是像素）。 */
@Serializable
data class ReadingProgress(val x: Int = 0, val y: Int = 0, val height: Int = 0) {
    /**
     * 当前可滚动距离下应回到的位置：不超出页面底部，异常记录里的负位置按顶部处理。
     *
     * @param limit 当前可滚动距离的估计值；未知时传 0，只会请求顶部。
     */
    fun targetY(limit: Int): Int = y.coerceIn(0, limit.coerceAtLeast(0))
}

/** 未结束的阅读会话。 */
@Serializable
data class ReadingSession(
    /** 打开阅读页时进入返回栈的条目；条目离开返回栈后，会话就没有保留的意义。 */
    val entry: ReadingReference,
    /** 当前正在阅读的文章：在阅读页内切换到相邻文章后会与 [entry] 不同。 */
    val current: ReadingReference,
    /** 当前文章的阅读进度。 */
    val progress: ReadingProgress,
) {
    /** 文章地址无效时打不开阅读页，这样的记录不用于恢复。 */
    val isRestorable: Boolean get() = safeWebUrl(current.article.link)
}
