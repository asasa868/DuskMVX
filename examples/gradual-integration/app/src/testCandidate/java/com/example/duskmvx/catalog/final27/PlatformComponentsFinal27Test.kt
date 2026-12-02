package com.example.duskmvx.catalog.final27

import android.app.Activity
import android.app.Application
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Looper
import android.view.View
import com.example.duskmvx.catalog.androidplatform.CatalogMetadataActivity
import com.example.duskmvx.catalog.androidplatform.CatalogMetadataReceiver
import com.example.duskmvx.catalog.androidplatform.CatalogMetadataService
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.clipboard.ClipboardUtils
import com.lzq.dawn.util.metaData.MetaDataUtils
import com.lzq.dawn.util.size.SizeUtils
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/** 记录剪贴板变化次数的监听器，供注册/移除示例观察回调。 */
class CountingClipListener : ClipboardManager.OnPrimaryClipChangedListener {
    var changes = 0

    override fun onPrimaryClipChanged() {
        changes++
    }
}

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T16:46:20+08:00
 * @version 1.0.0
 * @description 剪贴板监听与清空、组件 meta-data 读取（Activity/Service/Receiver 实例重载）、视图尺寸回调接口的外部消费者示例。
 *
 * 前置条件：Robolectric API 28 + 普通 Application，用例前 DawnBridge.init 记录宿主；
 * meta-data 来自本消费者清单中三个 Catalog 组件声明的 catalog_android_platform_scope；
 * 剪贴板只在隔离模拟宿主中变化，主线程回调在 PAUSED 主循环 idle 后才执行。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class PlatformComponentsFinal27Test {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val manager: ClipboardManager get() = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    @Before fun initializeBridge() = DawnBridge.init(app)

    /** 注册后的监听器在剪贴内容变化时收到一次回调。 */
    @Test fun addChangedListenerReceivesClipChange() {
        val listener = CountingClipListener()
        ClipboardUtils.addChangedListener(listener)
        manager.setPrimaryClip(ClipData.newPlainText("final27", "first"))
        assertEquals(1, listener.changes)
        ClipboardUtils.removeChangedListener(listener)
    }

    /** 移除后的监听器不再收到后续变化。 */
    @Test fun removeChangedListenerStopsCallbacks() {
        val listener = CountingClipListener()
        ClipboardUtils.addChangedListener(listener)
        manager.setPrimaryClip(ClipData.newPlainText("final27", "first"))
        ClipboardUtils.removeChangedListener(listener)
        manager.setPrimaryClip(ClipData.newPlainText("final27", "second"))
        assertEquals(1, listener.changes)
    }

    /** 清空后主剪贴项为空文本，平台与工具读取一致。 */
    @Test fun clearReplacesClipWithEmptyText() {
        val clipboard = ClipboardUtils
        clipboard.copyText("final27", "text")
        clipboard.clear()
        assertEquals("", manager.primaryClip!!.getItemAt(0).text.toString())
        assertEquals("", clipboard.text.toString())
    }

    /** Activity 实例重载读取该组件声明的 meta-data。 */
    @Test fun metaDataFromActivityInstance() {
        val activity: Activity = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        val actual = MetaDataUtils.getMetaDataInActivity(activity, "catalog_android_platform_scope")
        assertEquals("activity", actual)
    }

    /** Service 实例重载读取该组件声明的 meta-data。 */
    @Test fun metaDataFromServiceInstance() {
        val service: Service = Robolectric.buildService(CatalogMetadataService::class.java).create().get()
        val actual = MetaDataUtils.getMetaDataInService(service, "catalog_android_platform_scope")
        assertEquals("service", actual)
    }

    /** BroadcastReceiver 实例重载读取该组件声明的 meta-data。 */
    @Test fun metaDataFromReceiverInstance() {
        val receiver: BroadcastReceiver = CatalogMetadataReceiver()
        val actual = MetaDataUtils.getMetaDataInReceiver(receiver, "catalog_android_platform_scope")
        assertEquals("receiver", actual)
    }

    /** 尺寸回调接口：forceGetViewSize 在主循环执行后回调同一视图。 */
    @Test fun sizeListenerReceivesMeasuredView() {
        val host = Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()
        val view = View(host)
        val listener = object : SizeUtils.OnGetSizeListener {
            val observed = mutableListOf<View?>()

            override fun onGetSize(view: View?) {
                observed.add(view)
            }
        }
        host.setContentView(view)
        SizeUtils.forceGetViewSize(view, listener)
        shadowOf(Looper.getMainLooper()).idle()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf(view), listener.observed)
    }
}
