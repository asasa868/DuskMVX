package com.example.duskmvx.catalog.servicenotification

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.ServiceConnection
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.components.acivity.ActivityLifecycleImpl
import com.lzq.dawn.util.components.service.ServiceUtils
import org.junit.Assert.assertSame
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.shadows.ShadowActivityManager
import org.robolectric.shadows.ShadowNotificationManager
import org.robolectric.util.ReflectionHelpers
import java.util.IdentityHashMap

/**
 * @projectName DuskMVX
 * @author Codex
 * @date 2026-11-29
 * @version 1.0
 * @description 隔离并恢复门面、生命周期、权限、通知与受控服务状态
 */
internal class ServiceNotificationFixture : AutoCloseable {
    private val lifecycle = ActivityLifecycleImpl.INSTANCE
    private val previousApplication =
        ReflectionHelpers.getStaticField(DawnBridge::class.java, "mApp") as Application?
    private val previousDebug = ReflectionHelpers.getStaticField(DawnBridge::class.java, "mIsDebug") as Boolean
    private val previousForegroundCount = ReflectionHelpers.getField<Int>(lifecycle, "mForegroundCount")
    private val previousConfigCount = ReflectionHelpers.getField<Int>(lifecycle, "mConfigCount")
    private val previousBackground = ReflectionHelpers.getField<Boolean>(lifecycle, "mIsBackground")
    private val previousActivities =
        ArrayList(ReflectionHelpers.getField<MutableList<Activity>>(lifecycle, "mActivityList"))
    private val previousExceptionHandler = Thread.getDefaultUncaughtExceptionHandler()
    private val applicationCallbacks = IdentityHashMap<Application, List<Application.ActivityLifecycleCallbacks>?>()

    lateinit var app: ServiceNotificationApplication
        private set

    lateinit var notificationManager: NotificationManager
        private set

    lateinit var notificationShadow: ShadowNotificationManager
        private set

    lateinit var activityManager: ActivityManager
        private set

    private lateinit var activityManagerShadow: ShadowActivityManager
    private var previousRunningServices: List<ActivityManager.RunningServiceInfo>? = null
    private var previousNotificationPermission: Int? = null
    private var previousNotificationsEnabled: Boolean? = null
    private var previousForegroundServiceStarts: List<Intent>? = null
    private var previousServiceStops: List<Intent>? = null
    private var previousServiceBindings: List<ServiceNotificationApplication.ServiceBindingRecord>? = null
    private var previousServiceUnbindings: List<ServiceConnection>? = null
    private var previousStopServiceResult: Boolean? = null
    private val ownedChannels = linkedSetOf<String>()
    private val ownedChannelGroups = linkedSetOf<String>()
    private val ownedNotifications = linkedSetOf<Pair<String?, Int>>()
    private var bridgeInitialized = false
    private var closed = false

    init {
        try {
            app = RuntimeEnvironment.getApplication() as ServiceNotificationApplication
            previousForegroundServiceStarts = app.foregroundServiceStarts.toList()
            previousServiceStops = app.serviceStops.toList()
            previousServiceBindings = app.serviceBindings.toList()
            previousServiceUnbindings = app.serviceUnbindings.toList()
            previousStopServiceResult = app.stopServiceResult
            app.foregroundServiceStarts.clear()
            app.serviceStops.clear()
            app.serviceBindings.clear()
            app.serviceUnbindings.clear()

            snapshotApplicationCallbacks(app)
            previousApplication?.let(::snapshotApplicationCallbacks)

            lifecycle.unInit(previousApplication ?: app)
            ReflectionHelpers.setStaticField(DawnBridge::class.java, "mApp", null)
            ReflectionHelpers.setField(lifecycle, "mForegroundCount", 0)
            ReflectionHelpers.setField(lifecycle, "mConfigCount", 0)
            ReflectionHelpers.setField(lifecycle, "mIsBackground", false)

            DawnBridge.init(app)
            bridgeInitialized = true
            assertSame(app, DawnBridge.app)

            notificationManager =
                app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationShadow = Shadows.shadowOf(notificationManager)
            previousNotificationsEnabled = notificationManager.areNotificationsEnabled()

            activityManager = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            activityManagerShadow = Shadows.shadowOf(activityManager)
            previousRunningServices = activityManager.getRunningServices(Int.MAX_VALUE).toList()
            previousNotificationPermission = app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
        } catch (failure: Throwable) {
            try {
                close()
            } catch (cleanup: Throwable) {
                failure.addSuppressed(cleanup)
            }
            throw failure
        }
    }

    fun ownChannel(id: String) {
        check(notificationManager.getNotificationChannel(id) == null) {
            "拒绝接管沙箱中已有的通道：$id"
        }
        ownedChannels += id
    }

    fun ownChannelGroup(id: String) {
        check(notificationManager.getNotificationChannelGroups().none { it.id == id }) {
            "拒绝接管沙箱中已有的通道组：$id"
        }
        ownedChannelGroups += id
    }

    fun ownDefaultChannelIfMissing(id: String) {
        if (notificationManager.getNotificationChannel(id) == null) {
            ownedChannels += id
        }
    }

    fun ownNotification(tag: String?, id: Int) {
        val existing = if (tag == null) notificationShadow.getNotification(id)
        else notificationShadow.getNotification(tag, id)
        check(existing == null) {
            "拒绝接管沙箱中已有的通知：$tag/$id"
        }
        ownedNotifications += tag to id
    }

    fun grantPostNotifications() {
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        check(app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    }

    fun denyPostNotifications() {
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        check(app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        check(app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_DENIED)
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        notificationShadow.setNotificationsEnabled(enabled)
    }

    override fun close() {
        if (closed) return
        closed = true
        val cleanupFailures = mutableListOf<Throwable>()
        fun attempt(action: () -> Unit) {
            try {
                action()
            } catch (failure: Throwable) {
                cleanupFailures += failure
            }
        }

        if (this::app.isInitialized) {
            attempt {
                val alreadyUnbound = app.serviceUnbindings.toList()
                app.serviceBindings.forEach { binding ->
                    if (alreadyUnbound.none { it === binding.connection }) {
                        if (bridgeInitialized) ServiceUtils.unbindService(binding.connection)
                        else app.unbindService(binding.connection)
                    }
                }
            }
            if (this::notificationManager.isInitialized) {
                attempt {
                    ownedNotifications.forEach { (tag, id) ->
                        if (tag == null) notificationManager.cancel(id)
                        else notificationManager.cancel(tag, id)
                    }
                }
                attempt { ownedChannels.forEach(notificationManager::deleteNotificationChannel) }
                attempt { ownedChannelGroups.forEach(notificationManager::deleteNotificationChannelGroup) }
            }
            if (previousRunningServices != null && this::activityManagerShadow.isInitialized) {
                attempt { activityManagerShadow.setServices(previousRunningServices!!) }
            }
            previousNotificationPermission?.let { permission ->
                attempt {
                    if (permission == PackageManager.PERMISSION_GRANTED) {
                        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        Shadows.shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
            previousNotificationsEnabled?.let { enabled ->
                if (this::notificationShadow.isInitialized) {
                    attempt { notificationShadow.setNotificationsEnabled(enabled) }
                }
            }
            previousForegroundServiceStarts?.let { previous ->
                app.foregroundServiceStarts.clear()
                app.foregroundServiceStarts.addAll(previous)
            }
            previousServiceStops?.let { previous ->
                app.serviceStops.clear()
                app.serviceStops.addAll(previous)
            }
            previousServiceBindings?.let { previous ->
                app.serviceBindings.clear()
                app.serviceBindings.addAll(previous)
            }
            previousServiceUnbindings?.let { previous ->
                app.serviceUnbindings.clear()
                app.serviceUnbindings.addAll(previous)
            }
            previousStopServiceResult?.let { app.stopServiceResult = it }
        }

        if (bridgeInitialized && this::app.isInitialized) {
            attempt { lifecycle.unInit(app) }
        }
        applicationCallbacks.forEach { (application, callbacks) ->
            attempt { restoreApplicationCallbacks(application, callbacks) }
        }
        attempt {
            val activities = ReflectionHelpers.getField<MutableList<Activity>>(lifecycle, "mActivityList")
            activities.clear()
            activities.addAll(previousActivities)
            ReflectionHelpers.setField(lifecycle, "mForegroundCount", previousForegroundCount)
            ReflectionHelpers.setField(lifecycle, "mConfigCount", previousConfigCount)
            ReflectionHelpers.setField(lifecycle, "mIsBackground", previousBackground)
        }
        attempt { ReflectionHelpers.setStaticField(DawnBridge::class.java, "mApp", previousApplication) }
        attempt { ReflectionHelpers.setStaticField(DawnBridge::class.java, "mIsDebug", previousDebug) }
        attempt { Thread.setDefaultUncaughtExceptionHandler(previousExceptionHandler) }

        if (cleanupFailures.isNotEmpty()) {
            val failure = AssertionError("服务通知沙箱清理失败")
            cleanupFailures.forEach(failure::addSuppressed)
            throw failure
        }
    }

    private fun snapshotApplicationCallbacks(application: Application) {
        if (applicationCallbacks.containsKey(application)) return
        val callbacks = ReflectionHelpers.getField<MutableList<Application.ActivityLifecycleCallbacks>?>(
            application,
            "mActivityLifecycleCallbacks"
        )
        applicationCallbacks[application] = callbacks?.toList()
    }

    private fun restoreApplicationCallbacks(
        application: Application,
        callbacks: List<Application.ActivityLifecycleCallbacks>?
    ) {
        if (callbacks == null) {
            ReflectionHelpers.setField(application, "mActivityLifecycleCallbacks", null)
            return
        }
        val current = ReflectionHelpers.getField<MutableList<Application.ActivityLifecycleCallbacks>?>(
            application,
            "mActivityLifecycleCallbacks"
        )
        if (current == null) {
            ReflectionHelpers.setField(application, "mActivityLifecycleCallbacks", ArrayList(callbacks))
        } else {
            current.clear()
            current.addAll(callbacks)
        }
    }
}
