/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:30
 * @version 2.1.0
 * @description: 后台任务通知与前台服务信息
 *
 * 通知渠道按需懒建，安装插件时不触碰系统服务；
 * 前台服务类型在 API 29 及以上显式声明为数据同步，满足 API 34 的类型校验。
 */
package com.lzq.dusk.work.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo
import com.lzq.dusk.work.runtime.DuskForegroundServiceType
import com.lzq.dusk.work.runtime.DuskWorkOptions

/** 后台任务的通知构造器。 */
internal object DuskWorkNotifications {
    /** 前台服务通知的固定标识，同一时刻只保留一条进度通知。 */
    const val FOREGROUND_NOTIFICATION_ID: Int = 0x0D05

    /**
     * 确保通知渠道存在。
     *
     * 渠道创建属于系统资源，只在第一次展示前台通知时执行；重复调用是幂等的。
     */
    fun ensureChannel(context: Context, options: DuskWorkOptions) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(options.notificationChannelId) != null) return
        val channel = NotificationChannel(
            options.notificationChannelId,
            options.notificationChannelName,
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "下载与离线任务的后台进度"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    /**
     * 构造前台服务信息。
     *
     * @param title 通知标题。
     * @param text 通知正文。
     * @param progress 已完成进度，负值表示未知。
     * @param max 进度总量，非正值表示不确定进度。
     */
    fun foregroundInfo(
        context: Context,
        options: DuskWorkOptions,
        title: String,
        text: String,
        progress: Int = -1,
        max: Int = 0,
    ): ForegroundInfo {
        ensureChannel(context, options)
        val notification = buildNotification(context, options, title, text, progress, max)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val serviceType = when (options.foregroundServiceType) {
                DuskForegroundServiceType.DATA_SYNC -> ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            }
            ForegroundInfo(FOREGROUND_NOTIFICATION_ID, notification, serviceType)
        } else {
            ForegroundInfo(FOREGROUND_NOTIFICATION_ID, notification)
        }
    }

    /** 取消进度通知，任务结束时调用。 */
    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(FOREGROUND_NOTIFICATION_ID)
    }

    /** 构造进度通知本体。 */
    private fun buildNotification(
        context: Context,
        options: DuskWorkOptions,
        title: String,
        text: String,
        progress: Int,
        max: Int,
    ): Notification {
        val indeterminate = progress < 0 || max <= 0
        return NotificationCompat.Builder(context, options.notificationChannelId)
            .setSmallIcon(options.smallIcon)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(max.coerceAtLeast(0), progress.coerceAtLeast(0), indeterminate)
            .build()
    }
}
