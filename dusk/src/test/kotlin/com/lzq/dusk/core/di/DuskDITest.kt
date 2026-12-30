/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 23:40
 * @version 2.0.0
 * @description: 依赖容器与运行时容器测试
 *
 * 覆盖立即实例、懒单例并发、工厂绑定、宿主覆盖优先、作用域回收与容器重置隔离。
 */
package com.lzq.dusk.core.di

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.di.DuskDI
import com.lzq.dusk.core.di.find
import com.lzq.dusk.core.di.findOrNull
import com.lzq.dusk.core.di.lazyPut
import com.lzq.dusk.core.di.put
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
class DuskDITest {
    private lateinit var di: DuskDI
    private lateinit var application: Application

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        DuskContainer.reset()
        DuskContainer.current().application = application
        di = DuskDI()
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
    }

    @Test
    fun putRegistersInstanceAndHostOverridesIt() {
        val first = Sample("默认实现")
        val second = Sample("宿主实现")

        di.put(Sample::class, first)
        assertSame(first, di.find(Sample::class))

        di.put(Sample::class, second)
        assertSame(second, di.find<Sample>())
        assertTrue(di.contains(Sample::class))
    }

    @Test
    fun boxedValueCanBeResolvedUsingKotlinPrimitiveType() {
        di.put(Int::class, 42)
        di.lazyPut(Boolean::class) { true }
        di.factory(Long::class) { 8L }

        assertEquals(42, di.find(Int::class))
        assertTrue(di.find(Boolean::class))
        assertEquals(8L, di.find(Long::class))
    }

    @Test
    fun tagSeparatesBindingsOfSameType() {
        val left = Sample("左")
        val right = Sample("右")

        di.put(Sample::class, left, tag = "left")
        di.put(Sample::class, right, tag = "right")

        assertSame(left, di.find(Sample::class, "left"))
        assertSame(right, di.find(Sample::class, "right"))
        assertNull(di.findOrNull(Sample::class))
    }

    @Test
    fun lazyPutCreatesInstanceOnlyOnceAcrossThreads() {
        val created = AtomicInteger()
        di.lazyPut(Sample::class) {
            created.incrementAndGet()
            Thread.sleep(10)
            Sample("懒单例")
        }
        val executor = Executors.newFixedThreadPool(THREADS)
        val gate = CountDownLatch(1)
        try {
            val futures = (1..THREADS).map { executor.submit<Sample> { gate.await(); di.find(Sample::class) } }
            gate.countDown()
            val results = futures.map { it.get(30, TimeUnit.SECONDS) }
            assertEquals(1, created.get())
            assertTrue(results.all { it === results.first() })
        } finally {
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS))
        }
    }

    @Test
    fun factoryCreatesNewInstanceEveryTime() {
        val created = AtomicInteger()
        di.factory(Sample::class) { Sample("工厂${created.incrementAndGet()}") }

        val first = di.find<Sample>()
        val second = di.find<Sample>()

        assertEquals(2, created.get())
        assertNotSame(first, second)
    }

    @Test
    fun missingBindingThrowsClearMessage() {
        val error = assertThrows(IllegalStateException::class.java) { di.find(Sample::class) }

        assertTrue(error.message!!.contains("Sample"))
        assertEquals(
            DuskErrorText.resolve(
                application,
                DuskErrorKey("dusk_error_di_dependency_binding_not_found_type_tag_register"),
                Sample::class.qualifiedName,
                null,
            ),
            error.message,
        )
    }

    @Test
    fun removeAndClearAllReleaseBindings() {
        di.put(Sample::class, Sample("一"))
        assertTrue(di.remove(Sample::class))
        assertFalse(di.remove(Sample::class))
        assertFalse(di.contains(Sample::class))

        di.put(Sample::class, Sample("二"))
        di.put(Other::class, Other())
        di.clearAll()
        assertEquals(0, di.size())
    }

    @Test
    fun scopedBindingsAreReleasedWhenOwnerDestroyed() {
        val owner = TestLifecycleOwner()
        owner.registry.currentState = Lifecycle.State.CREATED
        val sample = Sample("页面作用域")

        di.putScoped(owner, Sample::class, sample)
        assertSame(sample, di.find(Sample::class))

        owner.registry.currentState = Lifecycle.State.DESTROYED
        assertFalse(di.contains(Sample::class))
    }

    @Test
    fun newerOwnerReplacesSameTaggedBindingAndKeepsItAfterOlderOwnerDies() {
        val older = TestLifecycleOwner().apply { registry.currentState = Lifecycle.State.CREATED }
        val newer = TestLifecycleOwner().apply { registry.currentState = Lifecycle.State.CREATED }
        val closed = AtomicInteger()
        val first = AutoCloseable { closed.incrementAndGet() }
        val second = AutoCloseable { closed.incrementAndGet() }
        di.putScoped(older, AutoCloseable::class, first, "shared")
        di.putScoped(older, AutoCloseable::class, first, "old")
        di.lazyPutScoped(newer, AutoCloseable::class, "shared") { second }
        assertSame(second, di.find(AutoCloseable::class, "shared"))

        older.registry.currentState = Lifecycle.State.DESTROYED
        di.putScoped(older, AutoCloseable::class, first, "shared")
        assertNull(di.findOrNull(AutoCloseable::class, "old"))
        assertSame(second, di.find(AutoCloseable::class, "shared"))

        newer.registry.currentState = Lifecycle.State.DESTROYED
        assertNull(di.findOrNull(AutoCloseable::class, "shared"))
        assertEquals("清理绑定不代替宿主关闭资源", 0, closed.get())
    }

    @Test
    fun destroyingOverridingOwnerDoesNotRestorePreviousBinding() {
        val older = TestLifecycleOwner().apply { registry.currentState = Lifecycle.State.CREATED }
        val newer = TestLifecycleOwner().apply { registry.currentState = Lifecycle.State.CREATED }
        di.putScoped(older, Sample::class, Sample("旧"), "shared")
        di.factoryScoped(newer, Sample::class, "shared") { Sample("新") }
        assertEquals("新", di.find(Sample::class, "shared").name)

        newer.registry.currentState = Lifecycle.State.DESTROYED
        assertNull(di.findOrNull(Sample::class, "shared"))
        older.registry.currentState = Lifecycle.State.DESTROYED
    }

    @Test
    fun clearScopeOnlyRemovesThatScope() {
        val owner = TestLifecycleOwner()
        owner.registry.currentState = Lifecycle.State.CREATED
        di.putScoped(owner, Sample::class, Sample("作用域"))
        di.put(Other::class, Other())

        di.clearScope(DuskDI.scopeKeyOf(owner))

        assertFalse(di.contains(Sample::class))
        assertTrue(di.contains(Other::class))
    }

    @Test
    fun containerResetIsolatesEveryRuntimeState() {
        val container = DuskContainer()
        DuskContainer.replaceForTesting(container)
        container.di.put(Sample::class, Sample("旧容器"))
        container.overlayController.showLoading("加载中")
        container.appearanceController.setThemeMode(com.lzq.dusk.core.ui.DuskThemeMode.DARK)

        DuskContainer.reset()

        val current = DuskContainer.current()
        assertNotSame(container, current)
        assertFalse(current.di.contains(Sample::class))
        assertFalse(current.overlayController.loadingState.value.isLoading)
        assertEquals(com.lzq.dusk.core.ui.DuskThemeMode.SYSTEM, current.appearanceController.themeMode.value)
        assertFalse(current.isDebug)
        assertTrue(current.toastEnabled)
    }

    /** 测试用业务类型。 */
    private class Sample(val name: String)

    /** 测试用另一业务类型。 */
    private class Other

    /** 可手动推进生命周期的测试宿主。 */
    private class TestLifecycleOwner : LifecycleOwner {
        val registry = LifecycleRegistry(this)

        override val lifecycle: Lifecycle get() = registry
    }

    private companion object {
        /** 并发懒加载测试的线程数。 */
        const val THREADS = 8
    }
}
