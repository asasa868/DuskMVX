/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 12:02
 * @version 2.3.0
 * @description: 相机能力运行时登记表
 *
 * 插件安装只冻结配置与宿主上下文，不获取相机提供方、不绑定用例、不申请权限；
 * 能力实例在首次创建相机时才装配，因此可用 [cameraCreations] 断言懒初始化。
 */
package com.lzq.dusk.camera.plugin

import android.app.Application
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.lzq.dusk.camera.DuskCamera
import com.lzq.dusk.camera.capture.CameraXDuskCameraEngine
import com.lzq.dusk.camera.capture.DuskCameraError
import com.lzq.dusk.camera.capture.DuskCameraException
import com.lzq.dusk.camera.capture.DuskCameraPermissionChecker
import com.lzq.dusk.camera.config.DuskCameraOptions
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.plugin.DuskCapabilityResetRegistry
import java.util.concurrent.atomic.AtomicInteger

/** 相机能力运行时登记表，仅包内与测试可见。 */
internal object DuskCameraRuntime {
    private val lock = Any()
    private var application: Application? = null
    private var options: DuskCameraOptions? = null
    private val creations = AtomicInteger(0)

    /** 插件是否已完成配置冻结。 */
    val isInstalled: Boolean
        get() = synchronized(lock) { options != null }

    /** 已创建的相机实例数量，安装后未使用前必须为零。 */
    val cameraCreations: Int
        get() = creations.get()

    /** 冻结插件配置，只保存上下文，不触碰 CameraX。 */
    internal fun install(application: Application, options: DuskCameraOptions) {
        synchronized(lock) {
            this.application = application.applicationContext as? Application ?: application
            this.options = options
            creations.set(0)
            // 登记到内核重置表，测试基座重置与关闭时无需依赖相机包即可清理本运行时。
            DuskCapabilityResetRegistry.register(RESET_KEY, ::reset)
        }
    }

    /** 返回冻结后的选项，未安装时为空。 */
    internal fun options(): DuskCameraOptions? = synchronized(lock) { options }

    /**
     * 创建一个相机实例。
     *
     * @throws DuskCameraException 插件未安装时抛出。
     */
    fun createCamera(): DuskCamera {
        val host: Application
        val frozen: DuskCameraOptions
        synchronized(lock) {
            host = application ?: throw DuskCameraException.fromKey(
                DuskCameraError.UNKNOWN,
                DuskErrorKey("dusk_error_camera_not_installed"),
            )
            frozen = options ?: throw DuskCameraException.fromKey(
                DuskCameraError.UNKNOWN,
                DuskErrorKey("dusk_error_camera_not_installed"),
                context = host,
            )
        }
        val engine = CameraXDuskCameraEngine(host, frozen)
        val permissions = DuskCameraPermissionChecker { permission ->
            ContextCompat.checkSelfPermission(host, permission) == PackageManager.PERMISSION_GRANTED
        }
        creations.incrementAndGet()
        return DuskCamera(engine, permissions)
    }

    /** 清空登记表并移除内核重置登记项，供插件回滚与测试隔离使用；未安装时重复调用无副作用。 */
    fun reset() {
        DuskCapabilityResetRegistry.unregister(RESET_KEY)
        synchronized(lock) {
            options = null
            application = null
            creations.set(0)
        }
    }
}

/** 相机运行时在内核重置登记表中的键。 */
private val RESET_KEY = Any()
