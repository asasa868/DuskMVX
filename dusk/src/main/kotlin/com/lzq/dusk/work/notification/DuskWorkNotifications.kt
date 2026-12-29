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
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.work.runtime.DuskForegroundServiceType
import com.lzq.dusk.work.runtime.DuskWorkOptions
import java.util.concurrent.atomic.AtomicInteger

/** 后台任务的通知构造器。 */
internal object DuskWorkNotifications {
    /** 前台服务通知的基准标识；不传标识的任务使用它，框架下载 Worker 另行领取独立标识。 */
    const val FOREGROUND_NOTIFICATION_ID: Int = 0x0D05

    /** 下一个下载通知标识：从基准值之后单调递增，进程内不会把同一个标识发给两次下载。 */
    private val nextNotificationId = AtomicInteger(FOREGROUND_NOTIFICATION_ID)

    /**
     * 为一次下载任务领取独立的前台通知标识。
     *
     * 标识只增不减：并发下载各持各的标识，通知互不覆盖，也不会被别的任务结束时误删。
     */
    fun acquireNotificationId(): Int {
        while (true) {
            val candidate = nextNotificationId.incrementAndGet()
            if (candidate > FOREGROUND_NOTIFICATION_ID) return candidate
        }
    }

    /**
     * 确保通知渠道存在。
     *
     * 渠道创建属于系统资源，只在第一次展示前台通知时执行；重复调用是幂等的，
     * 文案变化时同步更新渠道名称与说明。
     */
    fun ensureChannel(context: Context, options: DuskWorkOptions) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val description = DuskErrorText.resolveKey(context, "dusk_text_work_channel_description")
        val existing = manager.getNotificationChannel(options.notificationChannelId)
        if (existing != null &&
            existing.name.toString() == options.notificationChannelName &&
            existing.description == description
        ) {
            return
        }
        val channel = NotificationChannel(
            options.notificationChannelId,
            options.notificationChannelName,
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            this.description = description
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
     * @param notificationId 本次任务独占的通知标识，默认使用基准标识。
     */
    fun foregroundInfo(
        context: Context,
        options: DuskWorkOptions,
        title: String,
        text: String,
        progress: Int = -1,
        max: Int = 0,
        notificationId: Int = FOREGROUND_NOTIFICATION_ID,
    ): ForegroundInfo {
        ensureChannel(context, options)
        val notification = buildNotification(context, options, title, text, progress, max)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val serviceType = when (options.foregroundServiceType) {
                DuskForegroundServiceType.DATA_SYNC -> ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            }
            ForegroundInfo(notificationId, notification, serviceType)
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    /** 取消指定任务的进度通知，只影响该任务自己的通知标识。 */
    fun cancel(context: Context, notificationId: Int = FOREGROUND_NOTIFICATION_ID) {
        context.getSystemService(NotificationManager::class.java)?.cancel(notificationId)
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
