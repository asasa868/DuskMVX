package com.example.duskmvx.catalog.final27

import android.app.Application
import android.os.Environment
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.file.SDCardUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T19:40:00+08:00
 * @version 1.0.0
 * @description SDCardUtils 环境挂载状态、路径、容量与存储卷列表的外部消费者示例。
 *
 * 前置条件：Robolectric API 28 宿主，环境外部存储状态由影子环境提供。
 * 限制：外部容量在无真实 SD 卡时为 0，只用非负断言；不覆盖真实插拔。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class SDCardRemainingFinal27Test {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Before fun initializeBridge() = DawnBridge.init(app, true)

    @Test fun environmentStateMatchesPlatformState() {
        assertEquals(Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED,
            SDCardUtils.isSDCardEnableByEnvironment)
    }

    @Test fun environmentPathFollowsMountedState() {
        val expected = if (SDCardUtils.isSDCardEnableByEnvironment) {
            Environment.getExternalStorageDirectory().absolutePath
        } else {
            ""
        }
        assertEquals(expected, SDCardUtils.sDCardPathByEnvironment)
    }

    @Test fun internalSizesAreReportedAsNonNegative() {
        assertTrue(SDCardUtils.internalTotalSize >= 0)
        assertTrue(SDCardUtils.internalAvailableSize >= 0)
    }

    @Test fun externalSizesAreNeverNegative() {
        assertTrue(SDCardUtils.externalTotalSize >= 0)
        assertTrue(SDCardUtils.externalAvailableSize >= 0)
    }

    @Test fun mountedPathsAndStorageInfosAreLists() {
        assertTrue(SDCardUtils.mountedSDCardPath is List<String>)
        assertTrue(SDCardUtils.sDCardInfo is List<*>)
        assertEquals(SDCardUtils.mountedSDCardPath.size, SDCardUtils.sDCardInfo.count { it.state == Environment.MEDIA_MOUNTED })
    }
}
