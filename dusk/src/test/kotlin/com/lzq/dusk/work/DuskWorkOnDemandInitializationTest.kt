/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 20:38
 * @version 2.1.0
 * @description: 按需初始化验证
 *
 * 本测试刻意不安装测试初始化器，用于证明移除清单里的 `WorkManagerInitializer` 之后，
 * 框架仍能在首次使用时自行创建可用实例，且只创建一次。
 */
package com.lzq.dusk.work

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.work.runtime.DuskWorkRuntime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskWorkOnDemandInitializationTest {

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskWorkRuntime.reset()
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
        DuskWorkRuntime.reset()
    }

    @Test
    fun firstUseCreatesUsableWorkManagerWithoutStartupInitializer() {
        val application: Application = ApplicationProvider.getApplicationContext()
        DuskMVX.initialize(application)
        assertEquals("安装阶段不得创建 WorkManager", 0, DuskWorkRuntime.workManagerCreations)

        val manager = DuskWorkRuntime.workManager()

        assertNotNull("移除自动初始化后必须仍能按需创建 WorkManager", manager)
        assertEquals(1, DuskWorkRuntime.workManagerCreations)
        assertSame("重复调用必须复用同一个实例", manager, DuskWorkRuntime.workManager())
        assertEquals(1, DuskWorkRuntime.workManagerCreations)
    }
}
