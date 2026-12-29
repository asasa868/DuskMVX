/**
 * @projectName com.lzq.dusk.media.player
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 16:40
 * @version 2.8.0
 * @description: 播放器控件测试
 *
 * 验证进度提交、错误重试与无障碍操作。
 */
package com.lzq.dusk.media.player

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.R
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w420dp-h800dp")
class DuskPlayerControlsTest {
    @get:Rule val compose = createComposeRule()
    @Test fun seekAndRecover() {
        val context: Context = ApplicationProvider.getApplicationContext()
        var state by mutableStateOf<DuskPlaybackState>(DuskPlaybackState.Buffering)
        var seek = 0L
        var retries = 0
        compose.setContent {
            DuskPlaybackControls(DuskPlaybackSnapshot(state, durationMs = 2000L), 1f, {}, { seek = it }, {}, onRetry = { retries++ })
        }
        compose.onNodeWithText(context.getString(R.string.dusk_text_player_controls_buffering)).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.dusk_text_player_controls_playback_progress))
            .performSemanticsAction(SemanticsActions.SetProgress) { val _ = it(0.5f) }
        compose.runOnIdle { assertEquals(1000L, seek); state = DuskPlaybackState.Error(DuskMediaError.NETWORK) }
        compose.onNodeWithText(context.getString(R.string.dusk_text_player_controls_playback_failed)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.dusk_text_action_retry)).assertHasClickAction().performClick()
        assertEquals(1, retries)
    }

    @Test
    @Config(sdk = [34], qualifiers = "en-rUS-w420dp-h800dp")
    fun rendersEnglishControls() {
        val context: Context = ApplicationProvider.getApplicationContext()
        var state by mutableStateOf<DuskPlaybackState>(DuskPlaybackState.Buffering)
        compose.setContent {
            DuskPlaybackControls(DuskPlaybackSnapshot(state, durationMs = 2000L), 1f, {}, {}, {}, onRetry = {})
        }

        compose.onNodeWithText(context.getString(R.string.dusk_text_player_controls_buffering)).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.dusk_text_player_controls_playback_progress))
            .assertExists()
        compose.runOnIdle { state = DuskPlaybackState.Error(DuskMediaError.NETWORK) }
        compose.onNodeWithText(context.getString(R.string.dusk_text_player_controls_playback_failed)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.dusk_text_action_retry)).assertHasClickAction()
        compose.onNodeWithText(context.getString(R.string.dusk_text_player_controls_mute)).assertHasClickAction()
        compose.onNodeWithContentDescription(context.getString(R.string.dusk_text_player_controls_playback_volume))
            .assertExists()
    }
}
