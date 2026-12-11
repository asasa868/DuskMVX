/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11
 * @version 2.0.0
 * @description: WebView 地址闸门测试，覆盖正文内跳转后的重组与入参变化
 */
package com.lzq.dusk.webview.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 验证只有调用方地址变化才触发重新加载。 */
class DuskWebViewUrlGateTest {
    @Test
    fun sameRequestedUrlDoesNotReloadAfterInternalNavigation() {
        val gate = DuskWebViewUrlGate("https://example.com/article")

        // 正文内已经跳到别的地址，重组仍用原地址，不得把页面拉回。
        assertFalse(gate.shouldLoad("https://example.com/article"))
        assertFalse(gate.shouldLoad("https://example.com/article"))
    }

    @Test
    fun changedRequestedUrlLoadsOnce() {
        val gate = DuskWebViewUrlGate("https://example.com/one")

        assertTrue(gate.shouldLoad("https://example.com/two"))
        assertFalse(gate.shouldLoad("https://example.com/two"))
    }

    @Test
    fun markLoadedSuppressesDuplicateInitialLoad() {
        val gate = DuskWebViewUrlGate("https://example.com/one")

        gate.markLoaded("https://example.com/one")
        assertFalse(gate.shouldLoad("https://example.com/one"))
        assertTrue(gate.shouldLoad("https://example.com/other"))
    }
}
