# 阅读业务内部模块

`examples/wanandroid/ui-modules` 是暮光阅读示例的内部 Android Library，2.10.0 起承接原 `dusk-ui` 中的阅读业务。它不是发布制品：不应用 `maven-publish`，不定义发布坐标，也不能作为 `com.github.asasa868.DuskMVX:ui` 的公开 API。

## 包与模块

- 模块路径：`examples/wanandroid/ui-modules`
- namespace：`com.example.duskmvx.wanandroid.uimodules`
- 源码包根：`com.example.duskmvx.wanandroid.ui.modules`
- 构建特性：Android Library、Compose、Robolectric/Roborazzi 测试依赖；无 `maven-publish`
- 视觉宿主：`com.example.duskmvx.wanandroid.ui.visual`

宿主如果只是使用通用 `dusk-ui` 组件，不需要这个模块；仓库内示例通过项目依赖 `implementation(project(":ui-modules"))` 复用，Starter 模板则复制了一份同源模块到 `examples/starter/ui-modules` 以支持独立构建。

## 页面与类型

| 子包 | 主要类型与入口 | 说明 |
| --- | --- | --- |
| `account` | `Account`、`Sessions`、`SignIn`、`SignInMode`、`AccountGateway`、`GuestGateway`、`Accounts`、`SessionStore`、`MemorySessions`、`AccountLabels`、`AccountPage` | 账号列表、会话切换、登录/注册/游客入口；凭据由宿主网关验证 |
| `message` | `Message`、`Messages`、`MessageSource`、`MessageLabels`、`MessagePage` | 消息分组、已读/未读、来源收集 |
| `favorite` | `Favorites`、`FavoritesPage` | 收藏列表，按标识去重和删除 |
| `history` | `History`、`HistoryPage` | 最近访问，默认保留 100 条 |
| `search` | `Search`、`SearchSource`、`LocalSearch`、`SearchLabels`、`SearchPage` | 搜索历史与结果页 |
| `settings` | `Setting`、`SettingsSource`、`MemorySettings`、`FeedbackGateway`、`LocalFeedback`、`SettingsPage`、`AboutPage`、`AgreementPage`、`FeedbackPage` | 设置开关、关于、协议和反馈 |
| `store` | `Record`、`RecordStore`、`MemoryRecords`、`preferenceRecords` | 阅读条目的有序存储契约与默认实现 |
| `common` | `ModulePage`、`Action`、`Operation`、`Notice`（`internal`） | 示例内部页面容器与操作辅助，不是发布 API |

## `RecordStore` 与数据分区

[`RecordStore.kt`](../../../examples/wanandroid/ui-modules/src/main/java/com/example/duskmvx/wanandroid/ui/modules/store/RecordStore.kt) 定义 `Record(id, title)`、只读 `items: StateFlow<List<Record>>` 和 `update` 转换函数。每个用户/功能分区应复用一个实例，更新按序应用。

- `MemoryRecords` 用于测试或短生命周期数据；
- `preferenceRecords(context, partition)` 在应用私有 SharedPreferences `dusk_ui_records` 中按 `partition` JSON 保存，首次加载在 IO 线程完成；
- `Favorites`、`History`、`Search` 都建立在 `RecordStore` 上，不直接访问网络或全局数据库。

## 与 2.7 `dusk-ui` modules 的对应

2.7 的 `com.lzq.dusk.ui.modules.*` 已从 `dusk-ui` 移除。仓库内示例使用新包根；旧调用方需要改写 import 或自行实现业务，不存在库内兼容壳：

| 2.7 `dusk-ui` 包 | 2.10 示例内部包 |
| --- | --- |
| `com.lzq.dusk.ui.modules.account` | `com.example.duskmvx.wanandroid.ui.modules.account` |
| `com.lzq.dusk.ui.modules.favorite` | `com.example.duskmvx.wanandroid.ui.modules.favorite` |
| `com.lzq.dusk.ui.modules.history` | `com.example.duskmvx.wanandroid.ui.modules.history` |
| `com.lzq.dusk.ui.modules.message` | `com.example.duskmvx.wanandroid.ui.modules.message` |
| `com.lzq.dusk.ui.modules.search` | `com.example.duskmvx.wanandroid.ui.modules.search` |
| `com.lzq.dusk.ui.modules.settings` | `com.example.duskmvx.wanandroid.ui.modules.settings` |
| `com.lzq.dusk.ui.modules.store` | `com.example.duskmvx.wanandroid.ui.modules.store` |
| `com.lzq.dusk.ui.modules.common`（内部辅助） | `com.example.duskmvx.wanandroid.ui.modules.common` |

迁移后的 import 示例：

```kotlin
import com.example.duskmvx.wanandroid.ui.modules.account.AccountPage
import com.example.duskmvx.wanandroid.ui.modules.message.MessagePage
import com.example.duskmvx.wanandroid.ui.modules.settings.SettingsPage
import com.example.duskmvx.wanandroid.ui.modules.store.preferenceRecords
```

不接受把业务重新放回 `dusk-ui` 来兼容旧 import。通用 `dusk-ui` 只提供 `Dusk*` 主题、组件、页面骨架和表单能力；阅读业务页面由应用或独立仓库实现。仓库的 `scripts/check_ui_boundaries.py` 会阻断 `dusk-ui` 重新依赖该包或 `ui-modules`。

## 示例侧的视觉宿主

视觉测试仍放在 `ui-modules/src/test/java/com/example/duskmvx/wanandroid/ui/visual/`，通过 `moduleScenes` 把业务场景和通用组件放进同一套 96 张基线。视觉宿主只承载截图与测试，不参与发布；相关命令见[暮光阅读示例](README.md#96-张视觉基线)。
