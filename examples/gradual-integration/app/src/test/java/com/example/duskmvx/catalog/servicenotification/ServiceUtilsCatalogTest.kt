package com.example.duskmvx.catalog.servicenotification

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.IBinder
import com.lzq.dawn.util.components.service.ServiceUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX
 * @author Codex
 * @date 2026-11-29
 * @version 1.0
 * @description 通过受控应用记录直接验证服务公开重载的派发结果
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = ServiceNotificationApplication::class)
class ServiceUtilsCatalogTest {
    @Test
    fun startServiceByClassNameRecordsForegroundTargetAndStoppedPackageFlag() {
        val fixture = ServiceNotificationFixture()
        try {
            val target = ServiceNotificationTargetService::class.java
            ServiceUtils.startService(target.name)

            assertEquals(1, fixture.app.foregroundServiceStarts.size)
            val actual = fixture.app.foregroundServiceStarts.single()
            val component = actual.component
            assertNotNull(component)
            assertEquals(fixture.app.packageName, component!!.packageName)
            assertEquals(target.name, component.className)
            assertEquals(Intent.FLAG_INCLUDE_STOPPED_PACKAGES, actual.flags)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun startServiceByClassRecordsForegroundTargetAndStoppedPackageFlag() {
        val fixture = ServiceNotificationFixture()
        try {
            val target = ServiceNotificationTargetService::class.java
            ServiceUtils.startService(target)

            assertEquals(1, fixture.app.foregroundServiceStarts.size)
            val actual = fixture.app.foregroundServiceStarts.single()
            val component = actual.component
            assertNotNull(component)
            assertEquals(fixture.app.packageName, component!!.packageName)
            assertEquals(target.name, component.className)
            assertEquals(Intent.FLAG_INCLUDE_STOPPED_PACKAGES, actual.flags)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun startServiceByIntentReplacesFlagsAndPreservesTargetAndAction() {
        val fixture = ServiceNotificationFixture()
        try {
            val target = ServiceNotificationTargetService::class.java
            val intent = Intent(fixture.app, target)
                .setAction("com.example.duskmvx.catalog.START_FIXED")
                .setData(Uri.parse("content://catalog/service/start"))
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ServiceUtils.startService(intent)

            assertEquals(1, fixture.app.foregroundServiceStarts.size)
            val actual = fixture.app.foregroundServiceStarts.single()
            assertEquals(ComponentName(fixture.app, target), actual.component)
            assertEquals("com.example.duskmvx.catalog.START_FIXED", actual.action)
            assertEquals(Uri.parse("content://catalog/service/start"), actual.data)
            assertEquals(Intent.FLAG_INCLUDE_STOPPED_PACKAGES, actual.flags)
            assertEquals(Intent.FLAG_INCLUDE_STOPPED_PACKAGES, intent.flags)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun startServiceByMissingClassNameDoesNotRecordForegroundDispatch() {
        val fixture = ServiceNotificationFixture()
        try {
            ServiceUtils.startService("com.example.duskmvx.catalog.servicenotification.MissingService")

            assertTrue(fixture.app.foregroundServiceStarts.isEmpty())
        } finally {
            fixture.close()
        }
    }

    @Test
    fun bindServiceByClassNameRecordsIntentConnectionAndFlags() {
        val fixture = ServiceNotificationFixture()
        try {
            val target = ServiceNotificationTargetService::class.java
            val connection = recordingConnection()
            val flags = Context.BIND_AUTO_CREATE or Context.BIND_NOT_FOREGROUND
            ServiceUtils.bindService(target.name, connection, flags)

            assertEquals(1, fixture.app.serviceBindings.size)
            val actual = fixture.app.serviceBindings.single()
            assertEquals(ComponentName(fixture.app, target), actual.intent.component)
            assertSame(connection, actual.connection)
            assertEquals(flags, actual.flags)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun bindServiceByClassRecordsIntentConnectionAndFlags() {
        val fixture = ServiceNotificationFixture()
        try {
            val target = ServiceNotificationTargetService::class.java
            val connection = recordingConnection()
            val flags = Context.BIND_AUTO_CREATE or Context.BIND_ABOVE_CLIENT
            ServiceUtils.bindService(target, connection, flags)

            assertEquals(1, fixture.app.serviceBindings.size)
            val actual = fixture.app.serviceBindings.single()
            assertEquals(ComponentName(fixture.app, target), actual.intent.component)
            assertSame(connection, actual.connection)
            assertEquals(flags, actual.flags)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun bindServiceByIntentPreservesActionTargetConnectionAndFlags() {
        val fixture = ServiceNotificationFixture()
        try {
            val target = ServiceNotificationTargetService::class.java
            val connection = recordingConnection()
            val intent = Intent(fixture.app, target).setAction("com.example.duskmvx.catalog.BIND_FIXED")
            val flags = Context.BIND_AUTO_CREATE or Context.BIND_WAIVE_PRIORITY
            ServiceUtils.bindService(intent, connection, flags)

            assertEquals(1, fixture.app.serviceBindings.size)
            val actual = fixture.app.serviceBindings.single()
            assertEquals(ComponentName(fixture.app, target), actual.intent.component)
            assertEquals("com.example.duskmvx.catalog.BIND_FIXED", actual.intent.action)
            assertSame(connection, actual.connection)
            assertEquals(flags, actual.flags)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun bindServiceByMissingClassNameDoesNotRecordBinding() {
        val fixture = ServiceNotificationFixture()
        try {
            ServiceUtils.bindService(
                "com.example.duskmvx.catalog.servicenotification.MissingService",
                recordingConnection(),
                Context.BIND_AUTO_CREATE
            )

            assertTrue(fixture.app.serviceBindings.isEmpty())
        } finally {
            fixture.close()
        }
    }

    @Test
    fun unbindServiceRecordsTheExactConnectionAfterBinding() {
        val fixture = ServiceNotificationFixture()
        try {
            val connection = recordingConnection()
            ServiceUtils.bindService(
                ServiceNotificationTargetService::class.java,
                connection,
                Context.BIND_AUTO_CREATE
            )
            assertEquals(1, fixture.app.serviceBindings.size)

            ServiceUtils.unbindService(connection)

            assertEquals(1, fixture.app.serviceUnbindings.size)
            assertSame(connection, fixture.app.serviceUnbindings.single())
        } finally {
            fixture.close()
        }
    }

    @Test
    fun stopServiceByIntentReturnsAndRecordsTheContextResult() {
        val fixture = ServiceNotificationFixture()
        try {
            val target = ServiceNotificationTargetService::class.java
            val intent = Intent(fixture.app, target).setAction("com.example.duskmvx.catalog.STOP_FIXED")

            val stopped = ServiceUtils.stopService(intent)

            assertTrue(stopped)
            assertEquals(1, fixture.app.serviceStops.size)
            assertEquals(ComponentName(fixture.app, target), fixture.app.serviceStops.single().component)
            assertEquals("com.example.duskmvx.catalog.STOP_FIXED", fixture.app.serviceStops.single().action)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun stopServiceByIntentPreservesTheContextFalseResult() {
        val fixture = ServiceNotificationFixture()
        try {
            fixture.app.stopServiceResult = false
            val target = ServiceNotificationTargetService::class.java
            val intent = Intent(fixture.app, target).setAction("com.example.duskmvx.catalog.STOP_MISSING")

            val stopped = ServiceUtils.stopService(intent)

            assertFalse(stopped)
            assertEquals(1, fixture.app.serviceStops.size)
            assertEquals(ComponentName(fixture.app, target), fixture.app.serviceStops.single().component)
            assertEquals("com.example.duskmvx.catalog.STOP_MISSING", fixture.app.serviceStops.single().action)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun stopServiceByClassReturnsAndRecordsTheTarget() {
        val fixture = ServiceNotificationFixture()
        try {
            val target = ServiceNotificationTargetService::class.java

            val stopped = ServiceUtils.stopService(target)

            assertTrue(stopped)
            assertEquals(1, fixture.app.serviceStops.size)
            assertEquals(ComponentName(fixture.app, target), fixture.app.serviceStops.single().component)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun stopServiceByClassNameReturnsAndRecordsTheTarget() {
        val fixture = ServiceNotificationFixture()
        try {
            val target = ServiceNotificationTargetService::class.java

            val stopped = ServiceUtils.stopService(target.name)

            assertTrue(stopped)
            assertEquals(1, fixture.app.serviceStops.size)
            assertEquals(ComponentName(fixture.app, target), fixture.app.serviceStops.single().component)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun stopServiceByMissingClassNameReturnsFalseWithoutRecordingStop() {
        val fixture = ServiceNotificationFixture()
        try {
            val stopped = ServiceUtils.stopService(
                "com.example.duskmvx.catalog.servicenotification.MissingService"
            )

            assertFalse(stopped)
            assertTrue(fixture.app.serviceStops.isEmpty())
        } finally {
            fixture.close()
        }
    }

    @Test
    fun isServiceRunningByClassNameReadsControlledRunningListAndMissingFallback() {
        val fixture = ServiceNotificationFixture()
        try {
            val target = ServiceNotificationTargetService::class.java
            val running = ActivityManager.RunningServiceInfo().apply {
                service = ComponentName(fixture.app, target)
            }
            Shadows.shadowOf(fixture.activityManager).setServices(listOf(running))

            assertTrue(ServiceUtils.isServiceRunning(target.name))
            assertFalse(ServiceUtils.isServiceRunning("com.example.duskmvx.catalog.MissingService"))
            Shadows.shadowOf(fixture.activityManager).setServices(emptyList())
            assertFalse(ServiceUtils.isServiceRunning(target.name))
        } finally {
            fixture.close()
        }
    }

    @Test
    fun isServiceRunningByClassReadsControlledRunningListAndEmptyFallback() {
        val fixture = ServiceNotificationFixture()
        try {
            val target = ServiceNotificationTargetService::class.java
            val running = ActivityManager.RunningServiceInfo().apply {
                service = ComponentName(fixture.app, target)
            }
            Shadows.shadowOf(fixture.activityManager).setServices(listOf(running))

            assertTrue(ServiceUtils.isServiceRunning(target))
            Shadows.shadowOf(fixture.activityManager).setServices(emptyList())
            assertFalse(ServiceUtils.isServiceRunning(target))
        } finally {
            fixture.close()
        }
    }

    private fun recordingConnection(): ServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) = Unit
        override fun onServiceDisconnected(name: ComponentName?) = Unit
    }
}
