package com.example.duskmvx.gradual

import android.app.Application
import com.lzq.dawn.DawnBridge

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-28T23:30:00+08:00
 * @version 0.0.32
 * @description 保留既有 Application，仅在原有初始化序列中注册工具门面。
 */
class ExistingApplication : Application() {
    /** 在原有 Application 初始化后按需接入框架门面。 */
    override fun onCreate() {
        super.onCreate()
        DawnBridge.init(this)
    }
}
