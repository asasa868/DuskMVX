/**
 * @projectName com.lzq.dusk.core.notification
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 17:12
 * @version 2.8.0
 * @description: 通知样式测试
 *
 * 验证系统通知的实际附加字段和渠道映射。
 */
package com.lzq.dusk.core.notification

import android.app.*
import android.content.Intent
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskNotificationsTest {
    private val icon = android.R.drawable.ic_dialog_info
    private val app = ApplicationProvider.getApplicationContext<Application>()
    @Before fun init() { DuskContainer.reset(); DuskContainer.current().application = app }
    @After fun reset() { DuskContainer.reset() }

    @Test fun actionsAndStyle() {
        val click = PendingIntent.getActivity(app, 0, Intent(app, Activity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val action = Notification.Action.Builder(null, "查看", click).build()
        val text = DuskNotifications.text("阅读", "山谷日出", icon).addAction(action).build()
        assertEquals("山谷日出", text.extras.getCharSequence(Notification.EXTRA_BIG_TEXT))
        assertEquals("查看", text.actions.single().title)
        assertEquals(DuskNotificationChannels.defaults.getValue(DuskDefaultChannel.MESSAGE).id, text.channelId)
        val image = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        val picture = DuskNotifications.picture("阅读", "插图", icon, image).build()
        assertEquals(Notification.BigPictureStyle::class.java.name, picture.extras.getString(Notification.EXTRA_TEMPLATE))
        assertEquals(DuskNotificationChannels.defaults.getValue(DuskDefaultChannel.MEDIA).id, picture.channelId)
    }

    @Test fun postingRequiresPermissionAndAnEnabledChannel() {
        val notice = DuskNotifications.text("阅读", "通知权限", icon).build()
        val permission = android.Manifest.permission.POST_NOTIFICATIONS
        val manager = app.getSystemService(NotificationManager::class.java)
        shadowOf(app).denyPermissions(permission)
        assertFalse(DuskNotifications.post(28, notice))
        assertTrue(manager.activeNotifications.isEmpty())

        shadowOf(app).grantPermissions(permission)
        assertTrue(DuskNotifications.post(28, notice))
        assertEquals(28, manager.activeNotifications.single().id)
        DuskNotificationChannels.delete(notice.channelId)
        assertFalse(DuskNotifications.post(29, notice))
    }

    @Test fun progressAndSuppression() {
        val task = DuskNotifications.progress("缓存", icon, 3, 4).build()
        assertEquals(3, task.extras.getInt(Notification.EXTRA_PROGRESS))
        assertEquals(4, task.extras.getInt(Notification.EXTRA_PROGRESS_MAX))
        assertTrue(DuskNotifications.progress("缓存", icon, 0, null).build().extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE))
        assertThrows(IllegalArgumentException::class.java) { DuskNotifications.progress("缓存", icon, 5, 4) }
        DuskNotificationChannels.delete(task.channelId)
        assertFalse(DuskNotifications.post(1, task))
    }
}
