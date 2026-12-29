/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 18:55
 * @version 2.11.5
 * @description: 界面库错误与文本解析入口并发只读调用测试
 */
package com.lzq.dusk.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorKey
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "zh-rCN")
class DuskUiErrorTextConcurrencyTest {
    private val application: Application = ApplicationProvider.getApplicationContext()

    private val cases: List<Pair<DuskErrorKey, Array<Any?>>> = listOf(
        DuskErrorKey("dusk_ui_error_form_field_not_registered") to arrayOf<Any?>("email"),
        DuskErrorKey("dusk_ui_error_gallery_provide_image_description") to emptyArray<Any?>(),
        DuskErrorKey("dusk_ui_text_preview_gallery_error") to emptyArray<Any?>(),
    )

    @Before
    fun setUp() {
        DuskContainer.reset()
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
    }

    @Test
    fun concurrentResolveReturnsStableChineseAndEnglishTranslations() {
        val expectedZh = cases.map { (key, args) -> DuskUiErrorText.resolve(application, key, *args) }
        cases.forEachIndexed { index, (key, _) ->
            assertNotEquals("资源 ${key.value} 不应回退为键名", key.value, expectedZh[index])
            assertTrue(expectedZh[index].isNotBlank())
        }

        assertConcurrentResolveMatches(expectedZh)

        DuskContainer.current().appearanceController.setAppLocales(listOf("en"))
        val expectedEn = cases.map { (key, args) -> DuskUiErrorText.resolve(application, key, *args) }
        assertTrue("英文资源应与中文资源存在差异", expectedEn.zip(expectedZh).any { (en, zh) -> en != zh })
        assertConcurrentResolveMatches(expectedEn)

        DuskContainer.current().appearanceController.setAppLocales(listOf("zh-CN"))
        cases.forEachIndexed { index, (key, args) ->
            assertEquals(expectedZh[index], DuskUiErrorText.resolve(application, key, *args))
        }
    }

    @Test
    fun concurrentResolveUnknownAndCrossModuleKeysFallsBackWithoutThrowing() {
        val unknown = DuskErrorKey("dusk_ui_not_existing_concurrency_key")
        val crossModule = DuskErrorKey("dusk_error_camera_missing_permission")

        runConcurrently(8, timeoutSeconds = 15) { thread ->
            repeat(100) { index ->
                val key = if ((thread + index) % 2 == 0) unknown else crossModule
                assertEquals(key.value, DuskUiErrorText.resolve(application, key))
            }
        }
    }

    private fun assertConcurrentResolveMatches(expected: List<String>) {
        runConcurrently(8, timeoutSeconds = 15) { thread ->
            repeat(100) { index ->
                val caseIndex = (thread + index) % cases.size
                val (key, args) = cases[caseIndex]
                assertEquals(expected[caseIndex], DuskUiErrorText.resolve(application, key, *args))
            }
        }
    }

    private fun <T> runConcurrently(
        threadCount: Int,
        timeoutSeconds: Long = 10L,
        task: (threadIndex: Int) -> T,
    ): List<T> {
        val sequence = AtomicInteger()
        val executor = Executors.newFixedThreadPool(threadCount) { runnable ->
            Thread(runnable, "dusk-ui-concurrency-test-${sequence.incrementAndGet()}").apply { isDaemon = true }
        }
        val barrier = CyclicBarrier(threadCount)
        try {
            val futures = (0 until threadCount).map { index ->
                executor.submit(Callable<T> {
                    barrier.await(timeoutSeconds, TimeUnit.SECONDS)
                    task(index)
                })
            }
            return futures.map { it.get(timeoutSeconds, TimeUnit.SECONDS) }
        } finally {
            executor.shutdownNow()
            executor.awaitTermination(timeoutSeconds, TimeUnit.SECONDS)
        }
    }
}
