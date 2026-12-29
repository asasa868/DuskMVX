/**
 * @projectName com.lzq.dusk.debug.observe
 * @author Lzq
 * @date Created by Lzq on 2026/12/29 18:30
 * @version 2.12.0
 * @description 运行快照缓存分类的中英文回归
 */
package com.lzq.dusk.debug.observe

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.debug.plugin.DebugConfig
import com.lzq.dusk.debug.plugin.DebugRuntime
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN")
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class RuntimeSnapshotLocalizationTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()

    @Before
    fun enable() {
        DebugRuntime.install(DuskContainer.current().apply { isDebug = true }, DebugConfig())
    }

    @After
    fun reset() {
        DebugRuntime.reset()
        DuskContainer.reset()
    }

    @Test
    fun cacheCategoriesUseChineseResources() = runTest {
        val loader = RuntimeSnapshotLoader(app)

        assertTrue(loader.refresh(RuntimeSection.CACHE))

        val categories = loader.state.value.cache.data.orEmpty().map { it.category }
        assertTrue(categories.contains("网络磁盘缓存"))
        assertTrue(categories.contains("图片缓存（宿主未提供统计）"))
    }

    @Test
    @Config(qualifiers = "en-rUS")
    fun cacheCategoriesUseEnglishResources() = runTest {
        val loader = RuntimeSnapshotLoader(app)

        assertTrue(loader.refresh(RuntimeSection.CACHE))

        val categories = loader.state.value.cache.data.orEmpty().map { it.category }
        assertTrue(categories.contains("Network disk cache"))
        assertTrue(categories.contains("Image cache (host statistics unavailable)"))
    }
}
