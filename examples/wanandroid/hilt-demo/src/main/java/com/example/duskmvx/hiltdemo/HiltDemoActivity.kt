/**
 * @projectName com.example.duskmvx.hiltdemo
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 展示 @IntoSet 注入结果的页面
 */
package com.example.duskmvx.hiltdemo

import android.os.Bundle
import android.widget.TextView
import androidx.activity.ComponentActivity
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** 页面只做展示：把 Hilt 汇总出的渠道列表写到屏幕上。 */
@AndroidEntryPoint
class HiltDemoActivity : ComponentActivity() {
    @Inject
    lateinit var registry: AnalyticsRegistry

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        registry.track("hilt_demo_open")
        val text = TextView(this).apply {
            text = "Hilt @IntoSet 注入渠道：\n" + registry.sinkNames.joinToString("\n") { "· $it" }
            textSize = 18f
            setPadding(48, 120, 48, 0)
        }
        setContentView(text)
    }
}
