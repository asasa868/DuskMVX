/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:24
 * @version 2.3.0
 * @description: 零 SDK 帧分析契约
 *
 * 框架只负责把相机帧整理成连续内存并回调，扫码、文字识别等能力由宿主
 * 外接 ML Kit / ZXing 实现，框架不分发任何原生识别库。
 */
package com.lzq.dusk.camera.analyzer

import androidx.annotation.WorkerThread

/**
 * 一帧可分析的图像数据。
 *
 * [data] 为按行紧密排列的 YUV 平面序列：先 Y（[width]×[height]），
 * 再 U、V（各为宽高一半，奇数尺寸向上取整），每像素一个字节；
 * [format] 与 Android `ImageFormat.YUV_420_888` 对应。
 *
 * @param data 连续内存的 YUV 数据。
 * @param format 图像格式，当前固定为 `ImageFormat.YUV_420_888`。
 * @param width 图像宽度，单位像素。
 * @param height 图像高度，单位像素。
 * @param rotationDegrees 需要顺时针旋转的角度，取值为 0/90/180/270。
 */
class DuskFrame internal constructor(
    val data: ByteArray,
    val format: Int,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
)

/** 帧分析器，宿主实现后交给 [DuskCamera.setFrameAnalyzer]。 */
fun interface DuskFrameAnalyzer {
    /**
     * 处理一帧图像。
     *
     * 回调在框架的分析线程上执行，实现方不得阻塞过久；返回后帧缓冲即被回收。
     *
     * @param frame 当前帧数据。
     */
    @WorkerThread
    fun analyze(frame: DuskFrame)
}
