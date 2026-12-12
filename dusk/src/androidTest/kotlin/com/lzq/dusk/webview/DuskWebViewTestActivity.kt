/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 12:10
 * @version 2.3.1
 * @description: 仪器测试用 WebView 承载页
 *
 * WebView 必须在 Activity 上下文里创建与展示，测试通过这个空壳页面挂载实例。
 */
package com.lzq.dusk.webview

import android.app.Activity
import android.os.Bundle
import android.widget.FrameLayout

/** 仅提供容器的最小 Activity。 */
class DuskWebViewTestActivity : Activity() {
    /** WebView 挂载容器。 */
    lateinit var container: FrameLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        container = FrameLayout(this)
        setContentView(container)
    }
}
