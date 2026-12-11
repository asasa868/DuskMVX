# 中文用法指南索引

当前接入基线为公开 JitPack 1.7.0，插件初始化、分页与权限用法和支持范围已按该版本更新。标有 1.0.1 的专项指南保留原验证身份，不代表其中全部场景已在 1.5.0 重跑；具体场景的验证边界见对应指南与[接入支持表](../../integration.md#已验证组合与已知限制)。

## 2.0 迁移与回退

- [1.7 → 2.0 逐项迁移对照表](../../dusk-2.0-migration-from-1.7.zh-CN.md)：按模块给出 1.x 用法、2.0 用法与差异原因，代码块同源绑定可编译源码。
- [从 2.0 回退到 1.7.0 指南](../../dusk-2.0-rollback-to-1.7.zh-CN.md)：坐标切换、API 回退与回退后验证。
- [2.0 快速入门](../../dusk-2.0-quick-start.zh-CN.md)：唯一制品坐标、零配置启动与九条可编译配方。

## docs 通用指南

- [<p align="center"> DuskMVX</p>](../../../README.md) — `README.md`
- [DuskMVX 1.0.1 公开加密与时间 API 用法指南](public-encrypt-time.zh-CN.md) — `docs/api/usage/public-encrypt-time.zh-CN.md`
- [接入路径与能力目录](../../integration.md) — `docs/integration.md`
- [文件工具余量中文用法（1.0.1）](file-remaining.zh-CN.md) — `docs/api/usage/file-remaining.zh-CN.md`

## examples 示例指南

- [暮光阅读独立工程](../../../examples/wanandroid/)：2.0 唯一可执行消费者，覆盖 53 个官方接口、单层插件覆盖、Tink 会话存储与 WebView 阅读；可编译配方见 [2.0 快速入门](../../dusk-2.0-quick-start.zh-CN.md)。

## 1.7.0 新增模块指南

- [网络信封与自定义转换器](network-envelope-converters.zh-CN.md)：`DawnNetWork`、`DawnHttpResult`、`IResponseCode`、`IResponseEnvelopeParser` 与转换器工厂。
- [Room 多库、迁移与加密边界](room-multidb-migration.zh-CN.md)：`DawnRoom` 注册表、`DatabaseConfig` 全字段与事务边界。
- [页面状态与任务策略](page-state-task-policy.zh-CN.md)：`PageController` 状态、一次性效果与三种任务策略。
- [页面基类与生命周期](page-base-lifecycle.zh-CN.md)：根页面、MVVM/MVI 基类、事件总线与加载弹窗。
- [MVVM/MVI 迁移对照](mvvm-mvi-migration.zh-CN.md)：既有模型到单向流的迁移路径。
- [高频工具集](high-frequency-utils.zh-CN.md)：日志、网络、文件、时间、通知与设备工具的常用入口。

## 插件初始化

- [Kotlin 插件式初始化（公开 1.5.0）](plugin-initialization.zh-CN.md)：最小接入、可选日志、结果处理、只读快照及旧入口共存；暮光阅读宿主固定校验公开坐标与摘要，并提供 init.snapshot、init.repeat、init.ksp 用法；历史 1.1.0 的三配置 Debug/R8 六包曾在 API 31 真机通过，当前验证范围见接入说明。
