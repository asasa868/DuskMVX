package com.lzq.dawn

import android.app.Application
import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Process
import com.lzq.dawn.util.components.acivity.ActivityLifecycleImpl
import com.lzq.dawn.util.log.DawnLogSwitchRegistry
import com.lzq.dawn.util.log.LogUtils
import com.lzq.dawn.util.toast.ToastUtils

/**
 * @projectName DuskMVX
 * @description 旧入口、自动入口和新配置的共享协调边界；没有模块分发或全局崩溃处理副作用。
 */
internal object DawnInitializationRuntime {
    private val state = DawnInitializationState(object : InitializationBackend<Application> {
        override val application get() = DawnBridge.boundApplicationForInitialization()
        override val debugEnabled get() = DawnBridge.isDebug
        override val logEnabled get() = DawnLogSwitchRegistry.currentValue()

        override fun prepare(host: Application, journal: InitializationJournal) {
            if (application === host) return
            val previous = application
            journal.onRollback { DawnBridge.setApplicationForInitialization(previous) }
            DawnBridge.setApplicationForInitialization(host)
            val previousToast = ToastUtils.applicationForInitialization()
            journal.onRollback { ToastUtils.restoreApplicationForInitialization(previousToast) }
            ToastUtils.init(host)
            // 先登记补偿，覆盖宿主先调用平台再抛错的部分注册。
            journal.onRollback { ActivityLifecycleImpl.INSTANCE.unInit(host) }
            ActivityLifecycleImpl.INSTANCE.init(host)
        }

        override fun apply(configuration: DawnConfiguration, journal: InitializationJournal) {
            val oldDebug = DawnBridge.isDebug
            journal.onRollback { DawnBridge.setDebugForInitialization(oldDebug) }
            DawnBridge.setDebugForInitialization(configuration.core.debug)
            // 没有日志插件时不能触碰 LogUtils/Config；现存日志配置也保持原样。
            val logging = configuration.logging ?: return
            val undoLog = try {
                LogUtils.applyInitializationSwitch(logging.enabled)
            } catch (failure: LinkageError) {
                // JVM 类初始化失败不能在进程内撤销，必须显式标记不可完整回滚。
                journal.onRollback { throw IllegalStateException("log preparation is not recoverable") }
                throw failure
            }
            journal.onRollback(undoLog)
        }

        override fun legacy(host: Application, isDebug: Boolean) = DawnBridge.initializeLegacy(host, isDebug)

        override fun processRole(host: Application): DawnProcessRole {
            val name = if (Build.VERSION.SDK_INT >= 28) Application.getProcessName() else
                (host.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.runningAppProcesses
                    ?.firstOrNull { it.pid == Process.myPid() }?.processName
            if (name.isNullOrEmpty()) return DawnProcessRole.UNKNOWN
            return if (host.packageName == name) DawnProcessRole.MAIN else DawnProcessRole.SECONDARY
        }
    })

    fun initialize(application: Application, configuration: DawnConfiguration) = state.initialize(application, configuration)
    fun snapshot() = state.snapshot()
    fun bindAutomatically(application: Application) = state.legacy(application, true, DawnInitializationSource.AUTOMATIC)
    fun legacy(application: Application, isDebug: Boolean) = state.legacy(application, isDebug, DawnInitializationSource.LEGACY)
}
