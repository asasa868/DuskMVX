package com.example.duskmvx.quickstart

import android.app.Activity
import android.os.Bundle
import android.widget.TextView
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.string.StringUtils

/**
 * @projectName DuskMVX 快速接入示例
 * @author DuskMVX 示例
 * @date 2026-11-28T23:30:00+08:00
 * @version 0.0.32
 * @description 展示启动结果并校验公开的字符串资源读取 API。
 */
class QuickStartActivity : Activity() {
    /** 显示框架 Application 包名，并在启动时检查资源读取重载。 */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val packageName = DawnBridge.app.packageName
        val appLabel = checkNotNull(StringUtils.getString(R.string.quick_start_app_label))
        val welcome = checkNotNull(StringUtils.getString(R.string.quick_start_welcome, packageName))
        val steps = StringUtils.getStringArray(R.array.quick_start_steps)
        check(appLabel == "DuskMVX 快速开始")
        check(welcome == "DuskMVX 已初始化：$packageName")
        check(steps.contentEquals(arrayOf("Application", "Activity")))

        setContentView(TextView(this).apply {
            text = welcome
            textSize = 20f
            setPadding(32, 32, 32, 32)
        })
    }
}
