package com.example.duskmvx.catalog.architecture

import android.app.Application
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.lzq.dawn.base.app.BaseApplicationLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.ServiceLoader

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T11:28:03+08:00
 * @version 0.0.32
 * @description 用公开服务契约为既有宿主分发生命周期，不依赖私有代理创建路径。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class ModuleLifecycleTest {
    @Test
    fun descriptorLoadsModuleAndHostDispatchesEverySupportedCallback() = runBlocking<Unit> {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val module = ServiceLoader.load(BaseApplicationLifecycle::class.java, CatalogModuleLifecycle::class.java.classLoader)
            .filterIsInstance<CatalogModuleLifecycle>().single()

        module.attachBaseContext(application)
        module.onCreate(application)
        module.onCreate(application)
        val foreground = module.initForeground().map { it() }
        withContext(Dispatchers.Default) { module.initBackground() }
        module.onLowMemory(application)
        module.onConfigurationChanged(Configuration().apply { fontScale = 1.2f })
        module.onTerminate(application)

        assertEquals(listOf("缓存就绪"), foreground)
        assertEquals(listOf("附加:${application.packageName}", "创建:${application.packageName}",
            "前台", "后台", "内存不足", "配置:1.2", "终止"), module.events.toList())
        assertThrows(IllegalStateException::class.java) { module.initBackground() }
    }

    @Test
    fun moduleRejectsMissingContextAndSupportsFreshLifecycleAfterTermination() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val module = CatalogModuleLifecycle()

        assertThrows(IllegalArgumentException::class.java) { module.attachBaseContext(null) }
        module.attachBaseContext(application)
        module.onCreate(application)
        module.onTerminate(application)
        module.onCreate(application)
        assertEquals(2, module.events.count { it.startsWith("创建:") })
        module.onTerminate(application)
    }
}
