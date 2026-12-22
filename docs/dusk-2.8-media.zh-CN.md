# 2.8 媒体与系统体验

> 本文保留 2.8 已发布的媒体与系统组件说明。2.10 起 `DuskWidgetLink` 的颜色参数与 Glance 回退见[组件与页面模板](ui/components.md)，主题、玻璃与视觉宿主变化见[2.9 → 2.10 迁移指南](dusk-2.10-upgrade-from-2.9.zh-CN.md)。

## 运行示例

最低支持安卓 8。播放控件、扫码、通知、快捷方式和图片加载接口随 `:dusk` 提供。画廊与桌面组件需要同版本的 `:dusk-ui`。沿用 [WanApplication](../examples/wanandroid/app/src/main/java/com/example/duskmvx/wanandroid/WanApplication.kt) 的 DuskApplication 初始化，在应用启动时安装核心插件，媒体插件按需加载。相机、系统通知和桌面入口分别由使用它们的页面或接收器管理。

在仓库根目录运行 `bash gradlew -p examples/wanandroid -PduskPublicCoordinate= :app:assembleDebug`，安装调试包后打开「媒体体验」。[入口与操作](../examples/wanandroid/app/src/media28/java/com/example/duskmvx/wanandroid/MediaActivity.kt) 仅在清空公开坐标的源码调试变体中启用。默认示例验证已发布的 2.8.0。仅需验证编译时可把任务换成 `:app:compileDebugKotlin :app:compileDebugAndroidTestKotlin`。

## 图片加载与缓存

画廊只调用 `DuskImageSource.read`。宿主可直接实现这个挂起接口，或实现 [DuskImageLoader](../dusk/src/main/kotlin/com/lzq/dusk/media/image/DuskImageLoader.kt) 的 `load(request)`，两者都返回系统位图。请求的来源和缓存键不能为空，宽高单位为像素且必须大于零。将阻塞解码移到后台，失败时抛出异常，取消时继续传递取消信号。展示和导出期间保持位图有效。

已有缓存可直接复用。独立缓存实现 `DuskImageCache` 的读取、写入与清空，通过 `loader.cached(cache)` 包装原加载器。读取未命中或位图已回收时再加载，成功后写入。按用户、内容版本和输出尺寸隔离缓存，退出账号时由宿主清空。主库和界面库均可在没有 Coil 时使用。

暮光阅读选择 Coil 3.7.0，应用侧已有 `io.coil-kt.coil3:coil-compose` 和 `io.coil-kt.coil3:coil-network-okhttp`。这段配方复用进程加载器，禁用硬件位图以支持导出和相册识别。换库只需换加载器。

<!-- snippet:begin id=media-coil source=examples/wanandroid/app/src/media28/java/com/example/duskmvx/wanandroid/CoilGalleryLoader.kt -->
```kotlin
internal fun coilGalleryLoader(context: Context): DuskImageLoader {
    val app = context.applicationContext
    val loader = SingletonImageLoader.get(app)
    return DuskImageLoader { image ->
        val request = ImageRequest.Builder(app)
            .data(image.source)
            .size(image.width, image.height)
            .allowHardware(false)
            .memoryCacheKey("dusk:" + image.width + "x" + image.height + ":" + image.cacheKey)
            .diskCacheKey(image.cacheKey)
            .build()
        when (val result = loader.execute(request)) {
            is SuccessResult -> result.image.toBitmap()
            is ErrorResult -> throw result.throwable
        }
    }
}
```
<!-- snippet:end id=media-coil -->

## 单图和画廊

[山景画廊](../examples/wanandroid/app/src/media28/java/com/example/duskmvx/wanandroid/GalleryDemo.kt) 在本机生成日出、晚霞和月夜，离线也能运行。用 `DuskGalleryImage(source, contentDescription, cacheKey)` 描述图片，给读屏用户提供具体描述。单张传给 `DuskImageViewer(image, loader)`，多张用 `DuskGallery(images, loader, initialPage = 0)`。起始页从零计，超出范围时取最近一页。空图片或空列表显示空态，加载期间禁用导出，失败可以重试。

原始比例下左右滑动翻页，双击或双指缩放到一至五倍，放大后拖动查看细节。可用翻页、放大和还原按钮代替手势，放大后读屏可调用方向操作。保存和分享导出当前解码尺寸的完整图片。安卓 10 起保存到公共图片目录下的 Dusk 文件夹，安卓 8 和 9 写入应用专属图片目录，卸载时随应用清除。分享通过临时缓存文件授予读取权，写入或启动分享失败时显示提示。

## 播放控件

[本机音视频](../examples/wanandroid/app/src/media28/java/com/example/duskmvx/wanandroid/PlayerDemo.kt) 通过文档选择器获取临时读取权。用 `Dusk.media().createPlayer()` 创建播放器，选择文件后调用 `prepare` 和 `play`。画面绑定 `DuskPlayerSurface`，控件绑定同一播放器的 `DuskPlayerControls`。页面退出时由持有者调用 `release()`，长期保存文件地址时另行处理持久读取授权。

播放、暂停、缓冲、静音和音量由播放器状态驱动。拖动预览，松手提交毫秒位置，未知时长禁用定位。失败时可传 `onRetry` 重新准备。全屏由宿主持有 `fullscreen` 并响应 `onFullscreen`，示例扩展画面并用返回键退出，不锁定系统方向。通过 `extras` 加入倍速、字幕或清晰度入口，轨道选择需由宿主播放内核实现。自定义内核可直接向 `DuskPlaybackControls` 提供快照、零至一的音量以及切换、定位、音量回调。

## 扫码页

[扫码示例](../examples/wanandroid/app/src/media28/java/com/example/duskmvx/wanandroid/ScanDemo.kt) 在候选应用中使用 `com.google.zxing:core:3.5.4` 解码二维码。宿主将相机授权状态、稳定的 `DuskScanDecoder`、结果、结果回调、请求权限和选择相册两个动作传给 `DuskScanPage`。相机权限由宿主在用户点击后申请。拒绝时仍可从相册选图，无后置相机或启动错误时可重试。仅有闪光灯时显示手电筒操作。

模板用 `DuskCamera` 绑定当前生命周期，离开取景组合释放相机。解码器在分析线程读取帧亮度数据，未识别返回空值。首个有效结果结束本轮识别，清空结果重新开始。相册使用系统选择器，将图片缩至目标尺寸后在后台识别，取消选择保持原状态。识别结果作为文本展示，打开链接前由宿主校验。已有相机管线可接入 `DuskScanAnalyzer` 并单独使用 `DuskScanContent` 展示状态和自定义预览。

## 通知

应用初始化后调用 `DuskNotifications`。通用 `builder` 接收非空白标题、正文、非零小图标和可选渠道规格。构建时确保渠道存在，保留用户设置。大文本 `text` 默认使用消息渠道，大图 `picture` 使用媒体渠道，进度 `progress` 使用下载渠道。当前值必须非负；总量为空显示不定进度，否则总量须为正且当前值不超过总量。返回系统构建器，可追加动作。

<!-- snippet:begin id=media-notice source=examples/wanandroid/app/src/media28/java/com/example/duskmvx/wanandroid/MediaActivity.kt -->
```kotlin
internal fun readingNotice(context: Context): Notification {
    val open = PendingIntent.getActivity(context, 28, mediaIntent(context, "gallery"),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    return DuskNotifications.text("画廊已就绪", "从日出到月夜，浏览三幅山景。", android.R.drawable.ic_menu_gallery)
        .setContentIntent(open).setAutoCancel(true)
        .addAction(Notification.Action.Builder(null, "查看画廊", open).build()).build()
}
```
<!-- snippet:end id=media-notice -->

需要发送的应用声明 `android.permission.POST_NOTIFICATIONS`，安卓 13 起先获得运行时授权，再调用 `DuskNotifications.post(28, notice)`。应用、渠道或分组被禁用，权限被拒或渠道已移除时返回假。返回真只代表提交成功。重复使用同一编号可更新通知。

## 桌面小组件

界面库使用 `androidx.glance:glance-appwidget:1.2.0`。实现加载和预览方法，返回非空标题、说明和明确指定目标页面的跳转意图。预览使用固定内容，实际卡片从应用存储取值。

<!-- snippet:begin id=media-widget source=examples/wanandroid/app/src/media28/java/com/example/duskmvx/wanandroid/ReadingWidget.kt -->
```kotlin
class ReadingWidget : DuskLinkWidget() {
    private fun link(context: Context, title: String) = DuskWidgetLink(
        title = title,
        description = "轻触打开画廊",
        target = mediaIntent(context, "gallery"),
        backgroundColor = Color(0xFF14564D),
        contentColor = Color.White,
    )
    override fun preview(context: Context) = link(context, "山谷日出")
    override suspend fun load(context: Context) = link(context,
        context.getSharedPreferences("reading", Context.MODE_PRIVATE).getString("scene", null) ?: "山谷日出")
}

class ReadingReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = ReadingWidget()
}
```
<!-- snippet:end id=media-widget -->

`DuskWidgetLink` 的 `backgroundColor` 与 `contentColor` 均可省略；省略时分别沿用 Glance 主题的 `surface` 与 `onSurface`，示例显式传入暮光品牌色。

在[清单](../examples/wanandroid/app/src/media28/AndroidManifest.xml) 注册接收器和[提供方配置](../examples/wanandroid/app/src/media28/res/xml/reading_widget.xml)，保留[预览布局](../examples/wanandroid/app/src/media28/res/layout/reading_preview.xml)。长按桌面添加卡片后，在示例点击「刷新桌面画廊」，写入新标题并在协程调用 `ReadingWidget().updateAll(context)`。点击卡片打开画廊。未添加卡片时刷新不会自动放置组件。

## 应用快捷方式

将[静态扫码入口](../examples/wanandroid/app/src/media28/res/xml/reading_shortcuts.xml) 通过启动页面的元数据注册，替换为应用自己的包名、页面和动作。用 `DuskShortcuts(context).declared` 查询，变更和删除随清单资源升级生效。

动态示例用 `create(id, label, icon, target)` 指定稳定标识、短标题、图标和带动作的应用内显式意图。依次点击添加、更新和移除，长按应用图标检查画廊入口。用 `dynamic` 查询已添加项，`add` 或 `update` 返回假时提示系统限流，避免循环重试。`remove(id)` 只移除动态入口，已固定到桌面的副本由系统管理。

## 相关资料

窗口、输入与系统行为见[2.8 适配指南](dusk-2.8-adaptation.zh-CN.md)，旧宿主升级见[2.7 → 2.8 指南](dusk-2.8-upgrade-from-2.7.zh-CN.md)，依赖与权限基线见[合规清单](dusk-2.8-compliance.json)。
