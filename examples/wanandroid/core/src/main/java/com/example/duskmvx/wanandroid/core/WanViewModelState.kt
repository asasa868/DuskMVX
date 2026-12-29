/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 16:07"
 * @version 2.11.5
 * @description 页面状态与一次性效果模型
 *
 * 多页面状态保持不可变更新，首页附加内容互相独立；一次性效果等待界面确认后再移除。
 */
package com.example.duskmvx.wanandroid.core

/** 每个页面保存独立四态和版本，重试失败分页不会跳页。 */
data class FeedState(
    val items: List<FeedRow> = emptyList(),
    val started: Boolean = false,
    val loading: Boolean = false,
    val appending: Boolean = false,
    val error: WanFailure? = null,
    val next: Int = 0,
    val over: Boolean = false,
    val revision: Long = 0,
    val retryAppend: Boolean = false,
    val header: CoinInfo? = null,
    val cancelled: Boolean = false,
)

/** 多页面状态保持不可变更新，首页附加内容互相独立。 */
data class WanState(
    val pages: Map<PageKey, FeedState> = emptyMap(),
    val banners: List<Banner> = emptyList(),
    val top: List<Article> = emptyList(),
    val hotkeys: List<HotKey> = emptyList(),
    val popular: List<Article> = emptyList(),
    val coin: CoinInfo = CoinInfo(),
    val unread: Int = 0,
    val collected: Set<Int> = emptySet(),
    val collecting: Set<String> = emptySet(),
    val actionRunning: Boolean = false,
    val favoriteOverrides: Map<String, Boolean> = emptyMap(),
    val favoriteSnapshots: Map<String, Boolean> = emptyMap(),
    val loggingOut: Boolean = false,
    val session: Long = 0,
)

/** 一次性界面事件，携带撤销动作以恢复服务器内容。 */
sealed interface WanEffect {
    /** 可撤销提示。 */
    data class Notice(val text: String, val undo: (suspend () -> Unit)? = null) : WanEffect

    /** 需要登录。 */
    data object Login : WanEffect

    /** 表单保存完成。 */
    data object Saved : WanEffect
}

/** 待消费事件由模型持有，界面重建后继续展示，确认后才移除。 */
data class PendingWanEffect(val id: Long, val effect: WanEffect)
