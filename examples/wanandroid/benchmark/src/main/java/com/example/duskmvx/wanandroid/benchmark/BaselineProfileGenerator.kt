/**
 * @projectName com.example.duskmvx.wanandroid.benchmark
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: Baseline Profile 生成用例
 *
 * 由 `androidx.baselineprofile` 插件的 generateBaselineProfile 任务驱动，
 * 覆盖冷启动 + 首页首屏列表滚动两条真实用户路径。
 */
package com.example.duskmvx.wanandroid.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 收集暮光阅读启动与首页滚动路径的 Baseline Profile。 */
// region snippet:recipes.baseline-profile
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val baselineProfileRule = BaselineProfileRule()

    @Test
    fun startupAndHomeScroll() {
        baselineProfileRule.collect(
            packageName = BenchmarkTarget.PACKAGE_NAME,
            maxIterations = 10,
            stableIterations = 3,
        ) {
            pressHome()
            startActivityAndWait()
            device.waitForIdle()
            // 首屏向下滚动一次，把列表测量、图片占位与卡片绘制纳入 Profile。
            val centerX = device.displayWidth / 2
            device.swipe(
                centerX,
                (device.displayHeight * 0.72f).toInt(),
                centerX,
                (device.displayHeight * 0.28f).toInt(),
                12,
            )
            device.waitForIdle()
        }
    }
}
// endregion snippet:recipes.baseline-profile
