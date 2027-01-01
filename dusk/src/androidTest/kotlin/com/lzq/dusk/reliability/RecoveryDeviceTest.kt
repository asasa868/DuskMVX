/**
 * @projectName com.lzq.dusk.reliability
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:42
 * @version 2.6.0
 * @description: 真实崩溃重启用例
 *
 * 校验进程更换、恢复页、诊断次数和返回业务页。
 */
package com.lzq.dusk.reliability

import android.content.Intent
import android.content.res.Configuration
import android.os.Process
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.lzq.dusk.R
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecoveryDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val context = instrumentation.targetContext

    private fun launch() {
        context.startActivity(Intent(context, RecoveryActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun node(label: String) = requireNotNull(device.wait(Until.findObject(By.text(label)), 12_000)) {
        "未找到 " + label + device.findObjects(By.textContains("/")).map { it.text }
    }

    private fun finish() {
        node("结束测试").click()
        assertTrue(device.wait(Until.gone(By.textStartsWith("pid=")), 5000))
    }

    private fun pid() = requireNotNull(device.wait(Until.findObject(By.textStartsWith("pid=")), 12_000))
        .text.substringAfter('=').toInt().also { assertNotEquals(Process.myPid(), it) }

    private fun awaitDeath(old: Int) {
        val end = SystemClock.elapsedRealtime() + 12_000
        while (SystemClock.elapsedRealtime() < end) {
            val close = device.findObject(By.res("android", "aerr_close"))
            if (close != null) close.click()
            else if (device.currentPackageName == "android") device.pressBack()
            if (device.executeShellCommand("pidof " + context.packageName + ":recovery").trim() != old.toString()) return
            SystemClock.sleep(150)
        }
        error("旧进程仍在运行 " + old)
    }

    @Test
    fun mainThreadBlockTriggersHeartbeatAndSlowFrame() {
        launch()
        node("阻塞一帧").click()
        node("收到两类告警")
        finish()
    }

    @Test
    fun processDeathRestoresFilterCursorAndScroll() {
        launch()
        val old = pid()
        node("全部/1/0/0")
        node("筛选并翻页").click()
        node("收藏/2/25/7")
        node("收藏25")
        device.pressHome()
        assertTrue(device.wait(Until.gone(By.text("收藏25")), 5000))
        device.waitForIdle()
        device.executeShellCommand("am kill --user current " + context.packageName)
        awaitDeath(old)
        launch()
        assertNotEquals(old, pid())
        node("收藏/2/25/7")
        node("收藏25")
        finish()
    }

    @Test
    fun crashRestartReportsOnceAndContinues() {
        // 恢复页使用框架资源，先核对两种译文，再用设备实际语言定位按钮。
        fun recoveryText(id: Int, chinese: String, english: String): String {
            fun text(locale: Locale) = context.createConfigurationContext(
                Configuration().apply { setLocale(locale) },
            ).getString(id)
            assertEquals(chinese, text(Locale.SIMPLIFIED_CHINESE))
            assertEquals(english, text(Locale.US))
            return context.getString(id)
        }
        val report = recoveryText(R.string.dusk_recovery_report, "发送诊断并继续", "Send diagnostics and continue")
        val skip = recoveryText(R.string.dusk_recovery_skip, "直接继续", "Continue without sending")
        launch()
        val old = pid()
        node("触发崩溃").click()
        awaitDeath(old)
        launch()
        node(skip)
        node(report).click()
        assertNotEquals(old, pid())
        node("reports=1")
        assertTrue(device.wait(Until.gone(By.text(skip)), 5000))
        finish()
    }
}
