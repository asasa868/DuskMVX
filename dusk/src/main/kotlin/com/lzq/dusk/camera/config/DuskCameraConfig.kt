/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:26
 * @version 2.3.0
 * @description: 相机能力配置与冻结选项
 *
 * 宿主在初始化配置块里通过 `install(CameraPlugin) { ... }` 微调；配置只在插件
 * 安装期读取一次并冻结为 [DuskCameraOptions]，安装动作不绑定相机、不申请权限。
 */
package com.lzq.dusk.camera.config

import com.lzq.dusk.core.i18n.DuskErrorText
import java.util.concurrent.Executor

/** 录像的目标画质，实际生效值会按设备能力降级。 */
enum class DuskVideoQuality {
    /** 标清 480p。 */
    SD,

    /** 高清 720p。 */
    HD,

    /** 全高清 1080p。 */
    FHD,

    /** 超高清 2160p。 */
    UHD,
}

/**
 * `dusk.camera` 插件配置。
 *
 * 未显式赋值的项使用安全默认值：照片质量 95、录像 720p、
 * 分析线程由框架按需创建并在释放时回收。
 */
class DuskCameraConfig {
    /** 照片 JPEG 质量，取值 1–100，默认 95。 */
    var photoQuality: Int = DEFAULT_PHOTO_QUALITY

    /** 录像目标画质，默认 720p；设备不支持时自动降级。 */
    var videoQuality: DuskVideoQuality = DuskVideoQuality.HD

    /** 帧分析使用的执行器，为空时框架创建单线程执行器并在释放时关闭。 */
    var analyzerExecutor: Executor? = null

    /** 冻结为不可变选项，参数非法时在安装期直接失败。 */
    internal fun snapshot(): DuskCameraOptions {
        require(photoQuality in MIN_PHOTO_QUALITY..MAX_PHOTO_QUALITY) {
            DuskErrorText.resolveKey(
                "dusk_error_camera_photo_quality_range",
                MIN_PHOTO_QUALITY,
                MAX_PHOTO_QUALITY,
                photoQuality,
            )
        }
        return DuskCameraOptions(
            photoQuality = photoQuality,
            videoQuality = videoQuality,
            analyzerExecutor = analyzerExecutor,
        )
    }

    companion object {
        /** 默认照片质量。 */
        const val DEFAULT_PHOTO_QUALITY: Int = 95

        /** 最小照片质量。 */
        const val MIN_PHOTO_QUALITY: Int = 1

        /** 最大照片质量。 */
        const val MAX_PHOTO_QUALITY: Int = 100
    }
}

/** 安装期冻结的相机选项。 */
internal data class DuskCameraOptions(
    val photoQuality: Int,
    val videoQuality: DuskVideoQuality,
    val analyzerExecutor: Executor?,
)
