/**
 * @projectName com.example.duskmvx.hiltdemo
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: Hilt 示范模块的 Application 入口
 */
package com.example.duskmvx.hiltdemo

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/** 触发 Hilt 组件生成；仅存在于独立示范模块。 */
@HiltAndroidApp
class HiltDemoApplication : Application()
