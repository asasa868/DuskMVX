/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 12:03
 * @version 2.3.0
 * @description: 相机能力门面
 *
 * 门面只暴露相机创建入口；配置在插件安装期冻结，未安装 `Camera` 插件时
 * 创建相机会抛出 [DuskCameraException]，不做静默降级。
 */
package com.lzq.dusk.camera

import androidx.annotation.AnyThread
import androidx.annotation.MainThread
import com.lzq.dusk.camera.plugin.DuskCameraRuntime

/** 相机能力门面，由 [com.lzq.dusk.Dusk.camera] 返回。 */
object DuskCameraProvider {
    /** 相机插件是否已完成配置冻结。 */
    @get:AnyThread
    val isInstalled: Boolean
        get() = DuskCameraRuntime.isInstalled

    /**
     * 创建一个新的相机实例。
     *
     * 每个实例独占一个相机内核；使用完毕必须调用 [DuskCamera.release]，
     * 否则会持续占用相机设备与分析线程。
     *
     * @throws DuskCameraException 相机插件未安装时抛出。
     */
    @MainThread
    fun createCamera(): DuskCamera = DuskCameraRuntime.createCamera()
}
