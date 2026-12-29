/**
 * @projectName com.lzq.dusk.ui.component.glass
 * @author Lzq
 * @date : Created by Lzq on 2026/12/16 15:00
 * @version 2.9.0
 * @description: 自研玻璃绘制与独立背景采样
 *
 * 背景和前景分层，模糊只作用于明确提供的背景，不模糊文字与图标。
 */
package com.lzq.dusk.ui.component.glass

import androidx.annotation.UiThread
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.token.*

private class Backdrop(val layer: GraphicsLayer) {
    var origin by mutableStateOf(Offset.Zero)
    var ready by mutableStateOf(false)
}

private val LocalBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * 记录明确提供的背景，内容槽里的玻璃控件可以取样。
 *
 * @param modifier 外部尺寸及布局修饰符。
 * @param background 只包含背景图案或图片，不包含前景文字及玻璃控件。
 * @param content 前景内容，不会被递归录入背景。
 */
@UiThread
@Composable
fun DuskGlassBackdrop(
    modifier: Modifier = Modifier,
    background: @Composable BoxScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val capture = duskGlassUsesBackdrop(Build.VERSION.SDK_INT, LocalView.current.isHardwareAccelerated, true, duskReducedMotion(), duskThemeGlassPolicy())
    if (!capture) {
        Box(modifier) {
            Box(Modifier.matchParentSize(), content = background)
            CompositionLocalProvider(LocalBackdrop provides null) { content() }
        }
        return
    }
    val layer = rememberGraphicsLayer()
    val backdrop = remember(layer) { Backdrop(layer) }
    Box(modifier) {
        Box(Modifier.matchParentSize().onGloballyPositioned { backdrop.origin = it.positionInWindow() }
            .drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
                if (!backdrop.ready) backdrop.ready = true
            }, content = background)
        CompositionLocalProvider(LocalBackdrop provides backdrop) { content() }
    }
}

/**
 * 绘制玻璃填充、折射感高光及细边缘，保留调用方的点击、焦点与语义。
 *
 * @param material 材质类型，默认磨砂。
 * @param shape 外轮廓，默认沿用主题大圆角。
 * @param elevated 是否绘制软阴影；长列表建议关闭。
 */
@UiThread
@Composable
fun Modifier.duskGlass(
    material: DuskGlassMaterial = DuskGlassMaterial.FROSTED,
    shape: Shape = duskThemeTokens().shapes.material.large,
    elevated: Boolean = false,
): Modifier = duskGlass(duskThemeGlassColors(material), shape, elevated)

/** 使用已解析的玻璃颜色绘制，避免调用方重复执行对比度搜索。 */
@UiThread
@Composable
internal fun Modifier.duskGlass(
    colors: DuskGlassColors,
    shape: Shape,
    elevated: Boolean,
): Modifier {
    val policy = duskThemeGlassPolicy()
    val glass = duskThemeTokens().glass
    val backdrop = LocalBackdrop.current
    val live = duskGlassUsesBackdrop(Build.VERSION.SDK_INT, LocalView.current.isHardwareAccelerated, backdrop != null, duskReducedMotion(), policy)
    val sampled = if (live) rememberGraphicsLayer() else null
    var origin by remember { mutableStateOf(Offset.Zero) }
    val shadow = if (elevated) Modifier.shadow(colors.elevation, shape, clip = false, ambientColor = colors.shade, spotColor = colors.shade) else Modifier
    return then(shadow).clip(shape).then(
        if (live) Modifier.onGloballyPositioned { origin = it.positionInWindow() } else Modifier,
    ).drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val edge = Brush.linearGradient(listOf(colors.rim, colors.shade, colors.rim.copy(alpha = colors.rim.alpha * 0.5f)), end = Offset(size.width, size.height))
        val highlight = Brush.linearGradient(listOf(Color.White.copy(alpha = glass.highlightWhiteAlpha), Color.Transparent, Color.Black.copy(alpha = glass.highlightBlackAlpha)), end = Offset(size.width * 0.7f, size.height))
        sampled?.renderEffect = BlurEffect(glass.blurRadius.toPx(), glass.blurRadius.toPx(), TileMode.Clamp)
        onDrawWithContent {
            if (sampled != null && backdrop != null && backdrop.ready) {
                sampled.record {
                    val delta = backdrop.origin - origin
                    translate(delta.x, delta.y) { drawLayer(backdrop.layer) }
                }
                drawLayer(sampled)
            }
            drawOutline(outline, colors.fill)
            if (!policy.highContrast) drawOutline(outline, highlight)
            drawContent()
            drawOutline(outline, edge, style = Stroke(glass.edgeWidth.toPx()))
        }
    }
}

/**
 * 给已有交互源增加按压膨胀；不新增手势接收器，也不改变触控布局尺寸。
 *
 * @param interactionSource 与实际点击控件共享的交互源。
 * @param enabled 禁用和加载时关闭膨胀。
 */
@UiThread
@Composable
fun Modifier.duskPressEffect(interactionSource: MutableInteractionSource, enabled: Boolean = true): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val reduced = duskReducedMotion()
    val scale by animateFloatAsState(if (pressed && enabled && !reduced) duskThemeTokens().glass.pressScale else 1f, duskThemeTokens().motion.press.spec(reduced), label = "DuskPress")
    return graphicsLayer { scaleX = if (reduced) 1f else scale; scaleY = if (reduced) 1f else scale }
}
