package com.example.duskmvx.catalog.io

import android.app.Application
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.file.SDCardUtils
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * @projectName DuskMVX
 * @version 公开依赖零点零三十二
 * @description 读取设备卷快照；要求已挂载存储，不修改卷状态或用户数据。
 */
@RunWith(AndroidJUnit4::class)
class StorageDeviceCatalogTest {
    /** 绑定目标消费者的应用上下文。 */
    @Before
    fun initializeConsumer() {
        DawnBridge.init(ApplicationProvider.getApplicationContext<Application>())
    }

    /** 已挂载设备必须返回可识别的路径和状态，空结果保留失败证据。 */
    @Test
    fun mountedVolumesExposePathStateAndDescription() {
        assertEquals(Environment.MEDIA_MOUNTED, Environment.getExternalStorageState())
        val volumes = SDCardUtils.sDCardInfo

        assertTrue("设备前置条件为至少一个已挂载存储卷", volumes.isNotEmpty())
        for (volume in volumes) {
            assertTrue(File(volume.path).isAbsolute)
            assertTrue(volume.state.isNotBlank())
            assertTrue(volume.toString().contains("path = " + volume.path))
            assertTrue(volume.toString().contains("state = " + volume.state))
            val originalPath = volume.path
            val originalState = volume.state
            try {
                volume.path = "/catalog-owned-record"
                volume.state = "catalog-record-state"
                assertEquals("/catalog-owned-record", volume.path)
                assertEquals("catalog-record-state", volume.state)
            } finally {
                volume.path = originalPath
                volume.state = originalState
            }
        }
        assertTrue(SDCardUtils.mountedSDCardPath.isNotEmpty())
        assertTrue(SDCardUtils.mountedSDCardPath.all { File(it).isAbsolute })
    }
}
