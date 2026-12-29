/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 09:46
 * @version 2.3.0
 * @description: 后台播放服务基类
 *
 * 宿主继承本类即可获得后台播放与媒体会话能力：服务首次被控制器查询时创建
 * 框架播放器与会话，销毁时一并释放。媒体类型只出现在本基类的父类签名中，
 * 播放控制仍通过 [player] 暴露的框架 API 完成。
 *
 * 宿主需要在清单中声明服务并加上媒体会话的 intent-filter：
 * ```xml
 * <service
 *     android:name=".YourPlaybackService"
 *     android:exported="true"
 *     android:foregroundServiceType="mediaPlayback">
 *     <intent-filter>
 *         <action android:name="androidx.media3.session.MediaSessionService" />
 *     </intent-filter>
 * </service>
 * ```
 */
package com.lzq.dusk.media.session

import androidx.annotation.MainThread
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.lzq.dusk.media.DuskMedia
import com.lzq.dusk.media.player.DuskPlayer

/**
 * 后台播放服务基类。
 *
 * 默认在首次查询会话时通过 [DuskMedia.createPlayer] 创建播放器；宿主已有实例时可
 * 覆盖 [player] 复用，此时实例的释放由宿主自行负责。
 */
@MainThread
abstract class DuskMediaSessionService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var createdPlayer: DuskPlayer? = null

    /** 服务持有的框架播放器，子类可覆盖以复用宿主自建实例。 */
    protected open val player: DuskPlayer
        get() = createdPlayer ?: DuskMedia.createPlayer().also { createdPlayer = it }

    final override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        mediaSession?.let { return it }
        val nativePlayer = player.nativePlayer ?: return null
        return MediaSession.Builder(this, nativePlayer).build().also { mediaSession = it }
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        createdPlayer?.release()
        createdPlayer = null
        super.onDestroy()
    }
}
