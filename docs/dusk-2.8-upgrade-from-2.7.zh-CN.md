<!--
 @projectName com.lzq.dusk
 @author Lzq
 @date Created by Lzq on 2026/12/15 17:40
 @version 2.8.0
 @description 从旧版升级并保留既有应用入口
 指明可选能力和宿主验证边界。
-->
# 从 2.7 升级到 2.8

适配层和 Android 17/18 的检查范围见[窗口、输入与本地化指南](dusk-2.8-adaptation.zh-CN.md)，媒体功能见[媒体与系统体验指南](dusk-2.8-media.zh-CN.md)，依赖与权限基线见[合规清单](dusk-2.8-compliance.json)。

2.8.0 已于 2026-12-17 公开发布。将聚合坐标更新为 `com.github.asasa868:DuskMVX:2.8.0`；直接声明模块时，统一使用 `com.github.asasa868.DuskMVX:dusk:2.8.0` 与 `com.github.asasa868.DuskMVX:ui:2.8.0`。只依赖主库的应用继续使用原坐标，现有主题、逐应用语言、窗口宽度枚举和列表页调用均可保留。2.4 的聚合坐标与旧代码沿用[原消费夹具](../scripts/fixtures/consumer-2.4/build.gradle.kts)，无需新增界面库声明。示例默认从 2.8.0 解析，传入空的 `-PduskPublicCoordinate=` 可联调本地源码。

## 按页面接入

1. 保留选中项和返回逻辑，在需要两栏的页面替换为 `DuskListDetailPageScaffold`。仅使用主库时用 `DuskListDetailScaffold` 提供两个内容插槽。分屏缩窄后由 `showDetail` 决定当前页。
2. 有固定高度的控件先按字号纵排，再决定是否局部限制。桌面窗口保留文本编辑和系统焦点按键。验收窄屏、横屏、铰链、从右向左和两倍字号。
3. 新增译文先补默认资源和已支持语言的同名条目，再运行 `python3 scripts/check_translations.py`。界面外切换语言后重新取得格式化器。
4. 只有宿主需要直接访问局域网时才声明相应权限并通过 `shouldRequest` 判断申请时机。调整目标版本前复核[系统行为、原生库和示例](dusk-2.8-adaptation.zh-CN.md)。

## 验证与回退

升级后检查主库和界面库解析版本一致，原应用的登录、列表刷新、详情返回和语言切换保持可用。检查最终安装包的原生库对齐与权限合并结果。若需回退，先恢复调用新增接口的页面，再将依赖版本一起恢复为 2.7.0。窗口、输入和格式化接口不写业务数据，无需迁移数据库。
