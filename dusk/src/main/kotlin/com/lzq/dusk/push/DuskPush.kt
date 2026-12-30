/**
 * @projectName com.lzq.dusk.push
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 推送能力入口
 *
 * 隐私约定：宿主必须在用户同意隐私政策后才调用 `Dusk.activateDeferred()`；
 * 插件在 `Application` 阶段不注册任何通道，也不读取任何 Token。
 */
package com.lzq.dusk.push

import androidx.annotation.AnyThread
import com.lzq.dusk.push.client.DuskPushClient
import com.lzq.dusk.push.plugin.PushRuntime

/** 通知权限的稳定字符串值，避免低版本构建内联 API 33 平台常量。 */
internal const val POST_NOTIFICATIONS_PERMISSION = "android.permission.POST_NOTIFICATIONS"

/** 推送能力门面。 */
@AnyThread
object DuskPush {
    /**
     * 返回当前推送客户端。
     *
     * @throws IllegalStateException 插件尚未安装、已回滚或配置显式关闭时抛出。
     */
    fun client(): DuskPushClient = PushRuntime.client()

    /** 通知权限名；API 33 以下申请该权限会直接视为已授权。 */
    fun notificationPermission(): String = POST_NOTIFICATIONS_PERMISSION
}
