<!--
 @projectName DuskMVX
 @author Lzq
 @date : Created by Lzq on 2026/12/15 08:26
 @version 2.7.0
 @description: 从 2.6 升级到 2.7

 与晨读模板和界面库源码同步维护。
-->

# 从 2.6 升级到 2.7

2.7 的[业务模块](dusk-2.7-modules.zh-CN.md)随界面库提供。旧项目无需迁移页面、注册额外插件或引入[晨读模板](dusk-2.7-starter.zh-CN.md)。JitPack 已于 2026-12-15 提供 [2.7.0 正式版](release.md#270--2026-12-15)。

| 升级后的坐标 | 升级操作 |
| --- | --- |
| 聚合入口 `com.github.asasa868:DuskMVX:2.7.0` | 只更新版本号。 |
| 主库 `com.github.asasa868.DuskMVX:dusk:2.7.0` | 保持单库依赖即可。需要业务页面时增加同版 `ui`。 |
| 界面库 `com.github.asasa868.DuskMVX:ui:2.7.0` | 更新版本号，显式声明的主库也同步更新。 |

暮光阅读默认使用公开聚合入口。运行 `bash gradlew -p examples/wanandroid :core:verifyPublishedCoordinate` 检查实际解析的坐标。联调源码时加 `-PduskPublicCoordinate=`。旧宿主复验命令见[发布后校验](release.md#三发布后校验)。

先运行原有单测和 Release 构建，检查依赖树中只有一套同版主库与界面库。新接入页面可在测试中替换账号、存储或推送来源，核对切换用户后的数据分区和退出行为。需要回退时先移除新增调用，再把所用坐标统一还原到原先的 2.6 版本。
