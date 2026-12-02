package com.example.duskmvx.catalog.servicenotification

import android.app.Application
import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder

/**
 * @projectName DuskMVX
 * @author Codex
 * @date 2026-11-29
 * @version 1.0
 * @description 在 Robolectric 沙箱中记录服务公开调用的应用边界
 */
class ServiceNotificationApplication : Application() {
    /**
     * @projectName DuskMVX
     * @author Codex
     * @date 2026-11-29
     * @version 1.0
     * @description 保存一次绑定调用的固定参数
     */
    data class ServiceBindingRecord(
        val intent: Intent,
        val connection: ServiceConnection,
        val flags: Int
    )

    val foregroundServiceStarts = mutableListOf<Intent>()
    val serviceStops = mutableListOf<Intent>()
    val serviceBindings = mutableListOf<ServiceBindingRecord>()
    val serviceUnbindings = mutableListOf<ServiceConnection>()
    var stopServiceResult: Boolean = true

    override fun startForegroundService(service: Intent): ComponentName? {
        val recorded = Intent(service)
        foregroundServiceStarts += recorded
        return recorded.component
    }

    override fun stopService(name: Intent): Boolean {
        serviceStops += Intent(name)
        return stopServiceResult
    }

    override fun bindService(service: Intent, conn: ServiceConnection, flags: Int): Boolean {
        serviceBindings += ServiceBindingRecord(Intent(service), conn, flags)
        return true
    }

    override fun unbindService(conn: ServiceConnection) {
        serviceUnbindings += conn
    }
}

/**
 * @projectName DuskMVX
 * @author Codex
 * @date 2026-11-29
 * @version 1.0
 * @description 提供可由公开服务工具构造的固定服务类，不启动真实服务
 */
class ServiceNotificationTargetService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}
