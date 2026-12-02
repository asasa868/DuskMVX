package com.example.duskmvx.catalog.androidplatform

import android.app.Activity
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.IBinder

/** 提供真实清单元数据的活动类型；设备测试由主代理统一启动。 */
class CatalogMetadataActivity : Activity()

/** 仅提供清单查询目标，不创建后台工作。 */
class CatalogMetadataService : Service() {
    /** 不提供绑定通道。 */
    override fun onBind(intent: Intent?): IBinder? = null
}

/** 仅提供清单查询目标；测试不会发送广播。 */
class CatalogMetadataReceiver : BroadcastReceiver() {
    /** 收到显式广播时不产生外部副作用。 */
    override fun onReceive(context: Context, intent: Intent) = Unit
}
