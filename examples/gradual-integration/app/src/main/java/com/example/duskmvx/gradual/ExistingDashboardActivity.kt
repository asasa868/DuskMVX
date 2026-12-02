package com.example.duskmvx.gradual

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.example.duskmvx.catalog.architecture.ArchitectureMviActivity
import com.example.duskmvx.catalog.architecture.ArchitectureMvvmActivity
import com.example.duskmvx.catalog.architecture.CatalogFragmentActivity
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.network.NetworkUtils

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-28T23:30:00+08:00
 * @version 0.0.32
 * @description 保留既有 Activity，只在需要的页面查询框架能力。
 */
class ExistingDashboardActivity : Activity() {
    /** 读取当前连接状态，不接管现有页面基类和网络请求。 */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val connected = NetworkUtils.isConnected
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(TextView(this).apply {
            text = "既有 Application：" + DawnBridge.app.packageName + "\n网络已连接：" + connected
            textSize = 20f
            setPadding(32, 32, 32, 32)
        })
        content.addView(Button(this).apply {
            text = "查看模型视图示例"
            setOnClickListener { startActivity(Intent(this@ExistingDashboardActivity, ArchitectureMvvmActivity::class.java)) }
        })
        content.addView(Button(this).apply {
            text = "查看意图状态示例"
            setOnClickListener { startActivity(Intent(this@ExistingDashboardActivity, ArchitectureMviActivity::class.java)) }
        })
        content.addView(Button(this).apply {
            text = "查看片段与加载示例"
            setOnClickListener { startActivity(Intent(this@ExistingDashboardActivity, CatalogFragmentActivity::class.java)) }
        })
        setContentView(content)
    }
}
