/**
 * @projectName com.lzq.dusk.push
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 推送运行时登记表
 *
 * 客户端只在插件安装时创建；未安装、已回滚或被配置禁用时对外不可见。
 */
package com.lzq.dusk.push.plugin

import com.lzq.dusk.core.plugin.DuskCapabilityResetRegistry
import com.lzq.dusk.push.client.DuskPushClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** 推送运行时登记表，仅包内与测试可见。 */
internal object PushRuntime {
    private val lock = Any()
    private var scope: CoroutineScope? = null
    private var client: DuskPushClient? = null

    /**
     * 返回当前客户端。
     *
     * @throws IllegalStateException 插件尚未安装、已被回滚或配置显式关闭时抛出。
     */
    fun client(): DuskPushClient = synchronized(lock) {
        client ?: throw IllegalStateException("推送插件尚未安装：请在隐私同意后调用 Dusk.activateDeferred()")
    }

    /** 按配置创建客户端并激活排队通道；重复安装保持首个实例。 */
    fun install(config: PushConfig) {
        val created = synchronized(lock) {
            if (client != null) return
            val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            scope = newScope
            DuskCapabilityResetRegistry.register(this, ::reset)
            DuskPushClient(newScope, autoRouteClicks = config.autoRouteClicks).also { client = it }
        }
        created.install()
    }

    /** 取消收集并清空客户端，供插件回滚与测试隔离使用。 */
    fun reset() {
        val previousScope: CoroutineScope?
        synchronized(lock) {
            DuskCapabilityResetRegistry.unregister(this)
            previousScope = scope
            scope = null
            client = null
        }
        previousScope?.cancel()
    }
}
