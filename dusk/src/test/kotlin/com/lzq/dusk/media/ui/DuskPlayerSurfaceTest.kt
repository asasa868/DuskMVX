/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 11:48
 * @version 2.11.0
 * @description: 播放画面生命周期测试
 *
 * 验证 DuskPlayerSurface 离开组合时会把 PlayerView.player 置空，
 * 避免长寿播放器继续持有旧 View 与 Activity，同时在组合内保持正确绑定。
 */
package com.lzq.dusk.media.ui

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.ui.PlayerView
import com.lzq.dusk.media.FakeDuskPlayerEngine
import com.lzq.dusk.media.player.DuskPlayer
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskPlayerSurfaceTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun leavingCompositionDetachesPlayerFromPlayerView() {
        val nativePlayer = TestPlayer(Looper.getMainLooper())
        val engine = FakeDuskPlayerEngine().apply { this.nativePlayer = nativePlayer }
        val player = DuskPlayer(engine, null, null, null)
        var visible by mutableStateOf(true)

        try {
            compose.setContent {
                if (visible) {
                    DuskPlayerSurface(player, Modifier.size(120.dp))
                }
            }
            compose.waitForIdle()

            val playerView = findPlayerView(compose.activity.window.decorView)
            assertNotNull("组合中应挂载 PlayerView", playerView)
            assertSame("播放画面必须绑定原生播放器", nativePlayer, playerView!!.player)

            compose.runOnIdle { visible = false }
            compose.waitForIdle()

            assertNull("离开组合必须摘除 PlayerView.player，避免泄漏旧 View/Activity", playerView.player)
        } finally {
            player.release()
        }
    }

    private fun findPlayerView(view: View): PlayerView? = when (view) {
        is PlayerView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { findPlayerView(view.getChildAt(it)) }
        else -> null
    }

    private class TestPlayer(looper: Looper) : SimpleBasePlayer(looper) {
        override fun getState(): State = State.Builder().build()
    }
}
