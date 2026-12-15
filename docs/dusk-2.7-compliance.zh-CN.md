<!--
 @projectName DuskMVX
 @author Lzq
 @date : Created by Lzq on 2026/12/15 08:36
 @version 2.7.0
 @description: 运行依赖与权限复核

 每次升级由维护者检查新增来源与宿主影响。
-->

# 运行依赖与权限复核

[2.7.0 正式版](release.md#270--2026-12-15) 的依赖与权限以本版清单为准。从 2.7 起，每次改版本、依赖、权限或插件都要更新[清单](dusk-2.7-compliance.json)。`modules` 按双库列出 Release 运行依赖的 SDK 坐标和实际版本，`licenses` 来自 POM 或其父级，`permissions` 按 AAR 记录权限来源，`advisories` 记录 OSV 的 Maven 版本匹配结果。命中时输出公告编号和已知别名（含 CVE），阻止写入或放行。空结果只代表查询时没有命中。

## 每版核对

```bash
bash gradlew -I scripts/compliance.gradle :dusk:complianceInputs :dusk-ui:complianceInputs --no-daemon --stacktrace
python3 scripts/compliance.py
```

Windows 回传报告时给 Python 加 `--build build/wbuild/<快照名>`。确认变更后才加 `--write`，审阅版本、依赖增删、许可证和权限差异，将清单随升级提交。CI 与发布流程都执行只读对比。新许可证须先审查并更新脚本许可列表。公告命中须升级或移除依赖，重新生成输入。网络、解析或清单校验失败时检查日志，不沿用上次的查询结果。

## 宿主接入检查

| 能力 | 确认事项 |
| --- | --- |
| 遥测与推送 | 核对宿主注册的上报器、推送通道、收集字段、接收方及同意撤回。宿主自行添加的 SDK 和通知权限需另查。 |
| CameraX 与录音 | 核对 CAMERA 和 RECORD_AUDIO，仅在对应功能需要时申请。拒绝后提供退出路径。 |
| 网络、媒体与后台任务 | 核对 OkHttp 的 INTERNET、Media3 和 WorkManager 的联网状态、唤醒、开机及前台服务权限，确认所用服务类型。 |
| 生物识别与接收器 | 核对 AndroidX Biometric 的生物识别和旧指纹权限，以及 Core 的应用内动态接收器权限。 |

清单按发布库和传递依赖声明统计，不能推断实际调用、授权情况或数据流。交付前还要核对宿主最终合并清单、第三方服务配置和实际采集行为。调试包的最小化策略见[问题定位配方](dusk-2.7-operations.zh-CN.md)。
