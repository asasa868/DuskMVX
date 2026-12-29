/**
 * @projectName com.lzq.dusk.ui.token
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 09:20"
 * @version 2.11.0
 * @description 整套令牌与作用域读取入口
 *
 * 使用不可变结构保存主题输入，供运行时解析与后续设计快照共用。
 */
package com.lzq.dusk.ui.token

import androidx.annotation.UiThread
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocal
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.concurrent.atomic.AtomicReference

/** 六类结构化令牌的不可变集合，各参数默认为同源默认集合。 */
@Immutable
data class DuskTokenSet(
    val shapes: DuskShapeTokens = DuskShapeTokens.Default,
    val spacing: DuskSpacingTokens = DuskSpacingTokens.Default,
    val density: DuskDensityTokens = DuskDensityTokens.Default,
    val typography: DuskTypographyTokens = DuskTypographyTokens.Default,
    val motion: DuskMotionTokens = DuskMotionTokens.Default,
    val glass: DuskGlassTokens = DuskGlassTokens.Default,
) {
    companion object {
        /** 无皮肤作用域时使用的完整只读默认令牌。 */
        val Default = DuskTokenSet()
    }
}

internal val LocalDuskResolvedTokens = staticCompositionLocalOf { DuskTokenSet.Default }

// 仅绑定一次只读键，不保存任何宿主的策略值。未加载主题选项时直接使用玻璃策略。
private val glassPolicyKey = AtomicReference<CompositionLocal<DuskGlassPolicy>>(LocalDuskGlassPolicy)

internal fun bindDuskGlassPolicy(key: CompositionLocal<DuskGlassPolicy>) {
    check(glassPolicyKey.compareAndSet(LocalDuskGlassPolicy, key)) {
        resolveDuskUiError(null, "dusk_ui_error_tokens_glass_policy_read_key_already_bound")
    }
}

@UiThread
@Composable
internal fun duskThemeGlassPolicy(): DuskGlassPolicy = glassPolicyKey.get().current

/**
 * 读取最近主题作用域中解析后的整套令牌。
 * @return 当前皮肤令牌，无皮肤时为默认集合。
 */
@UiThread
@Composable
fun duskThemeTokens(): DuskTokenSet = LocalDuskResolvedTokens.current

/**
 * 按当前皮肤参数、最终配色及高对比策略解析玻璃颜色。
 * 输入不变时复用同一解析结果，避免相邻组件重复计算对比度搜索。
 * @param material 材质类型，默认为磨砂。
 * @return 与当前绘制参数一致的填充、内容、边缘及高度。
 * @throws IllegalArgumentException 当前材质无法满足固定可读性约束时抛出。
 */
@UiThread
@Composable
fun duskThemeGlassColors(material: DuskGlassMaterial = DuskGlassMaterial.FROSTED): DuskGlassColors {
    val scheme = MaterialTheme.colorScheme
    val policy = duskThemeGlassPolicy()
    val glass = duskThemeTokens().glass
    return remember(material, scheme, policy.highContrast, glass) {
        resolveDuskGlassColors(material, scheme, policy.highContrast, glass)
    }
}

