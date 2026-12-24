/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:32
 * @version 2.3.0
 * @description: 相机内核抽象
 *
 * 包内把相机拆成「状态机」与「内核」两层：[DuskCamera] 只依赖本接口，
 * 生产实现包装 CameraX，单元测试用假实现即可覆盖全部状态与错误路径。
 */
package com.lzq.dusk.camera.capture

import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import com.lzq.dusk.camera.analyzer.DuskFrameAnalyzer
import com.lzq.dusk.camera.config.DuskFlashMode
import com.lzq.dusk.camera.config.DuskLens

/** 相机内核契约，仅供包内实现与测试替身使用。 */
internal interface DuskCameraEngine {
    /** 设备支持的最小缩放倍率。 */
    val minZoomRatio: Float

    /** 设备支持的最大缩放倍率。 */
    val maxZoomRatio: Float

    /** 当前缩放倍率。 */
    val currentZoomRatio: Float

    /** 绑定取景控件，用于预览画面与对焦坐标换算。 */
    fun attachPreview(previewView: PreviewView)

    /** 解绑取景控件；传入控件与当前绑定不一致时忽略。 */
    fun detachPreview(previewView: PreviewView?)

    /** 绑定指定镜头到生命周期；重复调用会重新绑定。 */
    suspend fun start(lifecycleOwner: LifecycleOwner, lens: DuskLens)

    /** 解绑全部用例，保留已注册的帧分析器。 */
    suspend fun stop()

    /** 切换镜头，仅在已启动时重新绑定。 */
    fun setLens(lens: DuskLens)

    /** 设置闪光灯模式。 */
    fun setFlash(mode: DuskFlashMode)

    /** 设置缩放倍率，调用方已完成范围夹取。 */
    fun setZoom(ratio: Float)

    /** 在归一化坐标处对焦，取值 0–1。 */
    fun focus(x: Float, y: Float)

    /** 拍照并保存，返回可读的内容地址。 */
    suspend fun takePhoto(): DuskCapturedPhoto

    /** 开始录像，录制进度通过 [Listener] 回报。 */
    fun startRecording()

    /** 结束录像并返回可读的内容地址。 */
    suspend fun stopRecording(): DuskCapturedVideo

    /** 注册或清除帧分析器，传空值即停止分析并释放分析用例。 */
    fun setFrameAnalyzer(analyzer: DuskFrameAnalyzer?)

    /** 订阅内核事件，后注册者覆盖前者。 */
    fun setListener(listener: Listener?)

    /** 释放内核资源，之后不可复用。 */
    fun release()

    /** 内核事件回调。 */
    interface Listener {
        /** 相机运行期失败。 */
        fun onError(error: DuskCameraError, cause: Throwable?)

        /** 设备回报的缩放倍率变化。 */
        fun onZoomChanged(ratio: Float)

        /** 录像进度，单位毫秒。 */
        fun onRecordingProgress(elapsedMs: Long)
    }
}
