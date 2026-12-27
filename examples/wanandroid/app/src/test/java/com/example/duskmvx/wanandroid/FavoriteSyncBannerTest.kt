/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date "Created by Lzq on 2026/12/27 01:42"
 * @version 2.11.3
 * @description 阅读页收藏状态条回归
 *
 * 验证状态切换后的实际文案与重试入口，确认完成后不再占用阅读空间。
 */
package com.example.duskmvx.wanandroid

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.duskmvx.wanandroid.core.FavoritePending
import com.example.duskmvx.wanandroid.core.FavoriteRequest
import com.example.duskmvx.wanandroid.core.FavoriteSyncState
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w320dp")
class FavoriteSyncBannerTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun retryOnlyAppearsForFailureAndConfirmationRemovesBanner() {
        val record = FavoritePending(FavoriteRequest(5, "article:7"))
        val pending = mutableStateOf(record)
        var retries = 0
        compose.setContent { MaterialTheme { FavoriteSyncBanner(pending.value) { retries++ } } }
        compose.onNodeWithText("收藏待同步，联网后自动提交").assertExists()
        compose.onNodeWithText("重试").assertDoesNotExist()
        pending.value = record.copy(state = FavoriteSyncState.EXECUTING)
        compose.onNodeWithText("收藏同步中").assertExists()
        pending.value = record.copy(state = FavoriteSyncState.AWAITING_CONFIRMATION)
        compose.onNodeWithText("收藏状态等待确认").assertExists()
        compose.onNodeWithText("重试").assertDoesNotExist()
        pending.value = record.copy(state = FavoriteSyncState.FAILED, message = "离线")
        compose.onNodeWithText("收藏同步失败：离线").assertExists()
        compose.onNodeWithText("重试").performClick()
        compose.runOnIdle { assertEquals(1, retries) }
        pending.value = record.copy(state = FavoriteSyncState.CONFIRMED)
        compose.onNodeWithTag(WanTestTags.FAVORITE_SYNC).assertDoesNotExist()
        pending.value = record.copy(state = FavoriteSyncState.ISOLATED)
        compose.onNodeWithTag(WanTestTags.FAVORITE_SYNC).assertDoesNotExist()
    }
}
