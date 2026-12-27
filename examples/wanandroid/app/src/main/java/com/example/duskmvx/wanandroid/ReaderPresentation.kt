/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date "Created by Lzq on 2026/12/27 09:51"
 * @version 2.11.3
 * @description 阅读页共用的收藏状态和缓存时间展示
 *
 * 保留原收藏状态条的提示和重试规则，统一离线缓存时间格式。
 */
package com.example.duskmvx.wanandroid

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.duskmvx.wanandroid.core.Article
import com.example.duskmvx.wanandroid.core.FavoritePending
import com.example.duskmvx.wanandroid.core.FavoriteSyncState
import com.example.duskmvx.wanandroid.core.WanViewModel
import com.example.duskmvx.wanandroid.core.articleIdentity
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 队列按工作幂等键存储，阅读页按文章身份匹配，保留对页面和会话变化的订阅。 */
@Composable
internal fun readerFavoriteState(model: WanViewModel, current: Article): Pair<Boolean, FavoritePending?> {
    val state by model.state.collectAsStateWithLifecycle()
    val user by model.storage.user.collectAsStateWithLifecycle()
    val records by model.favoritePending.collectAsStateWithLifecycle()
    val pendingFavorites = remember(records, user.id) {
        records.values.filter { user.id > 0 && it.request.userId == user.id }.associateBy { it.request.identity }
    }
    val selected = remember(model, current, state, user, records) { model.isFavorite(current) }
    return selected to pendingFavorites[articleIdentity(current)]
}

/** 收藏同步状态条只允许重试已失败的操作。 */
@Composable
internal fun ReaderFavoriteSyncBanner(pending: FavoritePending, retry: () -> Unit) {
    val failed = pending.state == FavoriteSyncState.FAILED
    val message = when (pending.state) {
        FavoriteSyncState.PENDING -> "收藏待同步，联网后自动提交"
        FavoriteSyncState.EXECUTING -> "收藏同步中"
        FavoriteSyncState.AWAITING_CONFIRMATION -> "收藏状态等待确认"
        FavoriteSyncState.FAILED -> "收藏同步失败：" + pending.message.ifBlank { "稍后重试" }
        FavoriteSyncState.CONFIRMED, FavoriteSyncState.ISOLATED -> return
    }
    Surface(color = if (failed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag(WanTestTags.FAVORITE_SYNC),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                message,
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                color = if (failed) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
            )
            if (failed) TextButton({ retry() }) { Text("重试") }
        }
    }
}

/** 缓存时间按本地时区展示，缺少时间戳时明确标注未知。 */
internal fun cachedAt(millis: Long): String =
    if (millis <= 0L) "未知时间" else SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(millis))
