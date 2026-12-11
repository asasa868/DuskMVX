/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 18:35
 * @version 2.1.0
 * @description: 系统 Toast 与提示条兜底测试
 *
 * 覆盖主线程与后台线程展示、长时长、toastEnabled 关闭、未装配时静默跳过，
 * 以及提示条无订阅者时降级为 Toast、有订阅者时保持事件投递。
 */
package com.lzq.dusk.core.ui

import android.app.Application
import android.os.Looper
import android.widget.Toast
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.Dusk
import com.lzq.dusk.core.di.DuskContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DuskToastTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskContainer.reset()
        application = ApplicationProvider.getApplicationContext()
        DuskContainer.current().application = application
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
        ShadowToast.reset()
    }

    @Test
    fun toastShowsOnMainThreadWithShortDuration() {
        Dusk.toast("主线程提示")

        assertEquals("应显示系统 Toast", "主线程提示", ShadowToast.getTextOfLatestToast())
        assertEquals("默认应使用短时长", Toast.LENGTH_SHORT, ShadowToast.getLatestToast().duration)
    }

    @Test
    fun toastSupportsLongDuration() {
        Dusk.toast("长提示", long = true)

        assertEquals("应显示长提示", "长提示", ShadowToast.getTextOfLatestToast())
        assertEquals("应使用长时长", Toast.LENGTH_LONG, ShadowToast.getLatestToast().duration)
    }

    @Test
    fun toastIsSkippedWhenDisabled() {
        DuskContainer.current().toastEnabled = false

        Dusk.toast("不应显示")

        assertEquals("关闭兜底后不应显示 Toast", 0, ShadowToast.shownToastCount())
    }

    @Test
    fun toastIsSkippedBeforeApplicationIsAttached() {
        DuskContainer.current().application = null

        Dusk.toast("未装配")

        assertEquals("未装配时不应显示 Toast", 0, ShadowToast.shownToastCount())
    }

    @Test
    fun toastFromBackgroundThreadIsForwardedToMainLooper() {
        val worker = Thread { Dusk.toast("后台提示") }
        worker.start()
        worker.join()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("后台线程调用应转发到主线程", "后台提示", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun snackbarFallsBackToToastWithoutSubscribers() {
        Dusk.snackbar("兜底提示", duration = DuskSnackbarDuration.LONG)

        assertEquals("无订阅者时应显示 Toast", "兜底提示", ShadowToast.getTextOfLatestToast())
        assertEquals("长提示条应映射为长 Toast", Toast.LENGTH_LONG, ShadowToast.getLatestToast().duration)
        assertEquals(
            "此时不应有提示条订阅者",
            0,
            DuskContainer.current().overlayController.snackbarSubscriberCount.value,
        )
    }

    @Test
    fun snackbarDoesNotFallBackWhenSubscriberExists() {
        val controller = DuskContainer.current().overlayController
        val received = mutableListOf<DuskSnackbarRequest>()
        val job = CoroutineScope(Dispatchers.Unconfined).launch(start = CoroutineStart.UNDISPATCHED) {
            controller.snackbarEvents.collect { received += it }
        }
        try {
            assertEquals("订阅后计数应为 1", 1, controller.snackbarSubscriberCount.value)

            Dusk.snackbar("事件提示")

            assertEquals("有订阅者时不应兜底 Toast", 0, ShadowToast.shownToastCount())
            assertEquals("事件应投递给订阅者", listOf("事件提示"), received.map { it.message })
        } finally {
            job.cancel()
        }
    }

    @Test
    fun snackbarDoesNotShowToastWhenDisabledAndWithoutSubscribers() {
        DuskContainer.current().toastEnabled = false

        Dusk.snackbar("关闭兜底")

        assertEquals("关闭兜底且无订阅者时不应显示 Toast", 0, ShadowToast.shownToastCount())
    }
}
