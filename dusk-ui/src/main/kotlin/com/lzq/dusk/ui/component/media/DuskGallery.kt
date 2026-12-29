/**
 * @projectName com.lzq.dusk.ui.component.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 16:40
 * @version 2.10.0
 * @description: 图片查看器与滑动画廊
 *
 * 根据实际可视尺寸请求图片，加载、重试与缩放状态按页隔离。翻页按钮跟随布局方向。
 */
package com.lzq.dusk.ui.component.media

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.lzq.dusk.core.image.DuskImageSource
import com.lzq.dusk.ui.R
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.component.button.DuskIconButton
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.component.feedback.DuskEmptyState
import com.lzq.dusk.ui.component.feedback.DuskErrorState
import com.lzq.dusk.ui.component.feedback.DuskLoading
import com.lzq.dusk.ui.icon.DuskIcons
import com.lzq.dusk.ui.token.duskReducedMotion
import com.lzq.dusk.ui.token.resolveDuskUiError
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** 图片来源与读屏描述。内容变更但来源不变时，宿主可更新缓存键。 */
data class DuskGalleryImage(val source: String, val contentDescription: String, val cacheKey: String = source) {
    init {
        require(contentDescription.isNotBlank()) {
            resolveDuskUiError(null, "dusk_ui_error_gallery_provide_image_description")
        }
    }
}

/** 单张图片查看器。空图片展示空态，保存与分享均使用加载后的完整位图。 */
@UiThread
@Composable
fun DuskImageViewer(image: DuskGalleryImage?, loader: DuskImageSource, modifier: Modifier = Modifier) {
    DuskGallery(listOfNotNull(image), loader, modifier)
}

/**
 * 横向滑动画廊。初始页从零计数并限制在有效范围；原始比例下单指翻页，放大后单指拖动。
 *
 * 宿主可用修饰符约束高度。在纵向滚动容器中默认高 420 个密度无关像素。
 * 加载器须能从主线程安全调用，耗时解码由加载器切换线程，位图所有权仍属于加载器。
 */
@UiThread
@Composable
fun DuskGallery(
    images: List<DuskGalleryImage>,
    loader: DuskImageSource,
    modifier: Modifier = Modifier,
    initialPage: Int = 0,
) {
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (images.isEmpty()) {
            DuskEmptyState(stringResource(R.string.dusk_ui_gallery_empty))
            return@BoxWithConstraints
        }
        val height = if (constraints.hasBoundedHeight) maxHeight else 420.dp
        val pager = rememberPagerState(initialPage.coerceIn(images.indices)) { images.size }
        val scope = rememberCoroutineScope()
        val reduced = duskReducedMotion()
        Column(Modifier.fillMaxWidth().height(height)) {
            if (images.size > 1) {
                GalleryNavigation(pager.currentPage.coerceIn(images.indices), images.size) { target ->
                    scope.launch {
                        if (reduced) pager.scrollToPage(target) else pager.animateScrollToPage(target)
                    }
                }
            }
            HorizontalPager(state = pager, modifier = Modifier.weight(1f), userScrollEnabled = images.size > 1) { page ->
                val image = images[page]
                key(image, loader) { GalleryPage(image, loader) }
            }
        }
    }
}

@UiThread
@Composable
private fun GalleryNavigation(index: Int, count: Int, move: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = duskThemeTokens().density.row).padding(horizontal = duskThemeTokens().spacing.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        DuskIconButton(DuskIcons.ArrowBack, stringResource(R.string.dusk_ui_gallery_prev), { move(index - 1) }, enabled = index > 0)
        DuskText(
            text = stringResource(R.string.dusk_ui_gallery_page, index + 1, count),
            modifier = Modifier.weight(1f, fill = false).padding(horizontal = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        DuskIconButton(DuskIcons.ArrowForward, stringResource(R.string.dusk_ui_gallery_next), { move(index + 1) }, enabled = index < count - 1)
    }
}

@UiThread
@Composable
private fun GalleryPage(image: DuskGalleryImage, loader: DuskImageSource) {
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var attempt by remember { mutableIntStateOf(0) }
    var bitmap by remember(viewport, attempt) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(viewport, attempt) { mutableStateOf(false) }
    LaunchedEffect(viewport, attempt) {
        if (viewport.width == 0 || viewport.height == 0) return@LaunchedEffect
        try {
            bitmap = loader.read(image.source, viewport.width, viewport.height, image.cacheKey)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    val ready = bitmap
    val transform = remember(ready, viewport) {
        ready?.let { GalleryTransform(viewport, IntSize(it.width, it.height)) }
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().weight(1f).onSizeChanged { viewport = it }
                .clip(duskThemeTokens().shapes.material.large).background(MaterialTheme.colorScheme.surfaceContainerLow).clipToBounds(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                ready != null && transform != null -> GalleryPicture(ready, image.contentDescription, transform)
                failed -> DuskErrorState(
                    stringResource(R.string.dusk_ui_gallery_failed),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    retryText = stringResource(R.string.dusk_ui_gallery_retry),
                    onRetry = { attempt++ },
                )
                else -> DuskLoading(text = stringResource(R.string.dusk_ui_gallery_loading))
            }
        }
        // 始终保留操作栏的测量高度，避免加载成功后可视尺寸变化触发重复请求。
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = duskThemeTokens().spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.sm)) {
            val zoom = if ((transform?.scale ?: 1f) > 1f) R.string.dusk_ui_gallery_reset else R.string.dusk_ui_gallery_zoom
            GalleryButton(stringResource(zoom), enabled = transform != null) { transform?.toggle() }
            if (ready != null) {
                GalleryExport(ready)
            } else {
                GalleryButton(stringResource(R.string.dusk_ui_gallery_save), enabled = false) {}
                GalleryButton(stringResource(R.string.dusk_ui_gallery_share), enabled = false) {}
            }
        }
    }
}

@UiThread
@Composable
internal fun GalleryButton(label: String, enabled: Boolean, action: () -> Unit) {
    DuskButton(text = label, onClick = action, enabled = enabled, variant = DuskButtonVariant.SECONDARY,
        modifier = Modifier.sizeIn(minWidth = duskThemeTokens().density.minimumTouch, minHeight = duskThemeTokens().density.minimumTouch))
}

@UiThread
@Composable
private fun GalleryPicture(bitmap: Bitmap, description: String, transform: GalleryTransform) {
    val scaleText = stringResource(R.string.dusk_ui_gallery_scale, (transform.scale * 100).roundToInt())
    val step = transform.viewport
    fun move(label: String, delta: Offset) = CustomAccessibilityAction(label) {
        val previous = transform.offset
        transform.transform(Offset.Zero, 1f, delta)
        transform.offset != previous
    }
    val actions = if (transform.scale > 1f) listOf(
        move(stringResource(R.string.dusk_ui_gallery_left), Offset(-step.width / 4f, 0f)),
        move(stringResource(R.string.dusk_ui_gallery_right), Offset(step.width / 4f, 0f)),
        move(stringResource(R.string.dusk_ui_gallery_up), Offset(0f, -step.height / 4f)),
        move(stringResource(R.string.dusk_ui_gallery_down), Offset(0f, step.height / 4f)),
    ) else emptyList()
    Image(
        bitmap = remember(bitmap) { bitmap.asImageBitmap() },
        contentDescription = description,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize().galleryGestures(transform).semantics {
            stateDescription = scaleText
            customActions = actions
        }.graphicsLayer {
            scaleX = transform.scale
            scaleY = transform.scale
            translationX = transform.offset.x
            translationY = transform.offset.y
        },
    )
}
