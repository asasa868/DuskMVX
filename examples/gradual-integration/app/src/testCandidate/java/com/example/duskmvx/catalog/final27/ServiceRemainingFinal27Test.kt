package com.example.duskmvx.catalog.final27

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import com.example.duskmvx.catalog.androidplatform.CatalogMetadataService
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.components.service.ServiceUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T19:40:00+08:00
 * @version 1.0.0
 * @description ServiceUtils 通过 Intent、Class、类名启动服务以及绑定/解绑服务的外部消费者示例。
 *
 * 前置条件：消费者清单声明 CatalogMetadataService；Robolectric 影子应用记录启动与绑定。
 * 限制：仅验证调用转发与连接登记，不执行真实服务生命周期。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class ServiceRemainingFinal27Test {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Before fun initializeBridge() = DawnBridge.init(app, true)

    /** 记录绑定状态的连接实现。 */
    private class RecordingConnection : ServiceConnection {
        var connected = false
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            connected = true
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            connected = false
        }
    }

    @Test fun startServiceWithIntentStartsDeclaredService() {
        ServiceUtils.startService(Intent(app, CatalogMetadataService::class.java))
        assertEquals(CatalogMetadataService::class.java.name, shadowOf(app).nextStartedService.component!!.className)
    }

    @Test fun startServiceWithClassStartsDeclaredService() {
        ServiceUtils.startService(CatalogMetadataService::class.java)
        assertEquals(CatalogMetadataService::class.java.name, shadowOf(app).nextStartedService.component!!.className)
    }

    @Test fun startServiceWithClassNameStartsDeclaredService() {
        ServiceUtils.startService(CatalogMetadataService::class.java.name)
        assertEquals(CatalogMetadataService::class.java.name, shadowOf(app).nextStartedService.component!!.className)
    }

    @Test fun bindAndUnbindServiceTrackTheConnection() {
        val connection = RecordingConnection()
        ServiceUtils.bindService(Intent(app, CatalogMetadataService::class.java), connection, Context.BIND_AUTO_CREATE)
        assertTrue(shadowOf(app).boundServiceConnections.contains(connection))
        ServiceUtils.unbindService(connection)
        assertTrue(!shadowOf(app).boundServiceConnections.contains(connection))
    }

    @Test fun bindServiceByClassNameUsesTheSameComponent() {
        val connection = RecordingConnection()
        ServiceUtils.bindService(CatalogMetadataService::class.java.name, connection, Context.BIND_AUTO_CREATE)
        assertTrue(shadowOf(app).boundServiceConnections.contains(connection))
    }
}
