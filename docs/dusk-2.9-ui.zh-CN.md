# 2.9 玻璃材质与暮光阅读界面

> 本文记录 2.9.0 已发布的界面实现，保留历史设计与截图说明。2.10 开发线的默认组件改为 Foundation 自绘 Apple/HIG 风格、默认中性且无玻璃，请以 [dusk-ui 文档](ui/README.md)与[2.9 → 2.10 迁移指南](dusk-2.10-upgrade-from-2.9.zh-CN.md)为准；暮光示范见[暮光阅读示例](showcase/wanandroid/README.md)。

本页描述 2.9.0 的界面实现；2.9.0 已于 2026-12-19 发布，发布校验与公开制品摘要见[渠道记录](release.md#290--2026-12-19)。

界面库继续使用独立的 Dusk-ui 制品，版本与主库共用根目录的 PUBLISH_VERSION。既有 DuskTheme、DuskUiTheme、DuskBrandTheme 和组件调用保持兼容；主库不依赖界面库，本轮不增加第三方依赖。

## 设计与令牌

玻璃用于按钮、选择镜头、输入和浮层；正文、列表和大面板保持素净。四种材质分别为 DuskGlassMaterial.CLEAR、FROSTED、TINTED 和 THICK。材质统一定义填充、边缘高光、软阴影和内容色；颜色来自当前主题，品牌生成器、亮暗模式共用同一算法。

[DuskTypography](../dusk-ui/src/main/kotlin/com/lzq/dusk/ui/token/DuskTypography.kt) 定义系统字体与阅读行距，[DuskDensity](../dusk-ui/src/main/kotlin/com/lzq/dusk/ui/token/DuskDensity.kt) 区分 32/40dp 视觉高度和至少 48dp 的触控面积。行高是最小值，字号放大后允许增长。页面与卡片内边距分别使用 page 和 panel。

DuskMotion 的 press、travel、grow、settle 提供弹簧规格。传入 duskReducedMotion() 的结果后，减少动效会使用立即落定规格。库内按压只改变绘制比例，不压缩触控布局；取消按压会回到静止形态。

## 主题与可读性

在主题外通过 LocalDuskThemeOptions 提供 DuskThemeOptions。dynamicColor 默认关闭，开启后仅在 API31 以上使用系统动态色；低版本仍使用品牌配色。highContrast 为显式高对比选项，库也监听系统高对比文字设置。DuskBrandTheme 优先保持传入品牌种子。

duskGlassColors 返回 fill、content、rim、shade 和 elevation。自定义玻璃内容应使用其 content，避免直接采用宿主的任意文字色。颜色生成按黑白两种极端背景及高光叠加检验至少 4.5:1，高对比模式使用不透明填充并以 7:1 为目标。传入透明的主题基色或内容色会抛出参数异常，自定义主题应先保证这些颜色不透明。

## 背景模糊与降级

[duskGlass](../dusk-ui/src/main/kotlin/com/lzq/dusk/ui/component/glass/DuskGlassSurface.kt) 是绘制修饰符，保留原控件的点击、键盘、焦点和读屏语义。默认只绘制静态填充、渐变高光及边缘；这不是物理折射，不复制参考库的引擎或着色器。

需要真实背景模糊时，在小范围使用 DuskGlassBackdrop：background 插槽只提供背景图案或图片，content 插槽承载前景控件。背景被记录到独立图层，玻璃取样层应用模糊，文字和图标留在清晰前景。不要在背景插槽放入取样自身的玻璃，不要把模糊直接施加到文字上。

在 LocalDuskGlassPolicy 中明确提供 DuskGlassPolicy(effectsEnabled = true) 才能启用实时取样；默认关闭。宿主应把列表的 isScrollInProgress 映射到 scrolling。API26–30、软件绘制、没有背景容器、滚动、减少动效、高对比或关闭效果时，自动使用静态材质。API33 以上也不默认启用运行时着色器。

## 按钮组与展示样板

DuskButtonGroup 接收与菜单相同的 DuskAction 列表。组内动作共用一个玻璃体和按压源，各自保留独立的启用状态及回调；空列表不显示，窄屏允许横向滚动。相互独立的按钮至少留出 DuskSpacing.sm 的间距。

暮光阅读的“组件画廊”提供四材质样板、亮暗、从右向左、大字号、减少动效、高对比与实时背景开关。开关只影响当前画廊预览，不写入用户设置。普通页面从共享主题和控件继承视觉，不复制一套应用专用令牌。参考研究来自 liquid-glass 的材质层次、排版及交互动词；本实现为 Android Compose 自研。

## 验证

新增材质测试覆盖极端背景、品牌种子、高光合成与非法主题；策略测试覆盖系统版本、硬件、背景、滚动、减少动效和高对比条件。交互测试覆盖膨胀、取消、减少动效和禁用动作。实际执行与设备回归结果见[渠道记录](release.md#290--2026-12-19)；截图或构建成功不能代替完整交互、兼容性和性能验收。
