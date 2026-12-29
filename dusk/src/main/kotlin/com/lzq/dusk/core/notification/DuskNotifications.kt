/**
 * @projectName com.lzq.dusk.core.notification
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 17:12
 * @version 2.8.0
 * @description: 系统通知样式与发送
 *
 * 创建时只确保指定渠道，发送时再检查系统和用户设置。
 */
package com.lzq.dusk.core.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.annotation.RequiresPermission
import androidx.annotation.AnyThread
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorText

/** 只负责格式和渠道，不隐式申请权限。 */
@AnyThread
object DuskNotifications {
    private val app: Context get() = checkNotNull(DuskContainer.current().application) {
        DuskErrorText.resolveKey("dusk_error_notification_initialize_core_plugin_first")
    }

    fun builder(
        title: CharSequence,
        body: CharSequence,
        icon: Int,
        channel: DuskNotificationChannelSpec = DuskNotificationChannels.defaults.getValue(DuskDefaultChannel.MESSAGE),
    ): Notification.Builder {
        require(icon != 0 && title.isNotBlank()) {
            DuskErrorText.resolveKey("dusk_error_notification_icon_title_required")
        }
        DuskNotificationChannels.ensure(channel)
        return Notification.Builder(app, channel.id).setSmallIcon(icon).setContentTitle(title).setContentText(body)
    }

    fun text(title: String, body: String, icon: Int): Notification.Builder =
        builder(title, body, icon).setStyle(Notification.BigTextStyle().bigText(body))

    fun picture(title: String, body: String, icon: Int, image: Bitmap): Notification.Builder {
        require(!image.isRecycled) {
            DuskErrorText.resolveKey("dusk_error_notification_image_recycled")
        }
        return builder(title, body, icon, DuskNotificationChannels.defaults.getValue(DuskDefaultChannel.MEDIA))
            .setStyle(Notification.BigPictureStyle().bigPicture(image).setSummaryText(body))
    }

    /** 总量为空表示未知进度；已完成时允许用户划走。 */
    fun progress(title: String, icon: Int, current: Int, total: Int?): Notification.Builder {
        require(current >= 0 && (total == null || total > 0 && current <= total)) {
            DuskErrorText.resolveKey("dusk_error_notification_progress_out_of_range")
        }
        return builder(title, if (total == null) "" else "$current / $total", icon, DuskNotificationChannels.defaults.getValue(DuskDefaultChannel.DOWNLOAD))
            .setProgress(total ?: 0, current, total == null).setOnlyAlertOnce(true).setOngoing(current != total)
    }

    /** 仅在安卓十三及以上需要通知权限。未获授权、应用或渠道被停用时返回假。 */
    @RequiresPermission(value = Manifest.permission.POST_NOTIFICATIONS, conditional = true)
    fun post(id: Int, notification: Notification): Boolean {
        val context = app
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED) return false
        if (!manager.areNotificationsEnabled()) return false
        val channel = manager.getNotificationChannel(notification.channelId) ?: return false
        if (channel.importance == NotificationManager.IMPORTANCE_NONE) return false
        if (Build.VERSION.SDK_INT >= 28 && channel.group?.let { manager.getNotificationChannelGroup(it)?.isBlocked } == true) return false
        return try {
            manager.notify(id, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}
