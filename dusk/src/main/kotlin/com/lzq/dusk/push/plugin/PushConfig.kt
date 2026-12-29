/**
 * @projectName com.lzq.dusk.push
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 推送插件配置
 *
 * 插件默认 `DEFERRED`；宿主确认隐私同意后再调用 `Dusk.activateDeferred()`，
 * 插件自身不会在 `Application` 阶段注册任何适配器。
 */
package com.lzq.dusk.push.plugin

/** 推送插件配置，宿主在 `install(PushPlugin)` 中微调；安装时复制，之后修改配置不影响运行时。 */
class PushConfig {
    /** 空值等同启用；显式 `false` 时不创建客户端，`DuskPush.client()` 保持不可用。 */
    var enabled: Boolean? = null

    /** 点击携带 `clickUri` 时是否自动交给 core 的 URI 注册表，默认开启。 */
    var autoRouteClicks: Boolean = true

    /** 冻结为不可变安装选项。 */
    internal fun snapshot(): PushOptions = PushOptions(
        enabled = enabled,
        autoRouteClicks = autoRouteClicks,
    )
}

/** 安装期冻结的推送选项。 */
internal class PushOptions(
    val enabled: Boolean?,
    val autoRouteClicks: Boolean,
)
