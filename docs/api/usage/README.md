# 中文用法指南索引

当前接入基线为公开 JitPack 1.1.0，插件初始化用法和支持范围已按该版本更新。标有 1.0.1 的专项指南保留原验证身份，不代表其中全部场景已在 1.1.0 重跑；具体场景的验证边界见对应指南与[接入支持表](../../integration.md#已验证组合与已知限制)。

## docs 通用指南

- [<p align="center"> DuskMVX</p>](../../../README.md) — `README.md`
- [DuskMVX 1.0.1 公开加密与时间 API 用法指南](public-encrypt-time.zh-CN.md) — `docs/api/usage/public-encrypt-time.zh-CN.md`
- [接入路径与能力目录](../../integration.md) — `docs/integration.md`
- [文件工具余量中文用法（1.0.1）](file-remaining.zh-CN.md) — `docs/api/usage/file-remaining.zh-CN.md`

## examples 示例指南

- [Java与文件工具补例](../../../examples/gradual-integration/catalog/java-extras/使用说明.md) — `examples/gradual-integration/catalog/java-extras/使用说明.md`
- [MVI 剩余公开契约消费者](../../../examples/gradual-integration/catalog/mvi-remaining/README.md) — `examples/gradual-integration/catalog/mvi-remaining/README.md`
- [network 公开契约映射说明](../../../examples/gradual-integration/catalog/network-contracts/使用说明.md) — `examples/gradual-integration/catalog/network-contracts/使用说明.md`
- [使用说明](../../../examples/gradual-integration/catalog/dawn-bridge-followup/使用说明.md) — `examples/gradual-integration/catalog/dawn-bridge-followup/使用说明.md`
- [公开契约消费者示例](../../../examples/gradual-integration/catalog/public-contracts/使用说明.md) — `examples/gradual-integration/catalog/public-contracts/使用说明.md`
- [公开常量的固定值调用](../../../examples/quick-start/catalog/algorithm-constants/使用说明.md) — `examples/quick-start/catalog/algorithm-constants/使用说明.md`
- [公开接口调用与预期结果](../../../examples/gradual-integration/catalog/app-contracts/使用说明.md) — `examples/gradual-integration/catalog/app-contracts/使用说明.md`
- [公开接口调用与预期结果](../../../examples/gradual-integration/catalog/architecture-remaining/使用说明.md) — `examples/gradual-integration/catalog/architecture-remaining/使用说明.md`
- [公开接口调用与预期结果](../../../examples/gradual-integration/catalog/components-remaining/使用说明.md) — `examples/gradual-integration/catalog/components-remaining/使用说明.md`
- [公开接口调用与预期结果](../../../examples/gradual-integration/catalog/streaming-remaining/使用说明.md) — `examples/gradual-integration/catalog/streaming-remaining/使用说明.md`
- [共享元素导航精确映射](../../../examples/gradual-integration/catalog/component-shared-elements/使用说明.md) — `examples/gradual-integration/catalog/component-shared-elements/使用说明.md`
- [剩余应用、网络和通知接口](../../../examples/gradual-integration/catalog/remaining49/使用说明.md) — `examples/gradual-integration/catalog/remaining49/使用说明.md`
- [包环境只读查询与版本边界](../../../examples/gradual-integration/catalog/package-environment/使用说明.md) — `examples/gradual-integration/catalog/package-environment/使用说明.md`
- [安卓图像、资源、尺寸、剪贴板与元数据公开消费示例](../../../examples/gradual-integration/catalog/android-platform/README.md) — `examples/gradual-integration/catalog/android-platform/README.md`
- [数据库公开候选调用索引](../../../examples/gradual-integration/catalog/room/api-index.md) — `examples/gradual-integration/catalog/room/api-index.md`
- [文件、执行、日志与网络工具接入示例](../../../examples/gradual-integration/catalog/io/使用说明.md) — `examples/gradual-integration/catalog/io/使用说明.md`
- [文件删除与移动十三项正常路径](../../../examples/gradual-integration/catalog/fileio-normal13/使用说明.md) — `examples/gradual-integration/catalog/fileio-normal13/使用说明.md`
- [普通活动导航公开重载示例](../../../examples/gradual-integration/catalog/activity-navigation/使用说明.md) — `examples/gradual-integration/catalog/activity-navigation/使用说明.md`
- [服务与通知公开消费补例](../../../examples/gradual-integration/catalog/service-notification/使用说明.md) — `examples/gradual-integration/catalog/service-notification/使用说明.md`
- [本组逐项接口索引](../../../examples/gradual-integration/catalog/android-platform/api-index.md) — `examples/gradual-integration/catalog/android-platform/api-index.md`
- [活动状态与生命周期](../../../examples/gradual-integration/catalog/activity-state/使用说明.md) — `examples/gradual-integration/catalog/activity-state/使用说明.md`
- [渐进接入中的页面、状态与模块](../../../examples/gradual-integration/catalog/architecture/README.md) — `examples/gradual-integration/catalog/architecture/README.md`
- [独立消费者的数据库接入与迁移](../../../examples/gradual-integration/catalog/room/README.md) — `examples/gradual-integration/catalog/room/README.md`
- [算法、格式与常量公开 API](../../../examples/quick-start/catalog/algorithm/README.md) — `examples/quick-start/catalog/algorithm/README.md`
- [线程分发、延迟和周期任务完成示例](../../../examples/gradual-integration/catalog/thread-completion44/使用说明.md) — `examples/gradual-integration/catalog/thread-completion44/使用说明.md`
- [视图与安全区剩余公开入口](../../../examples/gradual-integration/catalog/view-insets-remaining/使用说明.md) — `examples/gradual-integration/catalog/view-insets-remaining/使用说明.md`
- [设备工具剩余公开入口](../../../examples/gradual-integration/catalog/device-utility/使用说明.md) — `examples/gradual-integration/catalog/device-utility/使用说明.md`
- [设备环境能力与平台边界](../../../examples/gradual-integration/catalog/device-environment/使用说明.md) — `examples/gradual-integration/catalog/device-environment/使用说明.md`

## 1.1.0 插件初始化

- [Kotlin 插件式初始化（公开 1.3.0）](plugin-initialization.zh-CN.md)：最小接入、可选日志、结果处理、只读快照及旧入口共存；独立示例默认消费公开 1.3.0；历史 1.1.0 的三配置 Debug/R8 六包曾在 API 31 真机通过，当前验证范围见接入说明。
