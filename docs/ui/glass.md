# 玻璃组件主题

`dusk-ui` 的玻璃能力分为两层：`DuskGlassTheme` 控制标准组件是否采用玻璃外观，`DuskGlassPolicy`、`DuskGlassBackdrop` 与绘制修饰符控制静态材质和实时背景采样。2.10.0 默认不开启任何玻璃组件外观。

## `DuskGlassTheme` 显式 opt-in

```kotlin
import androidx.compose.runtime.Composable
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.theme.DuskGlassTheme
import com.lzq.dusk.ui.theme.DuskTheme

@Composable
fun GlassSurfaceAction() {
    DuskTheme {
        DuskGlassTheme {
            DuskButton(text = "Continue", onClick = {})
        }
    }
}
```

- 未包裹 `DuskGlassTheme` 时，标准组件使用不透明中性表面，不绘制玻璃填充、高光、阴影或玻璃按压膨胀。
- `DuskGlassTheme(enabled = true)` 显式启用；`DuskGlassTheme(enabled = false)` 显式关闭。
- 嵌套调用由最内层决定。`DuskTheme`、`DuskUiTheme` 和 `DuskBrandTheme` 不会重置当前玻璃开关。
- 手动调用 `Modifier.duskGlass` 或 `Modifier.duskPressEffect` 不受 `DuskGlassTheme` 开关影响。

嵌套关闭示例：

```kotlin
import androidx.compose.runtime.Composable
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.display.DuskCard
import com.lzq.dusk.ui.theme.DuskGlassTheme

@Composable
fun MixedSurfaces() {
    DuskGlassTheme {
        DuskCard {
            DuskButton(text = "Glass", onClick = {})
        }
        DuskGlassTheme(enabled = false) {
            DuskCard {
                DuskButton(text = "Plain nested", onClick = {})
            }
        }
    }
}
```

## 材质

`DuskGlassMaterial` 位于 `com.lzq.dusk.ui.token`：

| 材质 | 默认透明度（亮 / 暗） | 典型用途 |
| --- | --- | --- |
| `CLEAR` | 0.72 / 0.76 | 次级按钮、图标按钮、未选中的标签与列表项 |
| `FROSTED` | 0.88 / 0.90 | 输入框、导航条、底部操作栏与提示 |
| `TINTED` | 0.94 | 主按钮、选中项、评分与强调操作 |
| `THICK` | 0.97 | 卡片、浮层、弹窗与底部弹层 |

标准组件在显式 `DuskGlassTheme` 下会选用相应材质，例如主按钮用 `TINTED`、次按钮用 `CLEAR`、输入框用 `FROSTED`、卡片用 `THICK`，底部操作栏和底部导航用 `FROSTED`，顶部标签和顶栏使用 `CLEAR`。默认关闭玻璃时这些组件回到中性不透明表面。

## 颜色与可读性

`duskGlassColors(material, scheme, highContrast = false)` 返回 `DuskGlassColors`：

```kotlin
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.duskGlassColors

@Composable
fun GlassColors() = duskGlassColors(
    material = DuskGlassMaterial.FROSTED,
    scheme = MaterialTheme.colorScheme,
    highContrast = false,
)
```

`DuskGlassColors` 包含 `fill`、`content`、`rim`、`shade` 和 `elevation`。生成器会：

- 根据亮暗表面选择基础透明填充；
- 检验内容色在白/黑极端背景及高光叠加后的对比度，普通模式至少 4.5:1；
- 高对比模式使用不透明填充，并以 7:1 为目标；
- 在内容色无法满足条件时自动调整到黑/白及更实的填充；
- 主题基色或首选内容色透明时抛出 `IllegalArgumentException`。

自定义玻璃内容应使用 `DuskGlassColors.content`，不要直接把任意宿主文字色放到玻璃填充上。

## 策略与降级

`DuskGlassPolicy` 的默认值为：

```kotlin
data class DuskGlassPolicy(
    val effectsEnabled: Boolean = false,
    val scrolling: Boolean = false,
    val highContrast: Boolean = false,
)
```

宿主通过 `LocalDuskGlassPolicy` 提供策略：

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.lzq.dusk.ui.token.DuskGlassPolicy
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy

@Composable
fun GlassHost(scrolling: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalDuskGlassPolicy provides DuskGlassPolicy(
            effectsEnabled = true,
            scrolling = scrolling,
        ),
        content = content,
    )
}
```

`duskGlassUsesBackdrop(apiLevel, hardwareAccelerated, hasBackdrop, reducedMotion, policy)` 只有在以下条件全部满足时才启用实时背景采样：

- `apiLevel >= 31`；
- 硬件加速开启；
- 位于 `DuskGlassBackdrop` 提供的前景内容中；
- `effectsEnabled = true`；
- 未滚动、未高对比、未减少动效。

任意条件不满足时，`duskGlass` 仍绘制静态半透明填充、边缘高光和阴影，但不会读取或模糊背景。默认 `effectsEnabled = false`，因此普通页面只得到静态材质。

## `DuskGlassBackdrop`

需要实时背景采样时，用小范围 `DuskGlassBackdrop` 把背景层和前景控件分开：

```kotlin
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.glass.DuskGlassBackdrop
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.token.DuskGlassMaterial

@Composable
fun GlassPreview() {
    DuskGlassBackdrop(
        modifier = Modifier.size(240.dp),
        background = {
            Box(Modifier.fillMaxSize().background(Color(0xFF4C7DFF)))
        },
        content = {
            Box(Modifier.size(120.dp).duskGlass(DuskGlassMaterial.FROSTED))
        },
    )
}
```

约束：

- `background` 只放背景图案、图片或颜色，不放前景文字和玻璃控件；
- 内容槽承载前景，玻璃控件的背景采样不会递归捕获自身；
- 模糊只作用于背景取样层，文字和图标始终绘制在清晰前景；
- 长列表不要把 `DuskGlassBackdrop` 扩展到大面积滚动内容；用 `DuskGlassPolicy.scrolling` 触发静态降级。

## 手动玻璃修饰符

`Modifier.duskGlass(material = DuskGlassMaterial.FROSTED, shape = DuskShapes.large, elevated = false)` 为任意自绘容器添加静态或实时玻璃外观，并保留原有点击、焦点和语义。它不增加手势接收器，也不改变布局尺寸。

`Modifier.duskPressEffect(interactionSource, enabled = true)` 读取已有交互源的按下状态，在非减少动效时把绘制比例放大到 1.035；它不改变触控尺寸，也不替代点击处理。

```kotlin
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.token.DuskGlassMaterial

@Composable
fun ManualGlassButton(onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(120.dp, 48.dp)
            .duskPressEffect(source)
            .duskGlass(DuskGlassMaterial.CLEAR)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
    )
}
```

## 版本与制品边界

- `DuskGlassTheme`、`DuskGlassMaterial`、`DuskGlassPolicy`、`DuskGlassColors`、`DuskGlassBackdrop` 和两个手动修饰符都在 `dusk-ui` 内，不新增独立皮肤制品。
- 仓库没有 `dusk-ui-skin`，也没有第二套 UI 发布坐标；边界检查脚本会拒绝新增该类配置。
- 2.10.0 发布前，本文的坐标与源码联调口径见[验证与截图](verification.md)；2.9 的暮光玻璃外观不是 2.10 默认行为，恢复方式见[迁移指南](../dusk-2.10-upgrade-from-2.9.zh-CN.md)。
