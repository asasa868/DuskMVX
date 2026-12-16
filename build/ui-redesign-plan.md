# DuskMVX 2.9.0 界面升级契约

日期：2026-12-16。工作树 dusk-29-ui，基点 a3903c5；仅本分支提交，2.8.0 发布后再评估合流。

## 目标与技术栈

保留 Kotlin / Android Compose / Material 3 和全部数据、网络、导航协议，不新增依赖。玻璃服务于操作控件、导航选择与浮层；列表、表单与阅读正文采用素净面板。以清晰层次、舒展排版、统一边缘高光及有节制的弹簧反馈建立成品感。所有现有公开签名保留，新增能力只落在 dusk-ui；A 线 dusk 不依赖 UI。

参考研究存放在 build/liquid-glass-research：已读取 llms.txt、introduction、layout、button、tabs、card、input、slider、switch、select、dialog、toast、button-group 文档与 glass-button.tsx。来源 https://github.com/bilalgursen/liquid-glass 与 https://liquidglass.onemorethink.dev/。参考其一个控件一个动词、32/40/48 行高、至少 8 间隔和素净面板原则；不复制引擎、着色器、网页样例、依赖或其常数。

## 设计令牌

| 维度 | 亮色 | 暗色 / 特殊模式 |
|---|---|---|
| 品牌 | 深青绿 #17685F，内容白 | 薄荷 #A0D5C8，内容深青黑 |
| 画布 / 面板 | 雾白 #F3F6F5 / #FCFDFC | 墨绿黑 #101716 / #18201E |
| 文字 / 次文字 | #192A27 / #4B605A | #E3EDE8 / #B5C7BF |
| clear | 表面填充 0.72，边缘白光 0.66 | 填充 0.76，白光 0.22 |
| frosted | 填充 0.88，边缘白光 0.72 | 填充 0.90，白光 0.20 |
| tinted | 品牌填充 0.94，边缘白光 0.40 | 品牌填充 0.94，白光 0.24 |
| thick | 填充 0.97，浮层阴影 8dp | 填充 0.97，阴影 8dp |
| 高对比 / 性能降级 | 填充不透明，前景按实际合成色计算至少 4.5:1；高对比目标 7:1 | 不采样背景，关闭渐变亮斑；保留清晰描边 |
| 边缘 / 阴影 | 细描边 1dp，左上亮、右下暗；环境阴影 2/8dp | 减弱高光，避免发灰 |
| 圆角 | 8 / 12 / 20 / 24 / 32dp；按钮与选择镜头为胶囊 | 同亮色 |
| 间距 | 4 / 8 / 12 / 16 / 24 / 32 / 48dp；页面 24，卡片 20 | 窄屏与放大字体自适应 |
| 高度密度 | 视觉 32 / 40 / 48dp，交互至少 48dp，常规行至少 56dp | 高度只设最小值，不裁切文字 |
| 排版 | 展示 36/44、标题 28/36、段落 16/26、辅助 14/22、标签 12/18sp | 全部随系统字号，不引入字体依赖 |
| press | 阻尼 0.68、刚度 650，轻微膨胀到 1.035 | 减少动效时直接落定 |
| travel / settle | 阻尼 0.82 / 1，刚度 450 / 700 | 镜头跟随选择，稳定后停止重绘 |
| grow / rise / arrive | 阻尼 0.85、刚度 380 | 减少动效时不播放过渡 |

主题共享同一排版与形状映射；保留 DuskTheme / DuskUiTheme / DuskBrandTheme 签名。新增可组合主题选项承接动态色及系统高对比设置，品牌生成不丢失可读性。

## 玻璃技术方案与兼容性

自研 DuskGlassMaterial、DuskGlassColors、duskGlass、DuskGlassBackdrop、DuskGlassPolicy；Modifier 只画材质，不接管点击、焦点和读屏。底色、渐变高光、描边与软阴影零依赖，全平台可用。记录层只捕获显式 backdrop 插槽，前景文字不录入背景，也不对整个控件施加 blur，避免模糊文字和递归捕获。

API 31+ 仅在显式背景容器、硬件加速、非滚动且允许效果时，通过 Compose GraphicsLayer 记录背景，在独立取样层上施加 BlurEffect；局部裁切和坐标转换后再叠加底色及边缘。API 26–30、软件画布、未提供背景、长列表、滚动、减少动效或高对比时使用静态不透明/半透明渐变。不得把 Modifier.blur 用在前景冒充背景模糊。

API 33 RuntimeShader 已评估：可做折射，但额外采样与驱动兼容成本高，首版不用；以多层边缘高光表达折射感，实测前不宣称物理折射。官方依据为 Android Graphics modifiers / GraphicsLayer、RenderScript migration 与 Using AGSL；AGSL 非必要依赖。性能默认使用静态材质，实时玻璃只在 Gallery 样板显式演示。需设备实测渲染与帧耗时后再决定默认开启范围。

## 逐组实施与动词映射

| 文件 / 组件 | 设计与动词 | 验证不变量 |
|---|---|---|
| token/*、theme/* | 四材质、排版、密度、弹簧、对比度策略 | 品牌/亮暗/高对比；旧 API 兼容 |
| button/* | press；主操作着色、次操作清玻璃、文字按钮轻量；图标与 FAB 统一高光 | 禁用/加载不触发；48dp；按压取消回弹 |
| input/TextField、PasswordField、SearchBar | type / find；磨砂填充、焦点光边、清空水滴 | 输入/错误/禁用/密码/键盘语义保留 |
| input/Dropdown、RadioGroup、Checkbox | stretch / travel / tick；选中明晰，行高统一 | 互斥/只读/禁用；读屏单节点 |
| input/Switch、Slider | flip / slide；滑动透镜与按压膨胀 | 边界数值/手势/读屏/减少动效 |
| display/* | 卡片 hold，标签/头像保持素净，细分割线与标题层级 | 所有 variant、截断、字体放大 |
| feedback/Dialog、Confirm、BottomSheet | rise；厚玻璃、软阴影、大圆角，焦点沿用 Material | 取消/确认/危险/外部关闭规则不变 |
| feedback/Notices、Empty、Error | grow / arrive；清晰恢复入口和留白 | 折叠内容退出焦点树、提示播报 |
| feedback/Loading、Progress、Skeleton | settle；低刺激加载；减少动效静态 | 确定进度、错误边界、无无限重绘 |
| scaffold/* | travel；一体导航条、滑动选择镜头、干净顶栏 | RTL、选中语义、长标签、系统边衬 |
| action/*、picker/* | share / grow / spin；按钮组、菜单、日期、时间、级联、步骤与评分 | 原交互与校验保留，48dp |
| list/*、media/*、page/PagedList | hold / slide；素净分组、状态统一、图片圆角 | 重排/侧滑/上传取消/分页错误 |
| form/*、page/*、modules/*、icon/*、widget/* | 共享主题、统一画布与内容节奏；表单、七模板、业务模块 | 不另建数据与导航体系；既有契约测试 |

纯数据模块、图标矢量路径、上传协议及媒体变换逻辑保持行为；通过主题、共享控件与模板继承视觉升级，不为覆盖文件数制造改动。

## 示例页面清单

| 入口 | 改造 |
|---|---|
| MainActivity / WanApp / RootScreen | 共用主题、沉静画布、品牌标题、浮动导航选择与操作控件 |
| FeedScreenV2 / WanComponents / HomeHeader | 今日阅读层次、统一卡片、去杂乱彩色拼片、作者与分类层级、阅读节奏 |
| ReaderScreenV2 / ReaderScreen | 干净工具条、阅读选项、进度与离线状态；保留安全 WebView 和原文功能 |
| DiscoveryScreens | 搜索、体系、项目、导航分区与搜索框统一 |
| AccountScreens / ProfileNavigation | 登录、注册、账号、积分、收藏、历史、消息及编辑表单统一 |
| SettingsScreenV2 / SettingsScreen | 分组面板、开关、反馈、关于、隐私与模式选择 |
| GalleryScreen / AdvancedGallery / ReadingListGallery | 材质与动词样板、亮暗/RTL/字号/减少动效开关，展示真实背景与降级 |
| CameraLab / MediaLab / WanImageDemo | 共享主题及操作、状态和内容面板，不改平台能力协议 |

## 阶段与并发边界

1. E1 契约与版本；阶段一主题、材质、代表按钮/输入、Gallery 样板，串行维护共享令牌与配置。
2. 阶段二全部组件/模板/模块；按展示反馈、输入导航、页面模块边界可并行，构建与基线串行收口。
3. 阶段三示例全页面；按首页阅读、发现账号、设置及演示拆分，数据层不变。
4. 阶段四文档、视觉基线、全量门禁、设备验收。每阶段本地提交，并更新 build/ui-redesign-report.md。

## 验证与证据

仅 Windows 执行构建/测试/脚本/设备：WBUILD_ROOT=C:/dev/DuskMVX-29-ui，WBUILD_XMX=3g、WBUILD_WORKERS=4、WBUILD_OWNER=dusk29ui-42ae3c86。既有转发器不读取上述内存参数，调用 Gradle 时显式提供 org.gradle.jvmargs / org.gradle.workers.max，不修改共享工具链。所有远端命令经 ~/.wbuild/win 记录 session.log。

单元与 Compose 测试覆盖亮暗品牌材质对比度、非法参数、渲染策略（26/31/33/37、低性能/滚动/减少动效/高对比）、按压/取消、切换状态、导航镜头与 a11y。运行 dusk-ui 全部单测、BCV、lint、依赖/隐私/包边界、doc_snippets.py --check 与仓库 CI 全量门禁，不删有效断言。截图先记录 Windows 新设计基线，再严格复验；Linux 栅格基线无 Linux 运行能力时明确未验，不伪造。

标准设备先领租约再验：std_api26 / std_api34 / std_api37，优先 API37 Gallery 与暮光阅读亮暗截图，另测 320dp 窄屏、1.6 字号及 RTL，检查系统栏、安全区、触控与读屏。多步走查用 ARTEMIS，简单安装截图可用 adb。记录实际帧数据和内存，不把构建成功当功能通过。设备用例沿用现有场景；视觉基线更新只在有新设计且人工看图后进行。验证完成后用 verify-record 留痕并释放本任务设备和临时资源。

## 风险与未决项

真实背景采样受硬件与宿主层级影响，首版默认静态路径，需有背景的显式演示验证。任意宿主背景无法静态证明透明文字对比度，前景按最坏黑/白背景测量，必要时提高填充到不透明。未验证的真实设备、折叠屏/平板与系统版本不得标为通过。
