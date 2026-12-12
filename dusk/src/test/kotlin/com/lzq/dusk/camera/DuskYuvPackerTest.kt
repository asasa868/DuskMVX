/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 12:26
 * @version 2.3.0
 * @description: YUV 平面整理测试
 *
 * 用带行内边距与像素步长的平面验证整理结果严格按宽高连续排列，
 * 保证宿主拿到的 [DuskFrame.data] 可以直接按平面切分。
 */
package com.lzq.dusk.camera

import com.lzq.dusk.camera.capture.DuskYuvPacker
import java.nio.ByteBuffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DuskYuvPackerTest {
    @Test
    fun rowsAreRepackedWithoutPadding() {
        // Y：宽 4 高 2，行步长 6；U/V：宽 2 高 1，行步长 4、像素步长 2。
        val y = plane(byteArrayOf(1, 2, 3, 4, 99, 99, 5, 6, 7, 8, 99, 99), rowStride = 6, pixelStride = 1)
        val u = plane(byteArrayOf(10, 99, 11, 99), rowStride = 4, pixelStride = 2)
        val v = plane(byteArrayOf(20, 99, 21, 99), rowStride = 4, pixelStride = 2)

        val packed = DuskYuvPacker.pack(listOf(y, u, v), width = 4, height = 2)

        assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 10, 11, 20, 21), packed)
        assertEquals(12, packed.size)
    }

    @Test
    fun oddDimensionsRoundChromaSizeUp() {
        val y = plane(ByteArray(3 * 3) { it.toByte() }, rowStride = 3, pixelStride = 1)
        val u = plane(ByteArray(4) { 7 }, rowStride = 2, pixelStride = 1)
        val v = plane(ByteArray(4) { 9 }, rowStride = 2, pixelStride = 1)

        val packed = DuskYuvPacker.pack(listOf(y, u, v), width = 3, height = 3)

        assertEquals(9 + 4 + 4, packed.size)
    }

    @Test
    fun missingPlanesAreRejected() {
        val y = plane(ByteArray(4), rowStride = 2, pixelStride = 1)

        assertThrows(IllegalArgumentException::class.java) {
            DuskYuvPacker.pack(listOf(y), width = 2, height = 2)
        }
    }

    @Test
    fun nonPositiveDimensionsAreRejected() {
        val y = plane(ByteArray(4), rowStride = 2, pixelStride = 1)
        val u = plane(ByteArray(1), rowStride = 1, pixelStride = 1)
        val v = plane(ByteArray(1), rowStride = 1, pixelStride = 1)

        assertThrows(IllegalArgumentException::class.java) {
            DuskYuvPacker.pack(listOf(y, u, v), width = 0, height = 2)
        }
    }

    private fun plane(bytes: ByteArray, rowStride: Int, pixelStride: Int): DuskYuvPacker.Plane =
        DuskYuvPacker.Plane(ByteBuffer.wrap(bytes), rowStride, pixelStride)
}
