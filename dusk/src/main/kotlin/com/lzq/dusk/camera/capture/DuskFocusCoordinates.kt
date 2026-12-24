/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 11:20
 * @version 2.11.0
 * @description: 对焦坐标换算
 *
 * 公开 focus 接口使用 0..1 归一化坐标，CameraX 的 PreviewView MeteringPointFactory
 * 要求 PreviewView 本地像素坐标，在这里完成两者之间唯一的一层换算。
 */
package com.lzq.dusk.camera.capture

import android.graphics.PointF

/** 归一化对焦坐标到取景控件像素坐标的换算。 */
internal object DuskFocusCoordinates {
    /**
     * 把 0..1 归一化坐标换算为取景控件本地像素坐标。
     *
     * PreviewViewMeteringPointFactory 会按控件宽高与取景变换（ScaleType 裁剪、旋转、镜像）
     * 继续换算到传感器坐标，因此这里只需使用控件当前布局尺寸；控件尚未完成布局时返回空值，
     * 避免把 0..1 当作像素坐标导致对焦落到左上角。
     *
     * @param x 横向归一化位置，0 为左边缘、1 为右边缘。
     * @param y 纵向归一化位置，0 为上边缘、1 为下边缘。
     * @param viewWidth 取景控件当前宽度，单位像素。
     * @param viewHeight 取景控件当前高度，单位像素。
     * @return 控件坐标；宽高非正时返回 null。
     */
    fun toViewPoint(x: Float, y: Float, viewWidth: Int, viewHeight: Int): PointF? {
        if (viewWidth <= 0 || viewHeight <= 0) return null
        return PointF(
            x.coerceIn(0f, 1f) * viewWidth,
            y.coerceIn(0f, 1f) * viewHeight,
        )
    }
}
