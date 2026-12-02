package com.lzq.dawn.util.toast

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowToast

/** 验证内置 Toast 门面确实交给系统 Toast，而不是依赖第三方实现。 */
@RunWith(RobolectricTestRunner::class)
class ToastUtilsTest {
    private val application: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun showDisplaysLatestText() {
        ToastUtils.init(application)

        ToastUtils.show("local-toast")

        assertEquals("local-toast", ShadowToast.getTextOfLatestToast())
    }
}
