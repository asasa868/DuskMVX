package com.example.duskmvx.catalog.final27

import android.app.Application
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.components.intent.IntentUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T19:45:00+08:00
 * @version 1.0.0
 * @description IntentUtils 关机意图的外部消费者示例。
 *
 * 前置条件：Robolectric API 28 宿主。
 * 限制：关机意图只验证构造，实际关机需要系统签名权限。
 *
 * 说明：分享图片/图文与按路径安装意图场景已迁移到 Android instrumentation
 * （见 androidTest 的 ProviderScenarioMigrationDeviceTest），此处不再重复。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class ShareIntentRemainingFinal27Test {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Before fun initializeBridge() = DawnBridge.init(app, true)

    @Test fun shutdownIntentCarriesInternalAction() {
        val intent = IntentUtils.shutdownIntent
        assertEquals("com.android.internal.intent.action.REQUEST_SHUTDOWN", intent.action)
        assertFalse(intent.getBooleanExtra("android.intent.extra.KEY_CONFIRM", true))
    }
}
