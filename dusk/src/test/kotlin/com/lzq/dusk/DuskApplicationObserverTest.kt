/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 01:45
 * @version 2.0.0
 * @description: 应用托管观察者测试
 *
 * 验证无法更换基类的宿主挂载观察者后同样完成初始化，并可安全卸载。
 */
package com.lzq.dusk

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskApplicationObserverTest {
    private lateinit var application: Application
    private var previousHandler: Thread.UncaughtExceptionHandler? = null

    @Before
    fun setUp() {
        DuskContainer.reset()
        previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        DuskApplicationObserver.detach(application)
        DuskContainer.reset()
        Thread.setDefaultUncaughtExceptionHandler(previousHandler)
    }

    @Test
    fun observerAttachProvidesEquivalentHosting() {
        val snapshot = DuskApplicationObserver.attach(application)

        assertTrue(snapshot.isInitialized)
        assertTrue(DuskMVX.snapshot().isInitialized)
    }
}
