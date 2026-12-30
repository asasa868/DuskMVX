<!--
 @projectName com.lzq.dusk.compose.adaptive
 @author Lzq
 @date Created by Lzq on 2026/12/15 17:37
 @version 2.8.0
 @description 窗口、输入、翻译与系统行为核对
 面向维护多窗口应用的宿主开发者。
-->
# 2.8 窗口、输入与本地化

> 本文保留 2.8 已发布的自适应与输入适配说明；其中的视觉宿主路径已随 2.10 迁至示例内部模块。当前通用界面库与迁移口径见 [dusk-ui 文档](ui/README.md)和 [2.9 → 2.10 迁移指南](dusk-2.10-upgrade-from-2.9.zh-CN.md)。

## 按可用空间布局

主库的 `com.lzq.dusk.compose.adaptive` 沿用现有宽度枚举。通过 `currentDuskWindow()` 读取自适应库 1.3.0 的窗口大小和姿态，旋转、分屏和拖动桌面窗口边缘时重新计算。把选择项、详情返回逻辑和滚动状态保存在两栏外。桌面标题栏、系统栏和输入法占用的空间由页面通过内边距扣除。

|分类|宽度范围|高度范围|局部内容栅格列数|
|---|---|---|---|
|紧凑|小于 600|小于 480|4|
|中等|600 至不足 840|480 至不足 900|8|
|展开|至少 840|至少 900|12|

表内尺寸单位为密度无关像素，宽高独立判断。用 `DuskBoundedContent` 居中并限制行宽，默认上限 1200。回调按实际内容宽度提供列数，适合传给固定列数的网格。局部宽度也可直接交给 `duskGridColumns`。

`DuskListDetailScaffold` 需要有界的宽高。无铰链时，窗口和容器宽度都达到 840 才等分两栏。其余情况下 `showDetail` 为真显示详情，为假显示列表。双栏总是显示详情，未选择时应提供提示。列表位于阅读起点，从右向左时移至右侧。需要原列表模板的刷新、错误和空态时，使用界面库的 `DuskListDetailPageScaffold`。

以下截图用例模拟桌面折叠姿态。正式页面省略 `window` 即跟随系统。铰链范围使用窗口物理像素，组件会扣除自身偏移。横向折痕上下分区，纵向折痕左右分区。分隔、遮挡或未展平的铰链参与计算。多条折痕最多选面积最大的两个区域，每块至少宽 240、高 160，否则退回最大安全区。姿态标记本身不提供折痕坐标。

<!-- snippet:begin id=adaptive.page source=examples/wanandroid/ui-modules/src/test/java/com/example/duskmvx/wanandroid/ui/visual/DuskVisualTest.kt -->
```kotlin
DuskListDetailPageScaffold(
    title = "Reading", showDetail = false,
    window = com.lzq.dusk.compose.adaptive.DuskWindow(
        com.lzq.dusk.compose.activity.DuskWindowWidthClass.COMPACT,
        com.lzq.dusk.compose.adaptive.DuskWindowHeightClass.MEDIUM,
        tabletop = true,
        hinges = listOf(com.lzq.dusk.compose.adaptive.DuskHinge(
            androidx.compose.ui.geometry.Rect(0f, 370f, 390f, 390f), false,
        )),
    ),
    list = { DuskListItem("First chapter") },
    detail = { Text("Chapter notes", Modifier.padding(16.dp)) },
)
```
<!-- snippet:end id=adaptive.page -->

## 输入与字号

把 `Modifier.duskInput` 放在独立的可聚焦区域。子控件优先处理按键，未消费的首次按下事件由 `duskCommand` 映射。制表键与上档键加制表键分别前后移动焦点，方向键保留系统导航。回车、方向中央键和手柄 A 确认，退出键和手柄 B 取消，菜单键打开上下文菜单，控制键加 F 搜索。未处理的命令返回假。保留文本框编辑快捷键与跨窗口系统快捷键。鼠标悬停、滚轮、触控笔和触摸由 `onPointer` 观察类型与事件，原有点击和滚动继续接收事件。压感、按钮和绘制轨迹交给业务手势层。参阅[键盘事件](https://developer.android.com/develop/ui/compose/touch-input/keyboard-input/commands)。

`DuskFontScaleLayout` 默认跟随系统。实际字号倍数至少为 1.5 或可用宽度不足 360 时，回调传入真，宿主应切成纵排并允许换行、滚动和自然高度。固定高度工具栏可局部传入 `maxScale = 1.3f`，重排仍依据限制前的字号。上限和重排阈值须为不小于 1 的有限值。容器无法纠正子项自行设定的固定高度或单行截断。

## 下载摘要与翻译

主题内用 `DuskLocalizer(LocalResources.current)`，界面外在语言变更后重新取得控制器的格式化器。日期需要明确业务时区，数字按资源语言显示，持久化保留原值。复数接口按数量选分支，自动填入第一个参数，日期和大小从第二个参数传入。

<!-- snippet:begin id=adaptive.summary source=dusk/src/test/kotlin/com/lzq/dusk/core/system/DuskLocalizerTest.kt -->
```kotlin
val localizer = DuskAppearanceController(initialLocaleTag = "zh-CN").localizer(context)
val date = localizer.date(0L, ZoneId.of("Asia/Shanghai"), FormatStyle.LONG)
val size = localizer.number(1234.5)

assertEquals("1970年1月1日已下载 0 篇文章，共 1,234.5 兆字节",
    localizer.plural(R.plurals.dusk_download_summary, 0, date, size))
```
<!-- snippet:end id=adaptive.summary -->

框架正式维护中文默认 `values/` 与英文 `values-en/`，两者资源键集合必须完全一致，`values-en/` 必须提供全量英文。其他语言由宿主在对应的资源目录中自行覆盖。宿主可以只覆盖部分键，缺键回退中文默认。

使用 Android App Bundle 发布且支持应用内切换语言时，宿主须确保目标语言资源已安装。宿主可设置 `android.bundle.language.enableSplit = false` 随应用分发所有语言，也可在切换前用 Play Core 下载对应语言。

1. 在[默认资源](../dusk/src/main/res/values/dusk_downloads.xml)定义中文，给翻译者说明数量、时区与单位；[英文资源](../dusk/src/main/res/values-en/dusk_downloads.xml)保持同键，并为英文补齐 `one`、`other` 复数分支。其他语言沿用默认键名与位置参数，按语言增加单复数分支，缺少的键回退中文默认。
2. 执行 `python3 scripts/check_translations.py`。英文缺键或多键、其他语言包含默认不存在的键、参数类型变化、重复键、译文禁用翻译，以及缺少复数通用分支或英文/德文单数分支都应失败。分别增加 `--pseudo en-XA` 和 `--pseudo ar-XB` 检查膨胀与反向文本，预览不会写回资源。
3. 用 `DuskLocalizerTest` 复核数量、日期跨天和数字分组，用 `DuskPseudoLocaleTest` 切换伪语言检查方向与资源。系统语言、逐应用语言和现有主题入口均保留。

## 系统行为核对

最低版本 26，编译版本 37.2，目标版本 37。以 2026 年 12 月 15 日的[安卓 17 全应用变化](https://developer.android.com/about/versions/17/behavior-changes-all)、[目标版本变化](https://developer.android.com/about/versions/17/behavior-changes-17)和[安卓 18 预览清单](https://developer.android.com/about/versions/18/features-and-changes)为准。下表按影响归类，预览检查未覆盖安卓 18 真机或目标版本升级。

|范围|项目处理及宿主复核|
|---|---|
|17 全应用，进程内存、短信验证码、密钥数量、跨配置文件回环|保留冷启动和内存预算。宿主限制密钥数量，不依赖读取验证码或跨资料空间回环地址。|
|17 全应用，明文流量、隐式地址授权、旋转后输入法|按域配置网络安全策略，分享时明确授予临时读取权限。旋转时恢复输入焦点，避免强制弹出软键盘。|
|17 全应用，触控板、后台音频、蓝牙重新配对|输入观察器不申请指针捕获。宿主自行处理相对位移、音频焦点及蓝牙断连恢复。|
|17 目标，局域网、加密握手与证书透明度|直连局域网的宿主声明 `ACCESS_LOCAL_NETWORK`，用户触发时调用 `LocalNetworkPermission.shouldRequest(context)`。系统和宿主目标都达到 37 且未授权时才申请。旧 `isRequired` 仍只检查系统版本。设备选择器优先，网络证书和代理由宿主复核。|
|17 目标，方向、可调整大小、宽高比与键盘辅助输入|大屏不依赖锁方向，按可用空间分栏。保留输入法组合输入和系统焦点。|
|17 目标，消息队列、静态常量、原生动态加载、内容捕获|使用公开调度接口，不依赖反射修改常量。宿主核对外部原生加载及已弃用的内容捕获开关。|
|17 目标，组件启动、密码、验证码、联系人字段及查询|宿主核对跨任务启动、实体键盘敏感输入、验证码读取和联系人投影，避免拼接查询。|
|17 目标，小组件内存、后台音频、蓝牙串口读取|宿主控制位图尺寸，按播放生命周期管理焦点，串口按实际读取长度处理。|
|18 全应用，内存与自动恢复登录|复核宿主进程内存和恢复凭据后的会话校验，库不自动登录。|
|18 目标，网页内容地址、旧相机、照片定位信息、隐式授权|网页默认关闭内容地址访问，相机沿用现代接口。宿主按授权范围读取媒体，避免假设定位元数据始终存在。|
|18 目标，全局键盘导航、文字垂直度量、振动回退|不绑定系统跨窗口组合键，正文保留自然行高。使用旧振动接口的宿主检查回退效果。|
|18 目标，包管理、神经网络处理器、私密计算、近场通信、运行库接口|宿主检查系统应用过滤、模型内存、私密计算限制和近场确认。保持现有编译工具链，避免直接引用预览接口。|

## 原生库检查

按[官方页大小指南](https://developer.android.com/guide/practices/page-sizes)，执行 `bash gradlew -I scripts/compliance.gradle :dusk:complianceInputs :dusk-ui:complianceInputs` 后运行 `python3 scripts/check_page_alignment.py`。转发构建时，将包含两模块 `build/reports/native-headers.json` 的回传快照根目录作为脚本参数。脚本按模块输出制品数、原生库数与装载段对齐结果，两条链共享依赖，不应相加计数。本轮文档核对未重新采集快照或执行对齐检查，数量与结论须以当前候选的实测输出为准。

检查范围止于库制品及运行依赖的装载段。宿主合并额外依赖、压缩和签名后还需对最终安装包执行 `zipalign -c -P 16 -v 4 app-release.apk`，在页大小为 16384 的设备检查加载与运行。标准模拟器的 4096 字节环境无法证明大页运行结果。

## 相关资料

媒体接入见[2.8 媒体与系统体验](dusk-2.8-media.zh-CN.md)，旧宿主升级见[2.7 → 2.8 指南](dusk-2.8-upgrade-from-2.7.zh-CN.md)，依赖与权限基线见[合规清单](dusk-2.8-compliance.json)。
