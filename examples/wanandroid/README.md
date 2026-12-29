# 暮光阅读（DuskMVX 2.11.5）

示例默认从 JitPack 获取 2.11.5 的主库与界面库，直接使用内置的强类型 Retrofit 适配器。升级见[2.10 → 2.11 升级指南](../../docs/dusk-2.11-upgrade-from-2.10.zh-CN.md)，更早版本见[2.9 → 2.10 迁移指南](../../docs/dusk-2.10-upgrade-from-2.9.zh-CN.md)。

```properties
duskLocalCoordinate=io.github.asasa868:dusk-local:2.0.0
duskUiLocalCoordinate=io.github.asasa868:dusk-ui-local:2.0.0
duskPublicCoordinate=com.github.asasa868:DuskMVX:2.11.5
```

运行 `:core:verifyPublishedCoordinate` 可核对聚合入口和两个模块的版本。联调仓库源码时，在 Gradle 命令后加 `-PduskPublicCoordinate=`，复合构建会将两个本地占位坐标替换为对应的源码模块。

从「我的 → 组件画廊」打开「阅读计划」可切换品牌色和明暗模式，选择分类、提醒时间并评分。图片经 `DuskImages` 压缩后写入本机缓存。「列表页」支持分组、分页、长按排序和侧滑归档。「表单页」提交空表单时会定位到首个错误字段。

## 功能入口

| 页面 | 能力 |
| --- | --- |
| 首页 | 推荐轮播、可折叠置顶、分页文章、问答与嵌套评论、广场分享、最新项目、热门搜索与最近二十条历史 |
| 体系 | 六个子页：体系章节、项目分类、教程、鸿蒙、专栏、路线；本地目录过滤、路线封面过渡、教程相邻篇切换 |
| 公众号 | 作者分页与当前公众号内搜索 |
| 导航 | 导航分组、常用网站、工具、构件查询与坐标复制 |
| 我的 | 登录注册、持久会话、积分与排行榜、未读和已读消息、站内与站外收藏、收藏网站、分享、私密文章、待办 |
| 通用 | 最近一百条浏览摘要、设置、版本与许可 |

`WanEndpoints.kt` 中的 53 个固定端点和 1 个动态只读入口均为挂起方法，直接返回 [`DuskHttpResult<T>`](../../docs/integration.md#retrofit-返回-duskhttpresultt)。仅 `get(path)` 的业务类型由动态路径决定，保留 `JsonElement`。构件版本的字符串和对象形式在序列化时统一为 `MavenVersion`。业务层通过 `wanValue()` 将失败映射为 `WanFailure`。登录失效引导重新登录；收藏、网站、分享与待办提供真实服务端操作，删除支持撤销。测试账号只存放在仓外启动参数，应用仅持久保存登录会话与用户摘要。

原文阅读使用 `com.lzq.dusk.webview`：安全策略、加载/错误回调、字号与图片开关均由框架托管，系统返回优先返回网页历史。界面为 Material 3 Expressive 主题、两套配色、动态取色、浅深色与自动夜间时段；紧凑窗口用底栏，宽屏的体系、公众号与导航使用双栏。

## 2.0 架构

- `app/`：`WanApplication`（单层 `DuskApplication`，只增量覆盖日志/崩溃/网络）、`MainActivity`（`DuskComposeActivity` + `DuskOverlayHost`）、Compose 页面、WebView 阅读器、设备测试。
- `core/`：接口契约、`WanGateway`/`WanClient`、kotlinx.serialization 模型、DataStore + Tink 加密会话、`WanViewModel`（统一分页四态与三种任务策略）、共享主题、单元测试与可编译配方。
- `ui-modules/`：2.10.0 起从 `dusk-ui` 迁出的阅读业务与 Roborazzi 视觉宿主，仅供仓库内示例和模板复用，不发布制品，96 张主基线与 Linux 副本保持原样。
- 依赖通过 `DuskDI` 惰性登记；`WanApp` 的跨页面导航使用 `DuskNavController` / `DuskNavHost` 与 `WanNavigation` 的强类型路由，一次性提示由 `WanNoticeEffects` 写入局部 `SnackbarHostState`（`WanSnackbarHost`）。`Dusk.to`、`Dusk.snackbar`、`Dusk.dialog`、`Dusk.showLoading` 是框架门面能力，不是当前示例主流程的导航/提示实现。
- 敏感会话写入 `EncryptedKeyValueStore`（Tink AEAD），设置、搜索与浏览记录写入 DataStore；进程重建后由应用作用域异步恢复水合，首屏按 `WanStartupCoordinator` 状态门控，Worker 入口继续等待同一就绪状态。
- Coil 3 通过 `SingletonImageLoader.Factory` 复用网络插件的 `OkHttpClient`，图片请求继承认证头、Cookie 与超时。

### 旧入口兼容壳

当前主流程使用 `WanApp`、`FeedScreenV2`、`ReaderScreenV2`、`SettingsScreenV2`。以下函数是保留的旧入口兼容壳，只转发到当前 V2/共享实现，供旧调用和测试对照，不是新宿主应复制的结构：

- `WanApp.kt` 的 `FeedScreen`（无仓内主流程调用）；
- `ReaderScreen.kt` 的 `ReaderScreen`、`WebArticle`、`FavoriteSyncBanner`、`CachedArticleBody`（部分由测试引用，部分无仓内调用）；
- `SettingsScreen.kt` 的 `SettingsScreen`、`SettingSwitch`（嵌入式/旧设置行兼容）。

更完整的迁移对照与配方见 [2.0 快速入门](../../docs/dusk-2.0-quick-start.zh-CN.md)。

## 构建和验证

这是可以单独构建的安卓工程，自带 Gradle 包装器；也可以从仓库根用 `bash gradlew -p examples/wanandroid ...` 统一调用。工具链：JDK 21、Gradle 9.9.4、安卓插件 9.5.3、Kotlin 2.5.0、编译平台 37.2、最低平台 26。

```bash
# 在仓库根执行
bash gradlew -p examples/wanandroid -PduskPublicCoordinate= \
  :core:verifyPublishedCoordinate :core:testDebugUnitTest \
  :ui-modules:testDebugUnitTest \
  :app:assembleDebug :app:assembleRelease :app:assembleDebugAndroidTest
```

阅读业务模块与视觉基线的源码位于 `ui-modules/src/main/java/com/example/duskmvx/wanandroid/ui/modules`；录制候选图时追加 `-PrecordDuskUi=true`，验证命令为 `bash gradlew -p examples/wanandroid :ui-modules:testDebugUnitTest --tests '*DuskVisualTest'`。

公开 AAR 关闭调试面板，即使示例使用 Debug 构建也不会显示面板。验证 Room 表格展示和抓包入口时，须使用本地 Debug 库。在仓库根运行 `bash gradlew -p examples/wanandroid -PduskPublicCoordinate= :app:testDebugUnitTest`，设备回归也要加同一参数。调试入口页默认展示「运行观测」页签，可切换到「调试面板」页签。

调试包接受启动参数 `wan_base_url`，用回环受控服务验证失败、分页与账号操作。发布包忽略该参数，并开启 R8 压缩。设备测试通过 `WanTestTags` 定位。

在仓库根用专用空白模拟器运行 `bash scripts/ci_device_tests.sh -PduskPublicCoordinate=`。脚本构建并安装源码版应用与测试包，主机在进程外重置相机和录音权限，四条弹窗用例分别启动，主轮排除这四条及 `LiveNetworkDeviceTest`。每轮原始日志和 XML 写入 `app/build/outputs/androidTest-results/connected/`，报告目录须为新目录。所有用例按 `scripts/device_tests.txt` 逐名核对，增删或重命名时同步评审清单。缺失、重复、额外、失败、错误、跳过或进程中断均阻断发布。

在未安装示例和测试包的专用 OPPO 真机上，从仓库根运行 `ANDROID_SERIAL=<设备序列号> python3 scripts/device_gate.py <新报告目录> <同一构建的应用模块构建目录>/outputs/apk --oppo-prefix <本次专用文件名前缀>`。脚本自动确认示例安装和首次通知提示。每条权限用例都从全新安装的双包开始，主轮沿用最后一组双包，结束后自动卸载。请核对网络、显示、字号和卸载结果，记录 `/data/local/tmp/` 下保留的两个安装包。

真实网络冒烟独立指定 `com.example.duskmvx.wanandroid.LiveNetworkDeviceTest`，用专用账号安全注入仪器参数 `wan_username` 和 `wan_password`，避免凭据进入日志。缺少凭据时该用例会失败，未执行不能计作通过。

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
