# 2.6 可靠性与启动预算

## 崩溃后让用户选择

在 Application 配置插件，接入已有的 DuskCrashReporter 和 DuskAnalyticsSink。以下变量分别由宿主传入真实用户同意状态、诊断实现和埋点下游。

<!-- snippet:begin id=reliability.install source=dusk/src/test/kotlin/com/lzq/dusk/ReliabilitySample.kt -->
```kotlin
DuskMVX.initialize(application) {
    install(CorePlugin)
    install(CrashPlugin) {
        enabled = true
        recoveryEnabled = true
        chainPreviousHandler = true
    }
    install(TelemetryPlugin) {
        consent = analyticsAllowed
        crashReporter = hostReporter
        sinks.add(hostSink)
        jankStatsEnabled = true
        mainStallMillis = 500
        slowFrameMillis = 64
    }
}
DuskMVX.activateDeferred()
```
<!-- snippet:end id=reliability.install -->

恢复页默认关闭。`enabled` 留空时仅在非调试模式启用崩溃捕获。示例显式开启捕获，保留原处理链。开启后，主进程将异常类型与时间原子写入 noBackupFilesDir，然后继续原有崩溃处理链。下一次启动消费该标记。DuskComposeActivity 已包含恢复页，其他 Compose Activity 可在主题内用 `DuskCrashRecoveryHost { AppContent() }` 包住业务内容。恢复页崩溃不会重复写入同一凭据。

存在崩溃恢复待处理项时，`DuskComposeActivity` 仍遵守宿主 `isReadyForContent()` 首帧门闩，但最多等待 2000 毫秒，超时后放行首帧并回调 `onSplashScreenDismissed()`；普通启动没有超时放行，首帧停留完全由宿主决定。

用户选择发送时，框架至多调用一次 `DuskCrashReporter.report`。上下文仅有 `exceptionType` 和 `atMillis`，异常对象为本次恢复构造的占位对象。宿主负责诊断授权、异步入队和失败处置。选择直接继续或未安装上报器时，业务页照常打开。埋点同意开关单独控制统计事件。

## 进程死亡后的列表

在 ViewModel 中让 SavedStateHandle 持有已成功加载的页码。按筛选条件创建新控制器后再读取游标，筛选改变时一并清除旧游标。

<!-- snippet:begin id=reliability.cursor source=dusk/src/androidTest/kotlin/com/lzq/dusk/reliability/RecoveryActivity.kt -->
```kotlin
pages.restoreThrough(saved["cursor"] ?: 1)
viewModelScope.launch {
    pages.state.collect { if (it.page > 0) saved["cursor"] = it.page }
}
```
<!-- snippet:end id=reliability.cursor -->

在页面用 `rememberDuskPageState("filter", saved) { "全部" }` 保存筛选条件，使用 `rememberDuskPageState("scroll", saved, LazyListState.Saver) { LazyListState() }` 保存列表位置，将恢复出的 LazyListState 交给 DuskPagedContent。空控制器从第一页加载到目标页后一次性提交。默认最多恢复 20 页，越界回到首页，遇到短页提前停止。重试保持目标页。完整示例见 [RecoveryActivity](../dusk/src/androidTest/kotlin/com/lzq/dusk/reliability/RecoveryActivity.kt)。

## 定位阻塞和慢帧

本地 Debug 变体在前台、Telemetry 已激活且同意采集、JankStats 开启时监测。两个阈值单位都是毫秒，默认零表示关闭。连续阻塞只发一次 `dusk.main.stall`，单帧耗时达到阈值时发 `dusk.frame.slow`。事件带有 `durationMs` 和 `thresholdMs`。告警是应用内诊断信号，不能据此推断系统已经判定 ANR。发布 AAR 的心跳、阈值告警与调试面板入口为空实现，原有 JankStats 统计保持原行为。

宿主将自己的构建标记传入 `debug`，在调试版启动时为主线程启用 StrictMode，结合日志中的调用栈定位磁盘和网络访问。

<!-- snippet:begin id=reliability.strict source=dusk/src/test/kotlin/com/lzq/dusk/ReliabilitySample.kt -->
```kotlin
if (debug) {
    StrictMode.setThreadPolicy(
        StrictMode.ThreadPolicy.Builder(StrictMode.getThreadPolicy())
            .detectDiskReads().detectDiskWrites().detectNetwork().penaltyLog().build()
    )
}
```
<!-- snippet:end id=reliability.strict -->

## 冷启动、体积与内存门禁

权威预算来源是 [scripts/performance_budget.json](../scripts/performance_budget.json)，由 [scripts/performance_gate.py](../scripts/performance_gate.py) 读取并执行；下表是 2026-12-29 当前脚本值（与 2.11.5 候选预算口径一致），如数值调整须先改 JSON 并同步本文。门禁按字节和原始采样值比较，等于上限仍通过。

| 检查对象 | 上限（`performance_budget.json` 字段） |
| --- | ---: |
| 主库发布归档 | 1,900,000 字节（`mainAarBytes`，约 1.9 MB） |
| 界面库发布归档 | 950,000 字节（`uiAarBytes`，约 0.95 MB） |
| 暮光阅读发布安装包 | 7,500,000 字节（`releaseApkBytes`，约 7.5 MB） |
| 仅即时编译的冷启动首帧中位数 | 3,400 毫秒（`startupJitOnly`） |
| 安装基线配置后的冷启动首帧中位数 | 3,200 毫秒（`startupWithBaselineProfile`） |
| 两组各自的匿名常驻内存峰值 | 每组 98,304 KiB（`peakRssAnonKb`） |

在干净工作区设置 ANDROID_SERIAL 并指定一台 API 34 以上的空闲设备。需要更新启动路径时先运行 `bash gradlew -p examples/wanandroid :app:generateBaselineProfile` 并检查生成差异。日常验证使用已提交的 Profile。

```bash
bash gradlew :dusk:assembleRelease :dusk-ui:assembleRelease
bash gradlew -p examples/wanandroid :app:assembleRelease
bash gradlew -p examples/wanandroid :benchmark:connectedBenchmarkReleaseAndroidTest -PduskStartupGate=true -Pandroid.testInstrumentationRunnerArguments.class=com.example.duskmvx.wanandroid.benchmark.StartupBenchmark
python3 scripts/performance_gate.py
```

门禁检查发布安装包内的 Baseline Profile。Macrobenchmark 对基准变体分别以纯 JIT 和强制安装 Profile 的方式各冷启动五次。首帧使用原始耗时中位数，内存使用五次中最大的匿名常驻内存峰值（KiB），不含文件映射。缺组、样本缺失、JUnit 失败或跳过、超限均返回非零。Windows 构建机可用 `--library-root`、`--example-root` 指向回传目录，`--reports` 指向该轮唯一 JUnit XML 和 benchmarkData JSON 所在目录。发布候选工作流在设备回归后执行同一检查。模拟器结果仅适合做回归筛查。
