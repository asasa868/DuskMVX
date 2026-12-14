# 暮光阅读：玩安卓完整业务示例（DuskMVX 2.0）

唯一保留的独立消费者工程，用来验证公开制品的真实业务接入（2.5 起 JitPack 仓库级 `com.github.asasa868:DuskMVX` 是聚合坐标，主库与可选 UI 也可分别用 `com.github.asasa868.DuskMVX:dusk` 与 `com.github.asasa868.DuskMVX:ui` 单点引入）。开发期 `duskPublicCoordinate` 留空，走复合构建直接引用仓库内 `:dusk`；发布后回填公开坐标即按公开制品验证。其中的 `duskLocalCoordinate` 是复合构建用来替换成 `:dusk` 工程的占位坐标，不是公开制品：

```properties
# 开发期留空 = 本地复合构建；发布后回填 com.github.asasa868:DuskMVX:<版本>（与 2.4 同款写法）
# 2.5 起该仓库级坐标是聚合 POM，会连带引入 UI 制品；只想带主库时填 com.github.asasa868.DuskMVX:dusk:<版本>。
# duskLocalCoordinate 只是复合构建的替换坐标，任何仓库都不提供这个制品
duskLocalCoordinate=io.github.asasa868:dusk-local:2.0.0
duskPublicCoordinate=
```

`settings.gradle.kts` 在开关为空时启用 `includeBuild("../..")`，把替换坐标换成 `:dusk` 工程；`:core:verifyPublishedCoordinate` 会校验当前模式解析到的依赖身份：复合模式不得解析到任何已发布的 Dusk 归档，公开模式解析到的主库模块必须恰好是开关指定的那一条（含组名、工件名与版本），其它版本（包括 1.x）都会失败。

## 功能入口

| 页面 | 能力 |
| --- | --- |
| 首页 | 推荐轮播、可折叠置顶、分页文章、问答与嵌套评论、广场分享、最新项目、热门搜索与最近二十条历史 |
| 体系 | 六个子页：体系章节、项目分类、教程、鸿蒙、专栏、路线；本地目录过滤、路线封面过渡、教程相邻篇切换 |
| 公众号 | 作者分页与当前公众号内搜索 |
| 导航 | 导航分组、常用网站、工具、构件查询与坐标复制 |
| 我的 | 登录注册、持久会话、积分与排行榜、未读和已读消息、站内与站外收藏、收藏网站、分享、私密文章、待办 |
| 通用 | 最近一百条浏览摘要、设置、版本与许可 |

53 个接口集中在 `core/.../WanEndpoints.kt`，由 `WanEndpointApi` 把 Retrofit 声明出的请求交给 `DuskNetwork` 执行；业务失败统一收敛为 `WanFailure`。登录失效引导重新登录；收藏、网站、分享与待办提供真实服务端操作，删除支持撤销。测试账号只存放在仓外启动参数，应用仅持久保存登录会话与用户摘要。

原文阅读使用 `com.lzq.dusk.webview`：安全策略、加载/错误回调、字号与图片开关均由框架托管，系统返回优先返回网页历史。界面为 Material 3 Expressive 主题、两套配色、动态取色、浅深色与自动夜间时段；紧凑窗口用底栏，宽屏的体系、公众号与导航使用双栏。

## 2.0 架构

- `app/`：`WanApplication`（单层 `DuskApplication`，只增量覆盖日志/崩溃/网络）、`MainActivity`（`DuskComposeActivity` + `DuskOverlayHost`）、Compose 页面、WebView 阅读器、设备测试。
- `core/`：接口契约、`WanGateway`/`WanClient`、kotlinx.serialization 模型、DataStore + Tink 加密会话、`WanViewModel`（统一分页四态与三种任务策略）、共享主题、单元测试与可编译配方。
- 依赖通过 `DuskDI` 惰性登记；跨页面跳转与全局提示走 `Dusk.to`、`Dusk.snackbar`、`Dusk.dialog`、`Dusk.loading`。
- 敏感会话写入 `EncryptedKeyValueStore`（Tink AEAD），设置、搜索与浏览记录写入 DataStore；进程重建后启动时一次性水合。
- Coil 3 通过 `SingletonImageLoader.Factory` 复用网络插件的 `OkHttpClient`，图片请求继承认证头、Cookie 与超时。

更完整的迁移对照与配方见 [2.0 快速入门](../../docs/dusk-2.0-quick-start.zh-CN.md)。

## 构建和验证

这是可以单独构建的安卓工程，自带 Gradle 包装器；也可以从仓库根用 `bash gradlew -p examples/wanandroid ...` 统一调用。工具链：JDK 21、Gradle 9.9.4、安卓插件 9.5.3、Kotlin 2.5.0、编译平台 37.2、最低平台 26。

```bash
# 在仓库根执行
bash gradlew -p examples/wanandroid \
  :core:verifyPublishedCoordinate :core:testDebugUnitTest \
  :app:assembleDebug :app:assembleRelease :app:assembleDebugAndroidTest
```

调试包接受启动参数 `wan_base_url`，用回环受控服务验证失败、分页与账号操作；发布包忽略该参数，并开启 R8 压缩。设备测试通过 `WanTestTags` 定位；真实账号用例从仪器参数读取 `wan_username` 与 `wan_password`，缺少凭据时报告跳过，不计为通过。

`core` 单元测试覆盖 53 个接口契约、信封解析、存储迁移、会话过期、分页并发、进程恢复与 2.0 配方；`app/src/androidTest` 覆盖五个一级页、阅读器、账号、设置、交互、浅深色与宽屏布局。

## 2.4 工程配方模块

| 模块 | 作用 | 命令 |
| --- | --- | --- |
| `benchmark/` | Baseline Profile 生成、冷启动宏基准、MMKV / DataStore 微基准 | `:app:generateBaselineProfile`、`:benchmark:connectedNonMinifiedReleaseAndroidTest` |
| `hilt-demo/` | 独立 app，演示 Hilt + KSP 的 `@IntoSet` 多绑定，与主 app 隔离 | `:hilt-demo:assembleDebug` |
| `recipes/` | 定位 / 分享 / 支付 `DuskPlugin` 模板（`DEFERRED`）与崩溃上报配方 | `:recipes:assembleDebug`、`:recipes:testDebugUnitTest` |

配方说明与实测数字见 [2.4 工程配方与基准](../../docs/dusk-2.4-recipes.zh-CN.md)。

## 运行边界

无图模式停止列表和轮播图片请求；浏览历史和设置离线可用，账号内容需要网络会话。接口可能维护或限流，页面保留重试入口，不把业务失败伪装为空列表。调试包的明文 HTTP 只对 `127.0.0.1`/`localhost` 放行；发布包禁止明文流量。
