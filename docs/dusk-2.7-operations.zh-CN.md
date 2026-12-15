<!--
 @projectName DuskMVX
 @author Lzq
 @date : Created by Lzq on 2026/12/15 08:36
 @version 2.7.0
 @description: 从线上症状到本地诊断

 片段来自设备与面板测试。
-->

# 从线上症状到本地诊断

记录用户同意提供的版本、时间、设备和操作路径，用相同数据量的测试账号复现。线上只使用已获授权的遥测和崩溃报告。新增类型仅在主库 Debug 源码变体中提供。联调时用源码替换主库，在宿主 `src/debug` 调用，设置 `CorePlugin` 的 `debug = true` 并确认 `DuskDebug.enabled`。[2.7.0 公开 AAR](release.md#270--2026-12-15) 不含这些调试入口。

## 首屏慢，还是滚动慢

先获得采集同意并启用 Telemetry 和 JankStats。首屏可操作且前台 Activity 已就绪时调用 `Dusk.telemetry().reportFullyDrawn()`。打开 `DuskDebugPanel()` 或单独放入 `DuskPerformancePanel()`，每半秒刷新一次。可替换默认展示。

<!-- snippet:begin id=ops.panel source=dusk/src/testDebug/kotlin/com/lzq/dusk/debug/PerformancePanelTest.kt -->
```kotlin
DuskPerformancePanel { Text("卡顿 "+it.jank+" 帧，共 "+it.frames+" 帧") }
```
<!-- snippet:end id=ops.panel -->

| 现象 | 验证步骤 |
| --- | --- |
| 启动插件累计耗时增加 | 对比初始化快照的 STARTUP 插件耗时，逐个推迟非必要初始化。并发耗时会叠加，首帧另看[启动基准](dusk-2.6-reliability.zh-CN.md)。 |
| 插件稳定但完整绘制变慢 | TTFD 从进程启动计到首次完整绘制标记。对齐请求、数据处理和渲染耗时。显示横线时检查前台状态、采集同意和标记时机。 |
| 滚动期间卡顿帧增长 | 用同一路径前后的卡顿帧和总帧差值计算比例，结合最近帧耗时、慢帧事件和主线程栈复测。撤销同意会清空帧和完整绘制样本。 |

## 只有部分账号遇到问题

[设备用例](../dusk/src/androidTest/kotlin/com/lzq/dusk/debug/OperationsDeviceTest.kt)让回环服务返回 `{"home":{"value":"true"}}`。在协程里加载，接入时换成 HTTPS 地址、稳定匿名分桶键和按环境隔离的 `KeyValueStoreFeatureFlagStore`。GET 请求不附加分桶键。

<!-- snippet:begin id=ops.remote source=dusk/src/androidTest/kotlin/com/lzq/dusk/debug/OperationsDeviceTest.kt -->
```kotlin
val remote = RemoteFlags(server.url("/rules"), "device", mapOf("home" to "false"), store)
remote.flags.load()
assertEquals(FlagOrigin.REMOTE, remote.origin.value)
assertTrue(remote.flags.boolean("home"))
```
<!-- snippet:end id=ops.remote -->

增加 `"percent":40` 命中 40 个桶，默认覆盖全部。对键名、零字符和分桶键求 SHA-256，取前四字节无符号大端值模 100。只接受默认表内的键和 0 到 100 的整数百分比。切换账号时重建实例，缓存规则按新账号重算。

观察 `remote.flags.values` 和 `remote.origin`。调用 `remote.flags.refresh()` 后，REMOTE_UNSAVED 表示远端生效但缓存写入失败。断网、响应非成功、超过 64 KiB 或规则非法时先尝试 CACHE，再回到 DEFAULTS。回退时刷新也可成功，依据 origin 判断来源。用 `remote.flags.override("home", null)` 清掉本地覆盖，再只改命中规则复测。

## 请求失败或操作中断

确认 `DuskDebug.captureActive`，客户端应在调试插件挂载后创建。在已有的 `install(LoggingPlugin)` 中调用 `sink(DiagnosticBundle.shared.sink)`。清空抓包，复现一次，从面板导出并选择接收应用。也可像设备用例一样使用独立实例。

<!-- snippet:begin id=ops.bundle source=dusk/src/androidTest/kotlin/com/lzq/dusk/debug/OperationsDeviceTest.kt -->
```kotlin
val bundle = DiagnosticBundle()
bundle.sink.log(LogLevel.INFO, "tag", "private", null)
ZipFile(bundle.export(app)).use { zip ->
    assertEquals(3, zip.size())
    zip.getInputStream(zip.getEntry("screenshot.png")).use { image ->
        assertEquals(800, BitmapFactory.decodeStream(image).width)
    }
}
```
<!-- snippet:end id=ops.bundle -->

默认文件位于 `cacheDir/share/dusk-<UUID>.zip`。用 `bundle.export(app, directory)` 指定私有目录。DuskShare 限于缓存或文件目录下的 share 子目录。排查后由宿主删除归档。

- `network.har` 保留时间、方法白名单、状态码和时长。URL 统一替换，头、参数、Cookie 和正文均省略。按时间和 5xx 状态对照服务端记录。
- `logs.txt` 提供指标摘要和最近 256 条日志的时间、级别与异常标记。未注册日志出口时只有摘要。
- `screenshot.png` 是专门绘制的指标视图截图，宽 800 像素，避免截入业务窗口。对照同一操作前后的卡顿计数。

修复后固定设备、分桶和操作路径复测，记录指标变化并补充回归用例。交付前[复核依赖与权限](dusk-2.7-compliance.zh-CN.md)。
