/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 12:50
 * @version 2.11.0
 * @description: CameraX 内核测试支撑
 *
 * 单元测试没有真实相机，取景、分析用例不会真正绑定。这里提供可统计关闭次数的相机帧替身，
 * 以及观察用例内部状态的小工具：分析用例上安装的回调、Preview 上的 SurfaceProvider 与状态通知。
 */
package com.lzq.dusk.camera.capture

import android.graphics.ImageFormat
import android.graphics.Rect
import android.media.Image
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageInfo
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import java.lang.reflect.Proxy
import java.nio.ByteBuffer

/** 可统计关闭次数的相机帧替身，内容是 2x2 的 YUV_420_888。 */
internal class FakeImageProxy(private val rotationDegrees: Int = 0) : ImageProxy {
    override val width: Int = WIDTH
    override val height: Int = HEIGHT
    override val format: Int = ImageFormat.YUV_420_888
    override val cropRect: Rect = Rect(0, 0, WIDTH, HEIGHT)
    private val framePlanes = arrayOf(
        plane(stride = WIDTH, capacity = WIDTH * HEIGHT),
        plane(stride = 1, capacity = 1),
        plane(stride = 1, capacity = 1),
    )

    /** 被关闭的次数。 */
    var closeCount: Int = 0
        private set

    // 内核只读取旋转角度；其余方法不会被调用，用动态代理避免依赖 CameraX 的内部实现类。
    private val info: ImageInfo = Proxy.newProxyInstance(
        ImageInfo::class.java.classLoader,
        arrayOf(ImageInfo::class.java),
    ) { _, method, _ ->
        when (method.name) {
            "getRotationDegrees" -> rotationDegrees
            "getTimestamp" -> 0L
            else -> null
        }
    } as ImageInfo

    override fun close() {
        closeCount++
    }

    override fun setCropRect(rect: Rect?) = Unit

    override fun getPlanes(): Array<ImageProxy.PlaneProxy> = framePlanes

    override fun getImageInfo(): ImageInfo = info

    override fun getImage(): Image? = null

    private fun plane(stride: Int, capacity: Int): ImageProxy.PlaneProxy =
        object : ImageProxy.PlaneProxy {
            override val rowStride: Int = stride
            override val pixelStride: Int = 1
            override val buffer: ByteBuffer = ByteBuffer.allocateDirect(capacity)
        }

    private companion object {
        const val WIDTH = 2
        const val HEIGHT = 2
    }
}

/** 记录 Preview 用例收到的激活、失活与重置通知。 */
internal class PreviewNotifications {
    /** 每次设置非空 SurfaceProvider 都会激活一次用例。 */
    var active: Int = 0
        private set

    /** 每次摘除 SurfaceProvider 都会让用例失活一次。 */
    var inactive: Int = 0
        private set

    /** 用例被整体重置的次数，对应相机会话重建。 */
    var reset: Int = 0
        private set

    /** 注册到 Preview 用例上的回调。 */
    val callback: UseCase.StateChangeCallback = object : UseCase.StateChangeCallback {
        override fun onUseCaseActive(useCase: UseCase) {
            active++
        }

        override fun onUseCaseInactive(useCase: UseCase) {
            inactive++
        }

        override fun onUseCaseUpdated(useCase: UseCase) = Unit

        override fun onUseCaseReset(useCase: UseCase) {
            reset++
        }
    }
}

/** 注册状态变化通知，用来判断 SurfaceProvider 是否被重复设置。 */
internal fun Preview.observe(notifications: PreviewNotifications) {
    UseCase::class.java
        .getDeclaredMethod("addStateChangeCallback", UseCase.StateChangeCallback::class.java)
        .apply { isAccessible = true }
        .invoke(this, notifications.callback)
}

/** Preview 用例上当前设置的 SurfaceProvider，未设置时为空。 */
internal val Preview.surfaceProviderOrNull: Preview.SurfaceProvider?
    get() = Preview::class.java.getDeclaredField("mSurfaceProvider").apply { isAccessible = true }.get(this) as Preview.SurfaceProvider?

/** 分析用例上当前安装的回调，已清空时为空。 */
internal val ImageAnalysis.installedAnalyzer: ImageAnalysis.Analyzer?
    get() = ImageAnalysis::class.java.getDeclaredField("mSubscribedAnalyzer").apply { isAccessible = true }.get(this) as ImageAnalysis.Analyzer?

/** 内核当前的分析用例。 */
internal val CameraXDuskCameraEngine.boundImageAnalysis: ImageAnalysis?
    get() = privateEngineField("imageAnalysis") as ImageAnalysis?

/** 内核的录像状态机。 */
internal val CameraXDuskCameraEngine.recordingSession: RecordingSession
    get() = privateEngineField("recording") as RecordingSession

/**
 * 内核的开录入口，对应已绑定的录像用例；未绑定或已停止、释放时为空。
 * 单元测试拿不到 CameraX 的 Recording，把它换成测试提供的入口即可驱动真实的 startRecording / stopRecording。
 */
internal var CameraXDuskCameraEngine.boundRecordingStarter: RecordingStarter?
    get() = privateEngineField("boundRecordingStarter") as RecordingStarter?
    set(value) {
        CameraXDuskCameraEngine::class.java.getDeclaredField("boundRecordingStarter").apply { isAccessible = true }.set(this, value)
    }

/** 可计数的录像句柄替身：终结事件由用例手动送达，这里只记录内核下达的停止与关闭。 */
internal class FakeRecordingHandle : RecordingHandle {
    /** 收到的正常停止请求数。 */
    var stopCount: Int = 0
        private set

    /** 收到的立即关闭次数。 */
    var closeCount: Int = 0
        private set

    override fun stop() {
        stopCount++
    }

    override fun close() {
        closeCount++
    }
}

/** 把内核的 Preview 用例替换为测试提供的实例，模拟相机绑定后的状态。 */
internal var CameraXDuskCameraEngine.boundPreview: Preview?
    get() = privateEngineField("preview") as Preview?
    set(value) {
        CameraXDuskCameraEngine::class.java.getDeclaredField("preview").apply { isAccessible = true }.set(this, value)
    }

private fun CameraXDuskCameraEngine.privateEngineField(name: String): Any? =
    CameraXDuskCameraEngine::class.java.getDeclaredField(name).apply { isAccessible = true }.get(this)
