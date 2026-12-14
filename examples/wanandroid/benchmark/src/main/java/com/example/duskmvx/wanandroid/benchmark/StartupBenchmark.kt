/**
 * @projectName com.example.duskmvx.wanandroid.benchmark
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 冷启动 Macrobenchmark
 *
 * 两组对照：仅 JIT（CompilationMode.None）与 Baseline Profile 部分编译
 * （CompilationMode.Partial + BaselineProfileMode.Require），用于量化 Profile 收益。
 */
package com.example.duskmvx.wanandroid.benchmark

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.MemoryUsageMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 测量暮光阅读冷启动耗时。 */
@OptIn(ExperimentalMetricApi::class)
@RunWith(AndroidJUnit4::class)
class StartupBenchmark {
    @get:Rule
    val macrobenchmarkRule = MacrobenchmarkRule()

    private fun startupMetrics() = listOf(
        StartupTimingMetric(),
        MemoryUsageMetric(MemoryUsageMetric.Mode.Max),
    )

    /** 仅 JIT 的基线组：不依赖已安装的 Baseline Profile。 */
    @Test
    fun startupJitOnly() = macrobenchmarkRule.measureRepeated(
        packageName = BenchmarkTarget.PACKAGE_NAME,
        metrics = startupMetrics(),
        iterations = BenchmarkTarget.ITERATIONS,
        startupMode = StartupMode.COLD,
        compilationMode = CompilationMode.None(),
    ) {
        pressHome()
        startActivityAndWait()
    }

    /** 安装 Baseline Profile 后的部分编译组；缺少 Profile 时用例会直接失败。 */
    @Test
    fun startupWithBaselineProfile() = macrobenchmarkRule.measureRepeated(
        packageName = BenchmarkTarget.PACKAGE_NAME,
        metrics = startupMetrics(),
        iterations = BenchmarkTarget.ITERATIONS,
        startupMode = StartupMode.COLD,
        compilationMode = CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.Require),
    ) {
        pressHome()
        startActivityAndWait()
    }
}
