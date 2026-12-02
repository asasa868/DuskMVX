package com.example.duskmvx.quickstart

import com.lzq.dawn.base.app.BaseApplication

/**
 * @projectName DuskMVX 快速接入示例
 * @author DuskMVX 示例
 * @date 2026-11-28T23:30:00+08:00
 * @version 0.0.32
 * @description 通过框架 Application 基类启动默认模块初始化。
 */
class QuickStartApplication : BaseApplication() {
    /** 接收网络状态变化。 */
    override fun isNetWorkConnected(isConnected: Boolean) = Unit
}
