/**
 * @projectName com.example.duskmvx.wanandroid.benchmark
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 基准目标与被测包名常量
 *
 * 基准只针对主 app 的 release 系变体（nonMinifiedRelease），不额外引入业务依赖。
 */
package com.example.duskmvx.wanandroid.benchmark

/** 基准目标应用与被测参数。 */
object BenchmarkTarget {
    /** 暮光阅读主包名；release 系变体不带 applicationIdSuffix。 */
    const val PACKAGE_NAME: String = "com.example.duskmvx.wanandroid"

    /** 每个宏基准用例的测量轮数，兼顾模拟器稳定性与耗时。 */
    const val ITERATIONS: Int = 5
}
