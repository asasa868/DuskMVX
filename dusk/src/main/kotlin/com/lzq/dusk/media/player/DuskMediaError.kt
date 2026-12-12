/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 09:20
 * @version 2.3.0
 * @description: 播放错误统一分类
 *
 * 播放内核的细分错误码在包内映射为固定分类，宿主只按分类决定重试、降级或提示文案。
 */
package com.lzq.dusk.media.player

/** 播放失败的原因分类。 */
enum class DuskMediaError {
    /** 网络不可达、连接超时或 HTTP 状态异常。 */
    NETWORK,

    /** 解码器初始化失败或媒体格式超出设备能力。 */
    DECODER,

    /** DRM 授权、许可或设备证书异常。 */
    DRM,

    /** 来源非法或不可解析，如文件缺失、清单损坏、地址无权限。 */
    SOURCE,

    /** 其余未归类错误。 */
    UNKNOWN,
}
