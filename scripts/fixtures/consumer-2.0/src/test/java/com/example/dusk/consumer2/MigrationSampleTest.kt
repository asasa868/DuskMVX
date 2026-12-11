/**
 * @projectName com.example.dusk.consumer2
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 10:25
 * @version 2.0.0
 * @description: 外部消费夹具单元测试
 *
 * 验证单坐标解析到的版本与公开常量一致，并用 `DuskTestHarness` 隔离全局门面。
 */
package com.example.dusk.consumer2

import com.lzq.dusk.Dusk
import com.lzq.dusk.core.util.DuskVersion
import com.lzq.dusk.find
import com.lzq.dusk.findOrNull
import com.lzq.dusk.put
import com.lzq.dusk.testing.harness.DuskTestHarness
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 单坐标消费与测试基座用例。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class MigrationSampleTest {
    private val harness = DuskTestHarness()

    @After
    fun tearDown() {
        harness.close()
    }

    @Test
    fun singleCoordinateResolvesPublishedVersion() {
        // 坐标的组名与制品名由测试独立写死，改错坐标会直接失败，不能再用同一属性自比较。
        val coordinate = requireNotNull(System.getProperty("duskCoordinate"))
        assertEquals("com.github.asasa868", coordinate.substringBefore(':'))
        assertEquals("DuskMVX", coordinate.split(':')[1])
        assertFalse(coordinate.endsWith(":ksp"))
        assertEquals(System.getProperty("duskVersion"), DuskVersion.CURRENT)
        assertTrue(Dusk::class.java.name.startsWith("com.lzq.dusk"))
    }

    // region snippet:migration.test-harness
    /** 每条用例前后隔离全局容器、依赖、网络、存储与浮层事件源。 */
    @Test
    fun testHarnessIsolatesGlobalFacade() {
        Dusk.put("value")
        assertEquals("value", Dusk.find<String>())

        harness.reset()
        assertNull(Dusk.findOrNull<String>())

        Dusk.snackbar("迁移样例")
        assertEquals("迁移样例", harness.snackbars.snapshot().single().message)
    }
    // endregion
}
