# 2.6 进阶组件、表单与视觉回归

> 本文保留 2.6 已发布组件与表单说明。2.10.0 起视觉测试宿主迁至示例内部模块，默认组件与主题口径见 [dusk-ui 文档](ui/README.md)和 [2.9 → 2.10 迁移指南](dusk-2.10-upgrade-from-2.9.zh-CN.md)。

沿用[基础组件与七个页面模板](dusk-2.5-ui.zh-CN.md)。在暮光阅读的组件画廊打开“阅读计划”或“表单页”，可对照[示例源码](../examples/wanandroid/app/src/main/java/com/example/duskmvx/wanandroid/AdvancedGallery.kt)逐项操作。只使用主库的项目按[升级指南](dusk-2.6-upgrade-from-2.5.zh-CN.md)选用界面库。

## 选择、反馈与操作

| 场景 | 入口与宿主职责 |
| --- | --- |
| 提醒日期与时间 | `DuskDatePicker` 和 `DuskTimePicker` 分别接收 `LocalDate`、`LocalTime`。确认后再更新宿主值，取消保留原值。 |
| 分类路径 | 用 `DuskChoice` 的 `children` 表示下级，给 `DuskCascadePicker` 传入标识列表。选择上级后用回调返回的新路径整体替换旧路径，避免保留原分支的下级。 |
| 步骤与评分 | `DuskStepper` 的索引从零开始，宿主决定能否跳步。`DuskRating` 默认最高五星，零表示未评，给每个分值提供本地化名称。 |
| 说明与通知 | `DuskAccordion` 由宿主控制展开状态。`DuskTooltip` 按需显示说明。`DuskBanner` 支持附加操作，并将更新标记为礼貌播报。 |
| 操作入口 | `DuskDropdownMenu` 和 `DuskBottomActionBar` 共用 `DuskAction`，按业务状态设置可用性。底部操作在宽度不足时换行。 |
| 图片 | 宿主选图并提供 `Uri`。`DuskUpload` 在无来源或传输中禁用，宿主在 `transfer` 里处理压缩和传输，在 `onError` 里反馈失败。示例用 `DuskImages.compress` 写入本机缓存，未连接远程服务。`DuskImageGrid` 只展示前九项，图片加载、替代文本和选择数量由宿主控制。 |

## 多类型列表与排序

在 `LazyColumn` 中用 [duskGroupedItems](../dusk-ui/src/main/kotlin/com/lzq/dusk/ui/component/list/DuskListRows.kt) 渲染连续同组的条目。先按业务需要排序，再提供全局稳定唯一的 `key` 和表示布局种类的 `type`。同名组被其他组隔开时会分别出现标题。

用 `DuskActionRow` 包裹可移动行，传入组内索引和总行数。长按拖动按行高换算目标位置，向起始侧滑动达到半行宽时触发侧滑操作，布局方向反转时手势一起反转。宿主在 `onMove` 和 `onSwipe` 中更新数据。为上移、下移和侧滑提供本地化操作名，读屏用户也能在操作菜单中选择可用动作。

## 表单校验与首错焦点

在主线程创建 [DuskFormController](../dusk-ui/src/main/kotlin/com/lzq/dusk/ui/form/DuskFormController.kt)，用 `remember` 跨重组保留它。按阅读顺序一次注册所有字段，含暂未滚入屏幕的字段。空键、重复键与更新未知字段会抛出异常。下面这段来自示例的 `NoteForm`，`modifier` 和 `close` 由外层页面提供。

<!-- snippet:begin id=gallery.noteForm source=examples/wanandroid/app/src/main/java/com/example/duskmvx/wanandroid/AdvancedGallery.kt -->
```kotlin
val form = remember {
    DuskFormController().apply {
        register("title", "", DuskFormRule.required("请输入标题"), DuskFormRule.matches(Regex(".{2,40}"), "标题需要二至四十字"))
        register("body", "", DuskFormRule.required("请输入正文"))
    }
}
val title = remember { FocusRequester() }
val body = remember { FocusRequester() }
var saved by remember { mutableStateOf("") }
DuskFormPageScaffold("表单页", "提交", onSubmit = {
    if (!form.submit { saved = it.getValue("title") }) {
        saved = ""
        if (form.firstInvalid == "title") title.requestFocus() else body.requestFocus()
    }
}, modifier = modifier, onBack = close, backContentDescription = "返回") {
    Column(Modifier.semantics { isTraversalGroup = true }, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        DuskFormField(form, "title", "标题", Modifier.fillMaxWidth().focusRequester(title))
        DuskFormField(form, "body", "正文", Modifier.fillMaxWidth().focusRequester(body), singleLine = false)
    }
    if (saved.isNotEmpty()) DuskBanner("已提交《$saved》")
}
```
<!-- snippet:end id=gallery.noteForm -->

`update` 只校验当前字段，按规则顺序保留第一条错误。`required` 拒绝空白，`matches` 要求整串匹配，自定义规则通过时返回 `null`。`submit` 重验所有字段，空表单或有错误时返回 `false`，通过时交给回调一份独立快照。`firstInvalid` 按注册顺序定位首错，宿主负责滚动和请求焦点。草稿若需跨进程恢复，另存字段值并在注册时传入初值。

## 品牌色与无障碍

用 `DuskBrandTheme(seed, dark) { … }` 包裹页面，省略 `dark` 时跟随系统。需要复用两套配色时读取 `DuskBrandPalette(seed)` 的 `light` 和 `dark`。种子色须指定，计算时按不透明色处理。生成器会调整主色以适应背景，原始色值可能改变。[对比度测试](../dusk-ui/src/test/kotlin/com/lzq/dusk/ui/theme/DuskBrandThemeTest.kt) 覆盖八种种子色的亮暗方案，指定文字与状态配色至少为 4.5 比 1，轮廓与表面至少为 3 比 1。自定义覆盖色需要重新检查。

[组件测试](../dusk-ui/src/test/kotlin/com/lzq/dusk/ui/component/DuskAdvancedTest.kt) 检查单选角色、选中态、48 dp 触控区、折叠内容隐藏和列表的辅助操作。表单按注册顺序设置遍历索引，错误通过语义树暴露。[设备用例](../examples/wanandroid/app/src/androidTest/java/com/example/duskmvx/wanandroid/GalleryDeviceTest.kt) 检查首错焦点、有效提交、阿拉伯语从右向左布局和 0.85、2.0 倍字号。

`duskReducedMotion()` 观察系统动画时长倍率。倍率为零或宿主提供 `LocalDuskReducedMotion provides true` 时，骨架屏停用循环。宿主自定义动画也应读取这一值。自动断言覆盖宿主覆盖逻辑，尚未实测系统开关切换后的完整动效。TalkBack 连续单指遍历、实际播报内容及完整焦点顺序尚未验证，截图只能说明当时的可见状态。

## 检查和更新截图

[DuskVisualTest](../examples/wanandroid/ui-modules/src/test/java/com/example/duskmvx/wanandroid/ui/visual/DuskVisualTest.kt) 用 Robolectric 和 Roborazzi 固定系统版本 34、美国英语、中密度和 390 × 760 画面。2.10.0 起，通用组件与暮光阅读示例的 24 个场景统一放在示例内部视觉宿主，分别测亮色、暗色、从右向左、1.6 倍字号，共 96 张主基线。截图关闭动效。

1. 执行 `bash gradlew -p examples/wanandroid :ui-modules:testDebugUnitTest --tests '*DuskVisualTest'`。持续集成还核对每个文件名和零像素差异记录，失败时查看该模块的测试报告与差异图。
2. 设计确需变化时，在同一命令后加 `-PrecordDuskUi=true`。待审图位于 `examples/wanandroid/ui-modules/build/outputs/dusk-screenshots/`，录制不会更新已提交基线。
3. 逐张检查文本截断、方向、状态和对比度。确认后仅替换 [screenshots](../examples/wanandroid/ui-modules/src/test/screenshots/) 下对应图片。Linux 优先读取 `linux/` 内同名图，缺失时回退共享图。原生字体栅格差异按平台分别审核，保留零差异要求。
4. 去掉录制参数，重跑示例视觉宿主单测和 Linux 持续集成。确认四组配置齐全后再接受新基线。
