/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 09:33
 * @version 2.3.0
 * @description: 音频焦点与拔耳机处理
 *
 * 申请音频焦点并在失焦时通知状态机暂停；同时监听 `ACTION_AUDIO_BECOMING_NOISY`，
 * 覆盖拔耳机、断开蓝牙等场景。两个开关都来自插件配置，关闭时完全不做系统交互。
 */
package com.lzq.dusk.media.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.core.content.ContextCompat

/** 音频焦点与噪声广播控制器，仅包内使用。 */
internal class DuskAudioFocusController(
    private val context: Context,
    private val audioManager: AudioManager,
    private val onInterrupted: () -> Unit,
    private val handleAudioFocus: Boolean,
    private val handleHeadsetUnplug: Boolean,
) {
    private var focusRequest: AudioFocusRequest? = null
    private var receiverRegistered: Boolean = false

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK,
            -> onInterrupted()
        }
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(receiverContext: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) onInterrupted()
        }
    }

    /** 申请音频焦点，未开启焦点处理时直接视为成功。 */
    fun requestFocus(): Boolean {
        if (!handleAudioFocus) return true
        val request = focusRequest ?: buildFocusRequest().also { focusRequest = it }
        return audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    /** 放弃音频焦点；重复调用安全。 */
    fun abandonFocus() {
        if (!handleAudioFocus) return
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
    }

    /** 注册拔耳机广播，未开启或重复调用时跳过。 */
    fun registerNoisyReceiver() {
        if (!handleHeadsetUnplug || receiverRegistered) return
        ContextCompat.registerReceiver(
            context,
            noisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiverRegistered = true
    }

    /** 放弃焦点并注销广播，播放器释放时调用。 */
    fun release() {
        abandonFocus()
        if (receiverRegistered) {
            val _ = runCatching { context.unregisterReceiver(noisyReceiver) }
            receiverRegistered = false
        }
    }

    private fun buildFocusRequest(): AudioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                .build(),
        )
        .setOnAudioFocusChangeListener(focusListener)
        .build()
}
