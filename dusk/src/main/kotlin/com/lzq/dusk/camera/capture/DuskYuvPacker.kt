/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:29
 * @version 2.3.0
 * @description: YUV 平面整理
 *
 * 相机输出的 YUV_420_888 各平面可能带行内边距，这里按行复制成连续内存，
 * 保证 [DuskFrame.data] 的布局与宽高严格对应，宿主可直接按平面切分。
 */
package com.lzq.dusk.camera.capture

import com.lzq.dusk.core.i18n.DuskErrorText
import java.nio.ByteBuffer

/** YUV 平面整理器。 */
internal object DuskYuvPacker {
    /** 单个平面的原始数据与步长。 */
    class Plane(val buffer: ByteBuffer, val rowStride: Int, val pixelStride: Int)

    /**
     * 把三个平面整理为连续的 Y、U、V 序列。
     *
     * @param planes 依次为 Y、U、V 平面。
     * @param width 图像宽度。
     * @param height 图像高度。
     * @return 连续内存的 YUV 数据。
     */
    fun pack(planes: List<Plane>, width: Int, height: Int): ByteArray {
        require(planes.size >= 3) {
            DuskErrorText.resolveKey("dusk_error_camera_yuv_planes_required")
        }
        require(width > 0 && height > 0) {
            DuskErrorText.resolveKey("dusk_error_camera_dimensions_positive", width, height)
        }
        val chromaWidth = (width + 1) / 2
        val chromaHeight = (height + 1) / 2
        val output = ByteArray(width * height + 2 * chromaWidth * chromaHeight)
        var offset = copyPlane(planes[0], width, height, output, 0)
        offset = copyPlane(planes[1], chromaWidth, chromaHeight, output, offset)
        copyPlane(planes[2], chromaWidth, chromaHeight, output, offset)
        return output
    }

    /** 按行复制一个平面到目标数组，返回写完后新的偏移。 */
    private fun copyPlane(plane: Plane, width: Int, height: Int, output: ByteArray, start: Int): Int {
        val source = plane.buffer.duplicate()
        val rowStride = if (plane.rowStride > 0) plane.rowStride else width * plane.pixelStride
        val pixelStride = if (plane.pixelStride > 0) plane.pixelStride else 1
        var offset = start
        for (row in 0 until height) {
            for (column in 0 until width) {
                val index = row * rowStride + column * pixelStride
                output[offset++] = if (index < source.limit()) source.get(index) else 0
            }
        }
        return offset
    }
}
