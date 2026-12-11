/**
 * @projectName com.example.dusk.consumer22
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 21:25
 * @version 2.2.0
 * @description: 系统选图与逐应用语言示例
 *
 * Photo Picker 只使用系统契约，不申请任何存储权限；逐应用语言在 API 33 及以上写入
 * `LocaleManager`，低版本写进程默认语言并持久化，重建后由外观控制器恢复。
 */
package com.example.dusk.consumer22

import android.net.Uri
import androidx.compose.runtime.Composable
import com.lzq.dusk.Dusk
import com.lzq.dusk.compose.media.DuskMediaType
import com.lzq.dusk.compose.media.DuskPhotoPicker
import com.lzq.dusk.compose.media.DuskPhotoPickerLauncher
import kotlinx.coroutines.flow.StateFlow

// region snippet:media.photo-picker
/** 单选封面：系统 Photo Picker，不申请 READ_MEDIA_* 或 READ_EXTERNAL_STORAGE。 */
@Composable
fun rememberCoverPicker(onPicked: (List<Uri>) -> Unit): DuskPhotoPickerLauncher =
    DuskPhotoPicker.rememberLauncher(maxItems = 1, mediaType = DuskMediaType.Image, onResult = onPicked)

/** 多选配图：数量上限交给系统选择器，结果已在框架侧截断到 maxItems。 */
@Composable
fun rememberGalleryPicker(onPicked: (List<Uri>) -> Unit): DuskPhotoPickerLauncher =
    DuskPhotoPicker.rememberLauncher(
        maxItems = 9,
        mediaType = DuskMediaType.ImageAndVideo,
        onResult = onPicked,
    )
// endregion

// region snippet:locale.app-locales
/** 设置逐应用语言：第一个元素是界面主语言。 */
fun switchToChinese() = Dusk.setAppLocales(listOf("zh-CN", "en"))

/** 传空列表恢复跟随系统。 */
fun followSystemLocale() = Dusk.setAppLocales(emptyList())

/** 当前生效语言列表，可直接绑定到设置页。 */
val currentAppLocales: StateFlow<List<String>>
    get() = Dusk.appLocales
// endregion
