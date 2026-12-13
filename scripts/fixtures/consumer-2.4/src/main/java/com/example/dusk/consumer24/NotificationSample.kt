/**
 * @projectName com.example.dusk.consumer24
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 2.4 通知渠道的外部消费示例
 *
 * 渠道重要性创建后不可修改：`ensure` 只创建、不覆盖，重要性不一致时返回
 * `IMPORTANCE_LOWERED`，由宿主决定是否换新 id 重建。
 */
package com.example.dusk.consumer24

import com.lzq.dusk.Dusk
import com.lzq.dusk.core.notification.DuskChannelOutcome
import com.lzq.dusk.core.notification.DuskDefaultChannel
import com.lzq.dusk.core.notification.DuskNotificationChannelSpec
import com.lzq.dusk.core.notification.DuskNotificationImportance

/** 通知渠道的消费示例。 */
object NotificationSample {
    // region snippet:notification.ensure
    /** 幂等创建内置四类渠道；已存在的渠道一律不修改。 */
    fun ensureDefaults(): Map<DuskDefaultChannel, DuskChannelOutcome> =
        Dusk.notifications().defaults.mapValues { (_, spec) -> Dusk.notifications().ensure(spec) }
    // endregion

    // region snippet:notification.custom
    /** 按业务分组创建渠道；分组必须先创建，否则渠道不会出现在分组下。 */
    fun registerBusinessChannel(): DuskChannelOutcome {
        Dusk.notifications().createGroup("consumer24", "业务通知")
        return Dusk.notifications().ensure(
            DuskNotificationChannelSpec(
                id = "consumer24_message",
                name = "消息",
                importance = DuskNotificationImportance.HIGH,
                description = "账号与订单消息",
                groupId = "consumer24",
            ),
        )
    }
    // endregion
}
