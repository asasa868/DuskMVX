/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 调试能力配置
 *
 * 默认跟随 `Core.debug`；Release 构建即使显式开启也会被强制关闭。
 */
package com.lzq.dusk.debug.plugin

/** 调试插件配置，宿主在 `install(DebugPlugin)` 中微调；安装时读取并冻结，之后修改配置不影响运行时。 */
class DebugConfig {
    /** 空值表示跟随 `Core.debug`；显式 `false` 时关闭全部调试能力。 */
    var enabled: Boolean? = null

    /** 环形缓冲上限，默认 200；安装时收敛到 1..10000。 */
    var captureLimit: Int = 200

    /** 响应体预览字节上限，默认 1024；安装时收敛到 1..65536。 */
    var captureBodyPreviewBytes: Int = 1024
}
