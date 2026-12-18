# DuskMVX 2.9.0 界面升级报告

日期：2026-12-16 至 2026-12-17。分支 asasa868/dusk-29-ui，基点 a3903c5。

## E1

已核对工作树干净、基点正确、无嵌套 AGENTS 规则与 codegraph 索引。已读取主题/令牌、主要组件、七模板、模块共享容器、画廊与示例主入口/列表/阅读页；参考文档与源码保存在 build/liquid-glass-research。完整设计契约见 build/ui-redesign-plan.md。

场景入口最初不存在：scene-check 退出 1，scene-resolve 返回 none，memory-review 通过且无过期记忆。scene-init 会写权限配置，改为等价建立被 Git 忽略的最小场景入口，未更改工具或权限。

版本由根 PUBLISH_VERSION 同源提供给 ProjectConfigs.versionName，不增加第二份常量。未构建、未执行行为测试、未更新截图、未使用设备；后续按 Windows 门禁取证。

## 阶段进度

| 阶段 | 状态 | 提交 / 验证 |
|---|---|---|
| E1 契约 | 完成 | 计划文件存在，参考研究存在 |
| 一：基础与样板 | 完成 | Windows UI110项、Lint、Release、API与包边界通过；96图严格零像素差异 |
| 二：组件模板模块 | 完成 | c13b934；输入导航、展示反馈、七模板及模块全部集成；UI110项通过 |
| 三：阅读示例 | 完成 | core119项通过；API37布局7/7、阅读7/7、视觉与画廊4/4；窄栏导航与硬件玻璃已复验（8426a8e） |
| 四：全量验收 | 完成（API34 缺口） | API37完整120/120；Windows严格基线110/110；Linux 96×4严格零差异（dusk-ui自c338d4a未变）；候选消费者、性能、合规与API26 11项通过；API34设备被占未验证 |

## 阶段一实现

新增四材质及极端背景对比度求解、渲染策略、排版/密度与弹簧规格；现有主题共享同一映射，并新增动态色和系统高对比监听。新增显式背景记录与局部模糊层，默认静态；API31 以下、滚动、软件画布、减少动效和高对比不取样。文字在独立前景，不使用整控件模糊。

按钮、图标按钮、FAB 和一体按钮组采用共享玻璃及按压源。修复原 FAB 的 enabled 参数未生效；所有公开既有签名保留。Gallery 新增四材质背景样板、亮暗/RTL/字号/减少动效/高对比/实时效果预览，状态不写用户设置。

新增 DuskGlassTest、DuskGlassInteractionTest、DuskGlassRenderingTest、DuskButtonGroupTest，覆盖材质在高光后的对比度、非法参数、版本及性能降级、按压取消和禁用动作。尚未获得这些测试的运行结论。

Windows 首轮 :dusk-ui:compileDebugKotlin 通过，证据 build/wbuild/20261216-183027-9d52c51a；该快照包含主题/令牌/绘制基础，不包含其后按钮/Gallery/新增测试的最终版本。第二轮测试构建在执行测试前因共享 Gradle journal-1 锁超时失败，持锁 PID25496 为其他会话 Gradle9.8.1，未停止或修改它。已在 C:/dev/DuskMVX-29-ui/gradle-user-home 建立本任务独立缓存，仅复制既有固定发行版及依赖文件，不复制凭据、不修改共享工具链；第三轮运行中，证据目录 build/wbuild/20261216-183832-4b75e3b9。

设备现场：std_api26、34、37 及其余两个标准端口全部被其他持有者占用，本任务未领取、安装或干预设备。后续继续编译和静态门禁，设备验收仍未执行。

并行任务在独立工作树处理展示反馈、输入导航和示例页面，均禁止 Mac 编译与自行提交；父任务串行收口共享文件、构建、基线和提交。

## 已执行验证补充

- 20261216-183832-4b75e3b9：Windows 基础定向测试通过17项，零失败、零跳过。DuskButtonGroupTest 2、DuskButtonTest 7、DuskGlassInteractionTest 3、DuskBrandThemeTest 1、DuskGlassTest 4。文档同源检查通过，扫描30篇受管文档、零漂移零错误。
- 20261216-184650-283ec866：Windows 接口提取与绘制定向测试通过；DuskGlassInteractionTest 3项，DuskGlassRenderingTest 在API26/34各1项，零失败零跳过。接口基线增加110行、移除0行，尚待全部组件合流后的最终BCV复验。
- 主题根合并系统动效监听、静态路径跳过图层录制、Gallery继承宿主方向/配色及宽度换行属于上述快照后的改动，需最终重验。

## 阶段二与三集成

展示反馈组22个源码/测试文件已核对差异后集成，覆盖普通/描边/抬升卡片、展示组件、反馈、日期时间级联、菜单/步骤/评分、上传与图片画廊；新增10个用例未运行。其报告为 build/display-feedback-report.md。新文件头已按本任务补全作者与日期。

阅读示例组15个源码/测试文件已核对差异后集成，覆盖首页/卡片/发现搜索/账号表单/个人/设置/新旧阅读器/媒体相机演示和进阶画廊，新增7个设备布局语义用例未运行。其报告为 build/wanandroid-redesign-report.md。MainActivity的动态色改为通过共享主题选项进入，避免覆盖高对比策略；关于页版本读取共享版本入口，表单文档同源片段同步间距。

## 2026-12-16 19:01 恢复核对

已读取后台会话5365的真实输出并对照持久日志：Windows快照20261216-185227-71b3ac30执行`:app:compileDebugKotlin`与`:app:compileDebugAndroidTestKotlin`成功，74项任务执行，耗时6分1秒，2026-12-16T10:58:42Z结束，构建与报告回传退出码均为0。证据为`build/wbuild/20261216-185227-71b3ac30.log`和同名目录的源码清单、归档及报告。该命令没有执行设备用例或单测，不据此认定交互、视觉或性能通过。

源码哈希核对确认快照包含浮层动效适配器，但快照之后的按钮和示例主题调整不在其覆盖范围；这些改动需重验。API基线未在本轮被更新，既有两项提交和未提交集成改动仍保留，没有重放构建、提交、安装或发布动作。

19:00设备清单仍显示std_api26/34/37及其余两个端口均由其他任务持有，本任务没有设备租约。输入导航子任务ctx_6110d89743c9仍live，尚未集成，未重启或重复派发。

下一轮Windows快照20261216-190132-6a1287b3已启动：组件/主题定向测试、UI Lint、API兼容与双模块包边界检查；结果待收集，不标通过。

## 19:11 验证与修正

- 20261216-190132-6a1287b3：组件及主题72项测试，1失败、0跳过；UI Lint通过（0错误、2警告），API基线检查与双模块包边界通过。失败项为既有`bottomSheetRendersTitleAndContent`：玻璃外层裁切位于Material弹层位移之前，导致标题不可见。已移除该外层裁切，将厚材质底色交给Material Surface，保留拖动柄、原生手势和无障碍操作。此浮层采用静态厚材质，不宣称实时背景取样或完整边缘高光。
- 20261216-190858-c98f7338：修正后的反馈组定向复验18项全部通过，0失败、0错误、0跳过，含既有反馈8项、新展示反馈8项和动效规格2项；未削弱或改动原测试断言。该快照的文档同源校验通过，31份文档、0漂移、0断链。翻译检查在上一快照通过，4项资源。
- Windows脚本单测首轮运行122项，其中两个Bash入口测试包含6个失败断言，报Windows绝对路径无法被Bash打开。切换Git Bash重验仍失败，不能归因为仅选错WSL；平台路径原因尚待修复。其余测试未报失败，未修改脚本、断言或门禁，整体脚本检查仍未通过。
- 示例珊瑚主题种子改为沿用已有偏好主题的primary，避免嵌套共享主题后取错颜色；AdvancedGallery的同源片段格式已同步。包含这些改动的示例打包与core单测已启动，快照20261216-191139-d6dcf63c，待结果。

设备租约异常：19:08的take曾返回std_api37、owner dusk29ui-42ae3c86、PID26680、就绪，但之后19:10清单显示同串口emulator-5560已经属于dusk-280-final-f6f983f9、PID32700。准备释放时返回BUSY且退出1，未释放他人租约；本任务未安装、未测试、未停止设备。协调方确认当前归2.8任务，已停止对该串口的一切操作，租约交替原因未确认；不得将本次领取回显当作设备验收或有效持有证据。

## 19:24 脚本跨平台复验

修正测试夹具的Bash查找、路径格式与POSIX分支选择，并以当前Python建立独立python3入口，保留全部原断言；未改生产转发器或发布脚本。Windows独立证据目录script-checks/20261216-1914-portable-bash最终执行122项脚本单测全部通过，退出码0，最终测试源码SHA256为ED2ABAE4614CFCE2F812BE123A36A0C977A3023F171311AE241C9BEB18A49945。各次失败日志与源码修订保留，最终日志script-tests-5.err.log已回传至build/wbuild/script-checks-20261216-1914。日志中的16.67%门禁失败文本来自负向测试夹具，最终套件结果为OK。

主库完整单测、Lint、Release、接口基线、包边界及buildSrc测试已在Windows快照20261216-192419-507a2143启动，结果待收集。当前无确认属于本任务的设备租约；19:21检查时5562已变为其他任务的自建AVD，未执行第二次take。

## 19:16 阅读示例打包检查点

展示反馈与主题修正已提交642522a。示例快照20261216-191139-d6dcf63c在Windows构建成功，149项任务执行，耗时3分54秒；core单测119项全部通过，0失败、0错误、0跳过。`:app:assembleDebug`和`:app:assembleDebugAndroidTest`均成功，应用与测试APK实际回传至同名证据目录。此快照覆盖当前全部示例改动和底部弹层修正，但不包含尚未交付的输入导航。7项布局设备用例仍未运行，视觉与性能验收未完成。

## 19:32 后台完整结果核对

已读取后台会话85557的真实结束输出并核对持久日志：Windows快照20261216-192419-507a2143成功，91项任务执行、耗时4分55秒，2026-12-16T11:29:21.1408348Z结束，构建和报告传输均退出0。主库707项测试中700项通过、7项跳过、0失败、0错误；7项为既有FileProvider测试的POSIX平台假设，分别来自DuskShareTest 5项及DuskUpdateFileProviderTest 2项，Windows成功不等于Linux零跳过门禁通过。buildSrc 14项测试全部通过。主库Lint为0错误、24警告、4提示；assembleRelease、verifyPackageBoundaries、duskApiCheck均通过。当前源码与此快照逐文件SHA256核对，只有开发状态文档有差异，无源码漂移。

没有重放已完成构建、提交或设备动作。输入导航任务仍working、未交付，不读取其半成品覆盖父工作树。19:31设备清单仍为5台全部被其他持有者占用，未领取、安装或执行设备操作。

已启动界面库完整单测、Lint、Release、包边界和API检查，快照20261216-193218-b23a69c6；以recordDuskUi=true仅生成候选截图，不自动覆盖已提交基线。结果待收集。该轮不含尚未交付的输入导航。

## 19:40 界面库完整检查与设备首轮

快照20261216-193218-b23a69c6已成功：Windows界面库25个测试类、106项测试全部通过，0失败、0错误、0跳过；Lint为0错误、2警告、1提示；Release、包边界、API检查通过，134项任务执行、耗时5分27秒。生成96张候选截图，尚未替换基线或作严格重验。已人工查看gallery-large、controls-large与form-dark，仍须全部最终图审阅。记录模式成功不代表逐像素验证通过。

协调方通知API37释放后，重新读取设备清单确认5560空闲，以唯一owner dusk29ui-42ae3c86领取std_api37，并在安装前复查当前租约。使用快照20261216-191139-d6dcf63c的应用/测试APK，SHA256分别为6ba07768f8c4278cc2a70337406cb8b856c218feeee90857b7ac4b4004983703和405d39eaea1818c756be7f42f513d91f497e6ef3f985a2709b12bcbc47ec836e；远端校验匹配后安装成功。设备实际API37。新增布局测试7项运行6通过、1失败：navigationLabelsFitNarrowRtlWithLargeFontsInDarkMode报告“首页”文字溢出。未修改或削弱断言，新增排版诊断信息的测试APK在快照20261216-193950-3e53f161构建中。原adb命令尽管退出0，instrumentation明确FAILURES，按失败记录，证据build/device-layout-api37-1934.log。

既有VisualAcceptanceDeviceTest已在同一设备/应用产物启动，证据build/device-visual-api37-1940.log，结果待收集；运行期间不并发执行其他设备操作。

## 19:52 导航宽度修正复验

诊断快照20261216-193950-3e53f161成功打包后，只更新测试APK定位失败：标签节点size=100x72，段落宽150，输入maxWidth=150，didOverflowWidth=true，didOverflowHeight=false。已让导航标签使用fillMaxWidth，使段落与节点沿用同一导航项宽度，未降低字号或删除断言。快照20261216-194545-720fe3aa在Windows打包成功，131项任务执行、耗时4分4秒；API37安装后7项WanRedesignLayoutDeviceTest全部通过，耗时9.494秒，证据build/device-layout-api37-1951.log。应用SHA256 b75fa7192fbfaddfadbb2155f9d4131d2c36c67602e75f2f66375fd66bdac95c，测试APK ca58c5059cf114a54bb76d34a2dd1e8568adefe893a9e7bbda5c5baab6fda095。

多配置VisualAcceptance首轮已保存25张页面截图，宽屏进入阅读后等待完成状态超时，整项失败；设备尺寸、字体和动效设置由原finally恢复。证据已拉回build/device-evidence-api37-1943，未把部分截图认定整项通过。独立WebReader用例在等待首页文章节点阶段即超时，尚未进入WebView，不能将其归因为WebView加载失败。新增失败点截图保留原断言，VisualAcceptance复验正在运行，日志build/device-visual-api37-1952.log。

## 20:25 最终集成恢复与验证

恢复时核对工作树与持久日志，未重放已完成设备测试或提交。API37实际租约仍为dusk29ui-42ae3c86，5560；设备尺寸1080x2400、密度420，飞行模式0，Wi-Fi与移动数据设置均1。此前宽屏截图正文已落离线缓存，等待在线状态失败不是WebView加载失败；SharedTransitionLayout缺少父容器宽度约束导致根内容仅412px宽，已将权重移至直接Column子节点并让导航宿主fillMaxSize，待设备复验。

输入导航集成首轮20261216-201335-ef35d86b编译失败：OutlinedTextField颜色参数使用了Indicator命名、Slider Thumb多传sliderState。第二轮示例20261216-201722-9a5ec2d7仍因Slider值重载不接收thumb失败；已恢复state重载并使用正确Thumb签名。失败证据保留，未改断言。

同步修复输入框新增Column破坏父级weight布局的问题，辅助与错误文字恢复Material原槽位；新增160dp双输入布局及输入语义回归。修复底栏镜头额外计算不存在的间隙导致错位；所有输入导航材质内容色承接高对比策略。七模板接共享画布和页面间距。最新Windows快照20261216-202017-7715d35d的110项UI测试全通过、API检查通过，Lint仍在收尾；96张候选图待人工审阅与严格重验。文档同源31篇零漂移零断链、4项翻译资源检查通过。

示例快照20261216-202209-45bba198构建成功，149项任务执行、2分24秒；包含共享容器修正、阅读器通过SideEffect更新当前WebView引用并在离开时清空引用、在线测试显式关闭离线功能后恢复原值，以及先滚到首页首篇再查节点。API37按远端SHA256记录安装后运行布局、VisualAcceptance和WebReader三组，日志build/device-final-api37-2025.log，结果待收集。

WSL Ubuntu已确认存在但缺Java与SDK，正在本任务专用/home/admin/dusk29ui-validation目录安装固定Java21与Android37.2/37.0.0用于Linux零跳过和独立栅格基线；不改共享Windows工具链。Linux尚未执行，不标通过。

## 20:40 可复验检查点

- 输入导航、七模板和Windows96张基线已提交c13b934。Windows完整UI快照20261216-202017-7715d35d最终成功：110项、0失败/错误/跳过；Lint 0错误2警告1提示；Release、API、包边界通过。严格截图快照20261216-203011-6afda8f7成功，XML中96个唯一场景全部pixelDifferences=0且changed:false，非记录模式。
- 示例阅读器生命周期和外层空详情栏修正已提交22a89e0。API37快照20261216-202209-45bba198的布局7项、WebReader7项全部通过，VisualAcceptance新增宽度断言失败（102px），保留失败日志build/device-final-api37-2025.log。条件启用MainRoute场景元数据后，快照20261216-202955-72261ce8的VisualAcceptance、Navigation3宽屏、Gallery极端字号/RTL及全部模板四项均通过，build/device-wide-gallery-api37-2033.log。已拉回56张设备图及XML到build/evidence-api37-final，目录含之前失败截图，不能把旧图当最新成功证据。
- 人工看图确认公众号内双栏已恢复正确宽度；Navigation3的首页双栏虽通过可见断言，导航侧栏仍占窄列表空间且截图未等正文完成。继续修正为路由详情同屏时列表用Compact导航，并加强Navigation3等待加载完成和截图稳定条件，最终应用快照20261216-204016-cd1bc91d构建中。
- 默认候选快照20261216-203041-9605a440成功；JITPACK标签形态20261216-203519-33ea4ff8成功；JITPACK提交哈希形态20261216-203631-e0fe77e3成功。均只写隔离候选仓库，无远端发布。合规取证16个原生库均至少16KB装载段对齐；228项依赖公告零命中，7项权限来源。新清单与既有docs/dusk-2.8-compliance.json仅version从2.8.0到2.9.0，未增加权限或依赖。
- Linux初始化工具完成；首次wrapper分发下载极慢且未进入构建，已核对并只终止任务本身PID445，改复用构建机固定Gradle9.9.4目录及模块文件缓存，不复制凭据、共享锁或平台转换缓存。缓存复制中，Linux测试仍未执行。Java21.0.2归档SHA256已与官方同名checksum核对，SDK37.2/37.0.0安装成功。

## 21:45 后台任务恢复及补充验收

已读取通知中后台任务的真实输出并对照持久日志：linux-seed退出0；Linux首轮退出1；Windows 20261216-204016-cd1bc91d（含Release和基准APK）与20261216-204402-7305ea27（含硬件玻璃测试）均构建和回传成功。未重放已完成构建。

- API37租约复查仍归dusk29ui-42ae3c86。按SHA256核验并安装204402产物后，Navigation3窄栏复验通过，截图build/M5-wide-two-pane-resume.png已确认正文完成且不再挤入侧栏。硬件玻璃首轮像素差为0，设备实际animator_duration_scale=0；按设计减少动效会关闭实时采样。新增用例显式开启动画、结束恢复旧值，快照20261216-211721-459e803e打包成功，硬件像素差异/前景纯蓝断言通过，build/device-glass-api37.log。未改运行时或降低断言。
- Linux首轮707项中8失败，UI的DuskGlassRenderingTest也失败；完整堆栈为Oracle21.0.2的JarVerifier被Conscrypt签名校验触发DIGEST_AND_KEY_TYPE_NOT_SUPPORTED。失败XML保全至任务专用evidence-oracle21-first。切换为与Windows相同的Temurin21.0.13+9，归档SHA256 d7f5d5cf865a2902b70ff549b97586a7d3f234e016f041ab447ea740c7d66d1c已匹配官方资产摘要；未改共享JDK或安全策略。build/linux-temurin-tests.log构建成功，XML核验dusk707/UI110项全部通过，零失败/错误/跳过，文件共享两类13项也零跳过。96张Linux候选图已全部看过8张接触表，已写Linux独立基线并开始非记录严格复验。
- API37发布APK（9d42814839d192d65fe178080aed685ccd8adac9df08bc0327344a228b60af78）与独立基准APK（36eef3bbd7d92c3edfc84895f480dce57f7bc6d9eebf7df4a01c7bc7b9b1b3c4）实际安装并各冷启动5次，2项通过。JIT首帧中位1755.6158ms/匿名内存峰值92500KiB；Profile组1430.1011ms/93324KiB。performance_gate通过，主AAR1621824字节/UI679021/ReleaseAPK6954387均在预算内。原始JSON和10份Perfetto trace在build/performance-api37；JUnit适配XML由原始AndroidJUnitRunner的成功状态转写并注明来源，不冒称Gradle原生XML。基准为模拟器筛查，不代表真机绝对性能或本轮滚动帧预算。
- API37完整设备回归120项已启动，build/device-full-api37.log；当前仍运行，收藏Dismiss及离线/平台首篇等待有失败，不标整组通过。全组使用204402的旧玻璃夹具，开始后显式把设备动画倍率设1以满足采样前提，结束须恢复原0。新增诊断和LazyColumn先滚动再查节点修正待重验，保留所有原断言。API34仍被他人持有，未干预。
- 2.8合规文件因原compliance输出路径曾只改版本号，已恢复原内容；2.9证据移至build/dusk-2.9-compliance.json。仅本分支持续开发，没有推送、合并或发布。补做starterCheck/Release及2.0/2.1隔离候选消费者的Debug、R8和行为测试，结果待收集；候选只写任务快照仓库。

21:48补充：Linux非记录严格复验成功，XML核对96个唯一场景全部pixelDifferences=0且changed:false，四配置零跳过；证据build/linux-strict.log、build/linux-strict-report-check.log、build/linux-strict-evidence.tgz。与Windows分别维护独立栅格基线，不以跨系统像素容差放宽门禁。窄栏和硬件验证已提交8426a8e。完整API37仍运行，尚未标全通过。


## 2026-12-17 续作核对与根因修正

上一会话因模型切换/等待输出中断，本轮先核对后台终态，未重放已完成构建、提交或设备动作。

- API37 首轮完整回归 120 项中 8 项失败（build/device-full-api37.log，21:31–21:54，耗时 1396.02 秒）：收藏撤销关闭 1 项、离线收藏 2 项、平台集成 4 项、设置主题持久化 1 项，不能标整组通过。
- Windows 后台六个快照均已成功并收集结果：20261216-213834（示例 debug+androidTest，131 任务，2 分 31 秒）、214055（starter starterCheck+Release，8 分 16 秒）、214144（dusk 2.9.0 候选发布）、214435-e8130b94（consumer-2.1）、214435-faebb78f（consumer-2.0）、214710（示例 debug+androidTest）。
- 根因一（设置主题）：MainActivity 的珊瑚主题与动态色分支位于不同调用点，切换分支会丢弃整棵页面组合，导航栈随之重建并退回首页；改用 movableContentOf 承载页面，分支切换只迁移内容。SettingsDeviceTest#themeImagesTopAndDynamicPersist 复验通过，提交 c462084。
- 根因二（离线收藏）：本机 eth0 被系统标记为计费网络，应用在后台完成初始化时被 netpolicy 以 APP_BACKGROUND 屏蔽活动网络；AndroidNetworkMonitor 在该时刻判为断网，进入前台后没有新的网络回调，状态一直停留。示例因此常驻离线横幅，离线阅读开启时直接回退缓存正文，OfflineFavoriteDeviceTest 2 项在「原文加载完成」处超时。改为活动恢复时按当前活动网络重算，停止监听时注销生命周期回调；新增 Robolectric 用例 foregroundResumeRechecksActiveNetworkAfterBackgroundStart，NetworkMonitorTest 5 项通过（快照 20261217-105626-15fe7508），提交 ea9c9da。未改公开接口、网络请求或断言。
- 根因三（测试等待）：首页头图增高后首篇可能尚未组合，离线/平台用例先滚动列表再确认节点；收藏撤销关闭失败时补充截图、层级与语义树取证，提交 65018f4。

## 2026-12-17 API37 完整回归

- 复验快照 20261217-103705-c3aa7c2b 的 8 项失败用例：6 项通过、2 项失败（均为离线收藏，等待「原文加载完成」超时），据此定位网络状态根因；证据 build/device-retest-api37.log。
- 最终快照 20261217-105301-2966b947（含上述修正）：应用 APK SHA256 B2FD192262CD4BC131A0AEA13133F8B7F7DEB1873FE6D988B4A7E71A755BC650，测试 APK 10309D3D0FDF2220C3A3D2B5A4D313815AFC80A48ED667DBDBC85E0BB980C997。安装后完整回归 120 项全部通过，0 失败、0 跳过，耗时 1040.383 秒，证据 build/device-full-api37-2.log。首轮失败日志保留，不作为通过证据。
- 硬件玻璃 GlassDeviceTest 1 项通过，证据 build/device-glass-api37-2.log；测试自行开启动画倍率并在结束时恢复。
- 设备动画倍率在全部设备工作结束后恢复为 0/0/0；std_api37 与 std_api26 租约均已释放。

## 2026-12-17 最终门禁

- Release 与基准：快照 20261217-111731-fb409d2e 成功，325 任务、5 分 47 秒。Release APK D1C31BC9AE341E4199BDD9DA754669EE95F2030E442169B5AB7084FB7395D2D0，基准 APK E85467764854B347F336079A1A8C8D6ADCCF423AFF9054501FCE454786AF4983；Debug 与测试 APK 哈希与设备回归所用一致。
- 默认候选：快照 20261217-112642-f0c5a06d（dusk + dusk-ui，80 任务、45 秒）。
- 性能门禁通过：主 AAR 1623393/1800000 字节，UI AAR 679021/750000，Release APK 6954387/7500000；JIT 首帧中位 1613.693447ms、匿名内存峰值 75348KiB；Profile 组 1314.933277ms、78228KiB，均在预算内，证据 build/performance-gate-api37-6.log、build/performance-api37-6。此前三次采样未通过：两次因宿主同时运行 4 台模拟器与并发构建争用超预算（2887.2/2547.3ms），重启设备后一次因目标进程未就绪失败（首迭代检测不到目标包），原始日志 build/device-performance-api37-3/4/5.log 与 performance-api37-3 保留；最后一次干净运行通过，未放宽预算。
- 合规通过：dusk 129 个制品、dusk-ui 132 个制品，各含 16 个原生库，16KB 装载段对齐全部达标；2.9.0 共 228 项依赖，公告零命中，7 项权限来源；证据 build/compliance-1129.log 与 build/dusk-2.9-compliance.json。
- 候选消费者通过：consumer-2.0 的 MigrationSampleTest 2 项、consumer-2.1 的 OfflineFirstSampleTest 6 项均 0 失败 0 跳过；同轮 assembleDebug、assembleRelease、verifySingleCoordinate、reportPomDependencies（pomDependencies=52）、verifyConsumerProguard、verifyR8Trimming 全部成功；证据 build/wbuild/20261216-214435-faebb78f 与 20261216-214435-e8130b94。
- starter 检查通过：starterCheck + assembleRelease 成功，快照 20261216-214055-a32e474d。
- 界面库完整测试：最终源码快照 20261217-114640-54f47022 执行 26 个测试类、110 项测试，0 失败、0 跳过，含 96×4 严格截图基线；dusk-ui 自 c338d4a 起无源码差异，Linux 96×4 严格基线结论继续有效。

## 2026-12-17 API26 适配

std_api26（实际 SDK 26）以 owner dusk29ui-42ae3c86 领取，安装与 API37 回归相同的最终 Debug/测试 APK（哈希一致），运行 WanRedesignLayoutDeviceTest 7 项、GlassDeviceTest 1 项、GalleryDeviceTest 3 项，共 11 项全部通过，0 失败、0 跳过，耗时 51.329 秒，证据 build/device-api26.log。列表与阅读页截图已拉回 build/evidence-api26，玻璃在 API26 按设计使用静态材质，未出现模糊采样或前景失真。

API34 未验证：std_api34 全程由 compose-entry-1215-9299 持有，dusk280_api34 属 2.8 收口任务，本轮未抢占、未安装、未干预。

## 未验证项

- 实体折叠屏、平板与真机未验证；截图与性能均为模拟器筛查。
- 16KB 仅做静态装载段对齐检查，未在 16KB 真机装载验证。
- API34 设备适配未验证（设备被占）。
- Linux 严格基线沿用 c338d4a 结论，未随本次 dusk 变更重跑；dusk-ui 源码零差异。

## 本轮提交

- ea9c9da fix(core): 前台恢复时重算网络连通状态
- c462084 fix(example): 主题分支切换保留阅读导航状态
- 65018f4 test(example): 修正首屏滚动等待并补充失败取证
- 3d177ec docs(ui): 补充 2.9 界面升级入口与开发状态

## 2026-12-18 发布性能门禁修复（事项 139）

### E2 实现清单

- 基点：`9bfc71b12a12159746f2e28fef25a31adb54069f`，分支 `fix/29-release-perf`；开始时工作区无差异。
- 失败现场：release.yml run `50203360706` 的 candidate job `154829826359`，设备回归 120/120 与启动基准 2/2 已完成，Profile 首帧中位数 `1951.974072ms` 超过既定 `1800ms`，release 作业跳过；本任务不创建标签、不启动发布。
- 已确认旧 `baseline-prof.txt` 与 2.8.0 完全相同。对 2.9 nonMinifiedRelease APK 的 Dex 方法表逐项核对，旧 Profile 的 876 条示例方法规则只有 660 条匹配，216 条已失效，且没有 `com/lzq/dusk/ui/` 方法规则；首次真实采集的 986 条示例与 152 条共享 UI 方法规则全部匹配。新版主题、玻璃材质及改版首屏的编译覆盖确实缺失，不能据此单独量化 UI 本身的额外耗时。
- 计划改动仅为重新生成的示例 Baseline Profile 和本记录，不修改视觉实现、公开 API、预算、性能断言或截图基线。
- 自测计划：Windows API37 同设备旧/新 Profile 两组各 5 次冷启动，原生 JUnit 与原始 JSON 完整性检查、`performance_gate.py`、Release APK 非空 `baseline.prof`、`:app:assembleRelease`、`:app:testDebugUnitTest`，以及推送后的四作业 CI。
- 构建与采集均在 Windows；Mac 仅作源码、证据与轻量 Python 检查。设备 owner 为 `task_8fadbb8b6744`，租用 `std_api37` / `emulator-5554`，1080×2400、420dpi、x86_64、SwiftShader，三项系统动画关闭；本地模拟器不代表 GitHub 候选或实体设备的绝对性能。
- 环境失败留档：长快照路径导致带时间戳的 Profile 输出路径达 274 字符，adb 拉取失败；默认微基准运行器另在 IsolationActivity 收尾超时。显式宏基准运行器与单类过滤能排除后者，但长路径下插件即使返回成功仍无新规则；不得把该次成功退出认定生成成功。后续使用获准入口与更短的独占快照根目录复验。

### E3 验证记录

验证进行中；以下结论待真实产物与原始样本补齐，不以历史通过替代本轮验证。
- 报告定稿提交见分支最新提交（本报告不记录自身哈希）。

### E3 验证完成（2026-12-18）

- Windows 快照 `20261218-102604-ad5ff9a5` 在 `std_api37` / `emulator-5554` 真实采集 2.9 Baseline Profile；生成文件 30,467 行（源文件提交后 30,467 行，SHA-256 `d8e48856f0433b4599ab54fd07b37d4eab61971f9065c719052d4599c4fdaced`）。相对旧 Profile，示例方法规则由 876 条失效比对恢复为 986 条匹配，并新增 51 条 `com/lzq/dusk/ui/` 类规则；新采集规则覆盖 2.9 首屏与首页滚动路径。
- Windows 快照 `20261218-110527-82b9e6cf` 完成 `:app:assembleRelease`、`:app:testDebugUnitTest` 与 `:benchmark:connectedBenchmarkReleaseAndroidTest`（StartupBenchmark 两项，JUnit `tests=2 failures=0 errors=0 skipped=0`）。原始 JSON 10 个样本：JIT `[1450.5254,1352.559,1370.7721,1475.5063,1376.7348]`，中位 `1376.7348ms`，匿名内存最大 `80108KiB`；Profile `[1252.0322,1243.0549,1226.4953,1220.0204,1207.4501]`，中位 `1226.4953ms`，匿名内存最大 `92520KiB`。本地模拟器仅用于同设备验证，GitHub runner 的绝对数值仍以 CI 为准。
- 使用新构建的 `dusk` / `dusk-ui` AAR（`1623657` / `679021` 字节）与 Release APK（`6954387` 字节）执行原始 `scripts/performance_gate.py`，输出全部通过：JIT `1376.7348/2000`、Profile `1226.4953/1800`、匿名内存 `80108/98304` 与 `92520/98304`；未修改 `scripts/performance_budget.json` 或门禁断言。Release APK `assets/dexopt/baseline.prof` 非空（16,989 bytes，SHA-256 `6a7326973426962dbabddbe22af6c04c027e23cc478ad8f6bdaae8de8ae6fcce`）。
- 构建日志：`build/wbuild/perf-after.log`、`build/wbuild/performance-gate-after.log`；原始 JSON/JUnit/APK/AAR 及提取 Profile 保留在 `build/wbuild/perf-after-artifacts/`。失败的路径检查与长路径采集日志保留在 `build/wbuild/profile-regenerate.log`、`build/wbuild/profile-short.log`，均未作为成功证据。
- 未验证项：本机模拟器与 GitHub candidate runner/实体设备存在环境差异；API34、实体折叠屏/平板/真机及本轮完整 120 项设备回归未重跑。四作业 CI 需推送后由协调者观察；本任务不触发 release.yml。
