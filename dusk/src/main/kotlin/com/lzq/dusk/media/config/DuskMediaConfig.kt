/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 09:24
 * @version 2.3.0
 * @description: 媒体能力配置与冻结选项
 *
 * 宿主在初始化配置块里通过 `install(MediaPlugin) { ... }` 微调；配置只在插件安装期
 * 读取一次并冻结为 [DuskMediaOptions]，安装动作不创建播放器、缓存或任何线程。
 */
package com.lzq.dusk.media.config

import android.app.Application
import com.lzq.dusk.core.i18n.DuskErrorText
import java.io.File
import okhttp3.OkHttpClient

/**
 * `dusk.media` 插件配置。
 *
 * 未显式赋值的项使用安全默认值：缓存目录为应用 `cacheDir/dusk-media`，
 * 容量 256 MB，复用网络插件登记的单例 `OkHttpClient`，并开启音频焦点、
 * 拔耳机暂停与后台自动暂停/恢复。
 */
class DuskMediaConfig {
    /** 边播边缓的缓存目录，为空时使用应用 `cacheDir/dusk-media`。 */
    var cacheDir: File? = null

    /** 缓存容量上限，单位字节，默认 256 MB，必须大于 0。 */
    var cacheBytes: Long = DEFAULT_CACHE_BYTES

    /** 数据源使用的 `OkHttpClient`，为空时复用 [com.lzq.dusk.network.http.DuskNetworkRuntime] 的单例客户端。 */
    var okHttpClient: OkHttpClient? = null

    /** 是否申请音频焦点并在失焦时暂停，默认开启。 */
    var handleAudioFocus: Boolean = true

    /** 是否在 `ACTION_AUDIO_BECOMING_NOISY`（拔耳机等）时暂停，默认开启。 */
    var pauseOnHeadsetUnplug: Boolean = true

    /** 是否在应用退到后台时自动暂停并在回到前台时恢复，默认开启。 */
    var pauseOnBackground: Boolean = true

    /** 冻结为不可变选项，参数非法时在安装期直接失败。 */
    internal fun snapshot(application: Application): DuskMediaOptions {
        require(cacheBytes > 0L) {
            DuskErrorText.resolveKey(
                application,
                "dusk_error_media_cache_bytes_positive",
                cacheBytes,
            )
        }
        return DuskMediaOptions(
            cacheDir = cacheDir ?: File(application.cacheDir, DEFAULT_CACHE_DIR_NAME),
            cacheBytes = cacheBytes,
            okHttpClient = okHttpClient,
            handleAudioFocus = handleAudioFocus,
            pauseOnHeadsetUnplug = pauseOnHeadsetUnplug,
            pauseOnBackground = pauseOnBackground,
        )
    }

    companion object {
        /** 默认缓存容量：256 MB。 */
        const val DEFAULT_CACHE_BYTES: Long = 256L * 1024L * 1024L

        /** 默认缓存目录名。 */
        const val DEFAULT_CACHE_DIR_NAME: String = "dusk-media"
    }
}

/** 安装期冻结的媒体选项。 */
internal data class DuskMediaOptions(
    val cacheDir: File,
    val cacheBytes: Long,
    val okHttpClient: OkHttpClient?,
    val handleAudioFocus: Boolean,
    val pauseOnHeadsetUnplug: Boolean,
    val pauseOnBackground: Boolean,
)
