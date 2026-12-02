package com.example.duskmvx.catalog.final27

import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.mvi.view.i.BaseMviIntent
import com.lzq.dawn.webSocket.WebSocketConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T23:40:00+08:00
 * @version 1.0.0
 * @description WebSocket 连接/重试配置无参默认值与 BaseMviIntent 无参状态默认值的直接消费者示例。
 *
 * 前置条件：纯 JVM；默认值即公开契约。
 * 限制：只验证无参默认值，自定义值分别由流式测试与 MVI 用例覆盖。
 */
class DirectConsumerFinal27Test {
    @Test fun connectionConfigNoArgKeepsSecondDefaults() {
        val config = WebSocketConfig.ConnectionConfig()
        assertEquals(10L, config.connectTimeout)
        assertEquals(3L, config.readTimeout)
        assertEquals(3L, config.writeTimeout)
    }

    @Test fun retryConfigNoArgKeepsMillisecondDefaults() {
        val config = WebSocketConfig.RetryConfig()
        assertEquals(5000L, config.retryInterval)
        assertEquals(3, config.maxRetries)
        assertEquals(2.0, config.backoffMultiplier, 0.0)
    }

    @Test fun baseMviIntentNoArgDefaultsToDefaultState() {
        val intent = BaseMviIntent()
        assertSame(BaseViewState.Default, intent.mViewState)
    }
}
