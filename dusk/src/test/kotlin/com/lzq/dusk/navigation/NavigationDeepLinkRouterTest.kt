/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 导航插件与 URI 路由注册表的桥接测试
 *
 * 验证安装后注册深链路由、回滚后注销，以及没有控制器时安全降级为未命中。
 */
package com.lzq.dusk.navigation

import android.app.Application
import android.os.Looper
import androidx.navigation3.runtime.NavBackStack
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.PluginSource
import com.lzq.dusk.core.system.DuskUriRouters
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.navigation.controller.DuskNavEvent
import com.lzq.dusk.navigation.deeplink.DuskDeepLink
import com.lzq.dusk.navigation.plugin.NavigationPlugin
import com.lzq.dusk.navigation.route.DuskRoute
import kotlinx.serialization.Serializable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@Serializable
data object RouterHome : DuskRoute

@Serializable
data class RouterDetail(val id: String) : DuskRoute

@RunWith(RobolectricTestRunner::class)
class NavigationDeepLinkRouterTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        DuskContainer.reset()
        DuskNavigationRuntime.reset()
        DuskUriRouters.reset()
    }

    @After
    fun tearDown() {
        DuskNavigationRuntime.reset()
        DuskUriRouters.reset()
        DuskContainer.reset()
    }

    @Test
    fun installRegistersRouterAndRollbackUnregisters() {
        var rollback: (() -> Unit)? = null
        install(captureRollback = { rollback = it })
        val controller = DuskNavigation.controller(NavBackStack<DuskRoute>(RouterHome))
        DuskNavigationRuntime.attach(controller)

        assertTrue(DuskUriRouters.route("dusk://article/42"))
        assertEquals(RouterDetail("42"), controller.stack.last())

        rollback!!.invoke()

        assertFalse("回滚后路由必须注销", DuskUriRouters.route("dusk://article/42"))
    }

    @Test
    fun routeFallsBackToFalseWithoutAttachedController() {
        val events = mutableListOf<DuskNavEvent>()
        install(onEvent = { events += it })

        assertFalse(DuskUriRouters.route("dusk://article/42"))
        assertEquals(listOf(DuskNavEvent.DeepLinkUnattached("dusk://article/42")), events)
    }

    @Test
    fun unmatchedUriReturnsFalse() {
        install()
        val controller = DuskNavigation.controller(NavBackStack<DuskRoute>(RouterHome))
        DuskNavigationRuntime.attach(controller)

        assertFalse(DuskUriRouters.route("dusk://story/42"))
        assertEquals(listOf<DuskRoute>(RouterHome), controller.stack)
    }

    @Test
    fun backgroundRouteBuildsOnceAndNavigatesOnMainThread() {
        val builds = AtomicInteger()
        install(onBuild = { builds.incrementAndGet() })
        val controller = DuskNavigation.controller(NavBackStack<DuskRoute>(RouterHome))
        DuskNavigationRuntime.attach(controller)

        assertFalse(routeInBackground("dusk://story/42"))
        assertTrue(routeInBackground("dusk://article/42"))
        assertEquals(listOf<DuskRoute>(RouterHome), controller.stack)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf(RouterHome, RouterDetail("42")), controller.stack)
        assertEquals(1, builds.get())
    }

    @Test
    fun rollbackDiscardsQueuedBackgroundNavigation() {
        var rollback: (() -> Unit)? = null
        install(captureRollback = { rollback = it })
        val controller = DuskNavigation.controller(NavBackStack<DuskRoute>(RouterHome))
        DuskNavigationRuntime.attach(controller)

        assertTrue(routeInBackground("dusk://article/42"))
        checkNotNull(rollback).invoke()
        install()
        DuskNavigationRuntime.attach(controller)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf<DuskRoute>(RouterHome), controller.stack)
    }

    private fun routeInBackground(uri: String): Boolean {
        val task = FutureTask { DuskUriRouters.route(uri) }
        Thread(task).start()
        return task.get(5, TimeUnit.SECONDS)
    }

    private fun install(
        captureRollback: ((() -> Unit) -> Unit)? = null,
        onEvent: ((DuskNavEvent) -> Unit)? = null,
        onBuild: () -> Unit = {},
    ) {
        val config = NavigationPlugin.createConfig().apply {
            this.onEvent = onEvent
            deepLinks = listOf(
                DuskDeepLink("dusk", "article", "/{id}") { params ->
                    onBuild()
                    params["id"]?.let(::RouterDetail)
                },
            )
        }
        NavigationPlugin.install(
            object : DuskPluginContext {
                override val application: Application = this@NavigationDeepLinkRouterTest.application
                override val container: DuskContainer = DuskContainer.current()
                override val source: PluginSource = PluginSource.DEFAULT
                override val isMainProcess: Boolean = true
                override fun onRollback(action: () -> Unit) {
                    captureRollback?.invoke(action)
                }
            },
            config,
        )
    }
}
