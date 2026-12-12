/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 10:04
 * @version 2.3.0
 * @description: 音频焦点与拔耳机处理测试
 *
 * 在 Robolectric 下验证失焦回调、`ACTION_AUDIO_BECOMING_NOISY` 广播与
 * 两个开关关闭时完全不触达系统服务。
 */
package com.lzq.dusk.media

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.media.audio.DuskAudioFocusController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class DuskAudioFocusControllerTest {
    private lateinit var context: Context
    private lateinit var audioManager: AudioManager
    private var interruptions: Int = 0

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        audioManager = context.getSystemService(AudioManager::class.java)
        interruptions = 0
    }

    @Test
    fun focusLossInterruptsPlayback() {
        val controller = DuskAudioFocusController(context, audioManager, { interruptions++ }, true, false)
        assertTrue(controller.requestFocus())

        shadowOf(audioManager).lastAudioFocusRequest.listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS)

        assertEquals(1, interruptions)
        controller.release()
    }

    @Test
    fun transientFocusLossAlsoInterruptsPlayback() {
        val controller = DuskAudioFocusController(context, audioManager, { interruptions++ }, true, false)
        controller.requestFocus()

        shadowOf(audioManager).lastAudioFocusRequest.listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)

        assertEquals(1, interruptions)
        controller.release()
    }

    @Test
    fun becomingNoisyBroadcastInterruptsPlayback() {
        val controller = DuskAudioFocusController(context, audioManager, { interruptions++ }, false, true)
        controller.registerNoisyReceiver()

        context.sendBroadcast(Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(1, interruptions)
        controller.release()
    }

    @Test
    fun disabledSwitchesNeverTouchSystemServices() {
        val controller = DuskAudioFocusController(context, audioManager, { interruptions++ }, false, false)

        assertTrue("关闭焦点处理时请求直接视为成功", controller.requestFocus())
        controller.registerNoisyReceiver()
        context.sendBroadcast(Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(0, interruptions)
        controller.release()
    }
}
