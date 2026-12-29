/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 09:21
 * @version 2.3.0
 * @description: 待播放媒体描述
 *
 * 只承载地址、标题与请求头，不引用 Media3 的 `MediaItem`；请求头在 `prepare` 时
 * 透传到数据源，因此认证流可以直接复用宿主既有的令牌。
 */
package com.lzq.dusk.media.player

import com.lzq.dusk.core.i18n.DuskErrorText

/**
 * 一条待播放媒体。
 *
 * @param uri 媒体地址，支持渐进式 MP4、HLS（`.m3u8`）与 DASH（`.mpd`）。
 * @param title 可选标题，仅用于宿主展示，不参与播放。
 * @param headers 透传到请求的附加请求头，如 `Authorization`。
 */
data class DuskMediaItem(
    val uri: String,
    val title: String? = null,
    val headers: Map<String, String> = emptyMap(),
) {
    init {
        require(uri.isNotBlank()) {
            DuskErrorText.resolveKey("dusk_error_media_uri_must_not_blank")
        }
    }
}
