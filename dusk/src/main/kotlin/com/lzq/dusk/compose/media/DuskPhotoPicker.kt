/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:50
 * @version 2.2.0
 * @description: 系统 Photo Picker 配方
 *
 * 只使用 `ActivityResultContracts.PickVisualMedia`，不申请任何存储权限；
 * 返回的 `content://` 授权只在本次读取有效，需要长期访问时由宿主显式
 * `takePersistableUriPermission`，框架不代为持久化。
 */
package com.lzq.dusk.compose.media

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.MainThread
import androidx.annotation.UiThread
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier

/** 可选择的媒体类型。 */
enum class DuskMediaType {
    /** 只选图片。 */
    Image,

    /** 只选视频。 */
    Video,

    /** 图片与视频混合。 */
    ImageAndVideo,
}

/**
 * 系统 Photo Picker 启动器。
 *
 * 由 [DuskPhotoPicker.rememberLauncher] 创建，在用户交互中调用 [launch]。
 */
class DuskPhotoPickerLauncher internal constructor(
    private val onLaunch: () -> Unit,
) {
    /** 打开系统选择器。 */
    @MainThread
    fun launch() = onLaunch()
}

/** 系统 Photo Picker 入口。 */
object DuskPhotoPicker {
    /**
     * 创建并记住一个系统 Photo Picker 启动器。
     *
     * @param maxItems 最大选择数量；小于等于 1 时使用单选契约，多选时交给系统限制上限。
     * @param mediaType 可选媒体类型。
     * @param onResult 结果回调；取消时返回空列表。
     */
    @UiThread
    @Composable
    fun rememberLauncher(
        maxItems: Int = 1,
        mediaType: DuskMediaType = DuskMediaType.ImageAndVideo,
        onResult: (List<Uri>) -> Unit,
    ): DuskPhotoPickerLauncher {
        val plan = remember(maxItems, mediaType) { DuskPhotoPickerPlan.of(maxItems, mediaType) }
        val latestOnResult = rememberUpdatedState(onResult)
        val launcher = if (plan.multiple) {
            rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(plan.maxItems)) { uris ->
                latestOnResult.value(multiplePickResult(uris, plan.maxItems))
            }
        } else {
            rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                latestOnResult.value(singlePickResult(uri))
            }
        }
        return remember(launcher, plan) {
            DuskPhotoPickerLauncher { launcher.launch(plan.request) }
        }
    }
}

/**
 * 嵌入式 Photo Picker 接线点。
 *
 * 截至 2.2.0，Google Maven 上 `androidx.photopicker:photopicker-embedded` 只有
 * `1.0.0-alpha03` 与 `1.0.0-beta01`，没有稳定版本，因此本框架不引入该依赖；
 * 该函数直接回退到系统选择器，返回的启动器与 [DuskPhotoPicker.rememberLauncher] 完全等价。
 * 稳定版发布后在此接入嵌入式实现，函数签名保持不变。
 *
 * @param modifier 预留给嵌入式容器；回退实现不渲染任何内容。
 * @param maxItems 最大选择数量。
 * @param mediaType 可选媒体类型。
 * @param onResult 结果回调。
 */
@UiThread
@Composable
fun DuskEmbeddedPhotoPicker(
    modifier: Modifier = Modifier,
    maxItems: Int = 1,
    mediaType: DuskMediaType = DuskMediaType.ImageAndVideo,
    onResult: (List<Uri>) -> Unit,
): DuskPhotoPickerLauncher {
    // 回退路径不占用布局空间，modifier 保留给未来的嵌入式容器。
    androidx.compose.foundation.layout.Box(modifier)
    return DuskPhotoPicker.rememberLauncher(maxItems = maxItems, mediaType = mediaType, onResult = onResult)
}

/** 嵌入式 Photo Picker 的可用性结论，供宿主诊断与降级判断。 */
object DuskEmbeddedPhotoPickerSupport {
    /** 评估过的最高版本。 */
    const val EVALUATED_VERSION: String = "1.0.0-beta01"

    /** 当前是否可用嵌入选图；稳定版引入前恒为 false。 */
    const val IS_AVAILABLE: Boolean = false
}

/** 选择计划：把公开参数收敛为契约需要的单选/多选与请求。 */
internal data class DuskPhotoPickerPlan(
    val multiple: Boolean,
    val maxItems: Int,
    val mediaType: DuskMediaType,
) {
    /** 传给系统契约的请求。 */
    val request: PickVisualMediaRequest get() = PickVisualMediaRequest(mediaType.toVisualMediaType())

    companion object {
        /** 生成计划：数量至少为 1，大于 1 时走多选契约。 */
        fun of(maxItems: Int, mediaType: DuskMediaType): DuskPhotoPickerPlan {
            val count = maxItems.coerceAtLeast(1)
            return DuskPhotoPickerPlan(multiple = count > 1, maxItems = count, mediaType = mediaType)
        }
    }
}

/** 单选契约的结果归一化：取消时为空列表。 */
internal fun singlePickResult(uri: Uri?): List<Uri> = listOfNotNull(uri)

/** 多选契约的结果归一化：防御性截断到上限。 */
internal fun multiplePickResult(uris: List<Uri>, maxItems: Int): List<Uri> = uris.take(maxItems)

/** 公开媒体类型到系统契约类型的映射。 */
internal fun DuskMediaType.toVisualMediaType(): ActivityResultContracts.PickVisualMedia.VisualMediaType = when (this) {
    DuskMediaType.Image -> ActivityResultContracts.PickVisualMedia.ImageOnly
    DuskMediaType.Video -> ActivityResultContracts.PickVisualMedia.VideoOnly
    DuskMediaType.ImageAndVideo -> ActivityResultContracts.PickVisualMedia.ImageAndVideo
}
