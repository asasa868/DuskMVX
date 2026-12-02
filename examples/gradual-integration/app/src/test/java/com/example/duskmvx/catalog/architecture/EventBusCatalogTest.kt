package com.example.duskmvx.catalog.architecture

import com.lzq.dawn.tools.EventBusUtils
import org.greenrobot.eventbus.EventBusException
import org.greenrobot.eventbus.Subscribe
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.example.duskmvx.gradual.ExistingApplication

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T12:20:00+08:00
 * @version 0.0.32
 * @description 使用自有事件类型验证发送、重复注册拒绝、解除和粘性事件清理。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = ExistingApplication::class)
class EventBusCatalogTest {
    @Test
    fun normalEventIsDeliveredOnceAndUnregisteredSubscriberReceivesNothing() {
        val receiver = CatalogBusReceiver()
        try {
            EventBusUtils.register(receiver)
            assertTrue(EventBusUtils.isRegistered(receiver))
            assertThrows(EventBusException::class.java) { EventBusUtils.register(receiver) }
            EventBusUtils.postEvent(CatalogBusEvent(7))
            assertEquals(listOf(7), receiver.received)
            EventBusUtils.unRegister(receiver)
            assertFalse(EventBusUtils.isRegistered(receiver))
            EventBusUtils.postEvent(CatalogBusEvent(8))
            assertEquals(listOf(7), receiver.received)
        } finally { if (EventBusUtils.isRegistered(receiver)) EventBusUtils.unRegister(receiver) }
    }

    @Test
    fun stickyEventReachesLateSubscriberAndIsRemovedByItsOwnType() {
        val event = CatalogBusEvent(42)
        val receiver = CatalogBusReceiver()
        try {
            EventBusUtils.postStickyEvent(event)
            assertSame(event, EventBusUtils.getStickyEvent(CatalogBusEvent::class.java))
            EventBusUtils.register(receiver)
            assertEquals(listOf(42), receiver.received)
            assertSame(event, EventBusUtils.removeStickyEvent(CatalogBusEvent::class.java))
            EventBusUtils.unRegister(receiver)
            val later = CatalogBusReceiver()
            try {
                EventBusUtils.register(later)
                assertEquals(emptyList<Int>(), later.received)
            } finally { EventBusUtils.unRegister(later) }
        } finally {
            if (EventBusUtils.isRegistered(receiver)) EventBusUtils.unRegister(receiver)
            org.greenrobot.eventbus.EventBus.getDefault().removeStickyEvent(CatalogBusEvent::class.java)
        }
    }
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T12:20:00+08:00
 * @version 0.0.32
 * @description 隔离示例的总线事件，避免移除宿主其他类型的粘性数据。
 */
data class CatalogBusEvent(val value: Int)

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T12:20:00+08:00
 * @version 0.0.32
 * @description 使用同步投递记录真实值，不依赖设备或安卓主线程。
 */
class CatalogBusReceiver {
    val received = mutableListOf<Int>()
    /** 同步保存事件值供固定结果断言使用。 */
    @Subscribe(sticky = true)
    fun receive(event: CatalogBusEvent) { received += event.value }
}
