/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 09:40
 * @version 2.3.0
 * @description: Media3 播放内核实现
 *
 * 数据源默认走网络插件统一有效调用工厂（含容灾与调试 Base URL 覆盖），
 * 显式配置的宿主 `OkHttpClient` 保持最高优先级，以 [DuskMediaItem.headers] 透传认证头；
 * `SimpleCache` 由运行时以单例提供，
 * 因此边播边缓与请求配置在整个进程内保持一致。
 */
package com.lzq.dusk.media.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.lzq.dusk.media.config.DuskMediaOptions
import com.lzq.dusk.network.http.DuskNetworkRuntime

/** 媒体 HTTP 数据源工厂，集中处理统一调用工厂与请求头，便于播放内核复用和测试。 */
@OptIn(markerClass = [UnstableApi::class])
internal class DuskMediaHttpDataSourceFactory(
    options: DuskMediaOptions,
) : HttpDataSource.Factory {
    private val delegate = OkHttpDataSource.Factory(
        options.okHttpClient ?: DuskNetworkRuntime.network().effectiveCallFactory,
    )

    override fun setDefaultRequestProperties(properties: Map<String, String>): HttpDataSource.Factory {
        delegate.setDefaultRequestProperties(properties)
        return this
    }

    override fun createDataSource(): HttpDataSource = delegate.createDataSource()
}

/** 基于 `ExoPlayer` 的播放内核。 */
@OptIn(markerClass = [UnstableApi::class])
internal class ExoDuskPlayerEngine(
    context: Context,
    options: DuskMediaOptions,
    cache: SimpleCache,
) : DuskPlayerEngine {
    private val httpDataSourceFactory = DuskMediaHttpDataSourceFactory(options)

    private val dataSourceFactory = CacheDataSource.Factory()
        .setCache(cache)
        .setUpstreamDataSourceFactory(httpDataSourceFactory)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    private val exoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context, dataSourceFactory)))
        .build()

    private var listener: DuskPlayerEngine.Listener? = null

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            listener?.onStateChanged(playbackState.toEngineState())
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            listener?.onIsPlayingChanged(isPlaying)
        }

        override fun onPlayerError(error: PlaybackException) {
            listener?.onError(DuskMediaErrorMapper.map(error), error)
        }
    }

    init {
        exoPlayer.addListener(playerListener)
    }

    override val player: Player
        get() = exoPlayer

    override val positionMs: Long
        get() = exoPlayer.currentPosition.coerceAtLeast(0L)

    override val durationMs: Long
        get() = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L

    override val bufferedMs: Long
        get() = exoPlayer.bufferedPosition.coerceAtLeast(0L)

    override fun setItem(item: DuskMediaItem) {
        httpDataSourceFactory.setDefaultRequestProperties(item.headers)
        exoPlayer.setMediaItem(MediaItem.fromUri(item.uri))
    }

    override fun prepare() {
        exoPlayer.prepare()
    }

    override fun play() {
        exoPlayer.play()
    }

    override fun pause() {
        exoPlayer.pause()
    }

    override fun seekTo(positionMs: Long) {
        exoPlayer.seekTo(positionMs)
    }

    override fun setSpeed(speed: Float) {
        exoPlayer.setPlaybackSpeed(speed)
    }

    override fun stop() {
        exoPlayer.stop()
    }

    override fun release() {
        exoPlayer.removeListener(playerListener)
        listener = null
        exoPlayer.release()
    }

    override fun addListener(listener: DuskPlayerEngine.Listener) {
        this.listener = listener
    }

    override fun removeListener(listener: DuskPlayerEngine.Listener) {
        if (this.listener === listener) this.listener = null
    }

    private fun Int.toEngineState(): DuskEngineState = when (this) {
        Player.STATE_IDLE -> DuskEngineState.IDLE
        Player.STATE_BUFFERING -> DuskEngineState.BUFFERING
        Player.STATE_READY -> DuskEngineState.READY
        Player.STATE_ENDED -> DuskEngineState.ENDED
        else -> DuskEngineState.IDLE
    }
}
