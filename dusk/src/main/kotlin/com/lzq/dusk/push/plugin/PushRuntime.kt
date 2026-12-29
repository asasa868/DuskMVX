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

import androidx.annotation.AnyThread
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.plugin.DuskCapabilityResetRegistry
import com.lzq.dusk.push.client.DuskPushClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** 推送运行时登记表，仅包内与测试可见。 */
@AnyThread
internal object PushRuntime {
    private val lock = Any()
    private var client: DuskPushClient? = null

    /**
     * 返回当前客户端。
     *
     * @throws IllegalStateException 插件尚未安装、已被回滚或配置显式关闭时抛出。
     */
    fun client(): DuskPushClient = synchronized(lock) {
        client ?: throw IllegalStateException(
            DuskErrorText.resolveKey("dusk_error_push_not_installed"),
        )
    }

    /** 按配置创建客户端并激活排队通道；重复安装保持首个实例。 */
    fun install(config: PushOptions, onRollback: (() -> Unit) -> Unit) {
        val created = synchronized(lock) {
            if (client != null) return
            val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            val newClient = DuskPushClient(newScope, autoRouteClicks = config.autoRouteClicks)
            val resetClient = { reset(newClient) }
            onRollback(resetClient)
            DuskCapabilityResetRegistry.register(this, resetClient)
            client = newClient
            newClient
        }
        created.install()
    }

    /** 取消收集并清空客户端，供测试隔离使用。 */
    fun reset() = reset(null)

    /** 回滚动作仅关闭登记时的客户端，重复执行也不会影响重试后的实例。 */
    private fun reset(expected: DuskPushClient?) {
        val previous = synchronized(lock) {
            val current = client ?: return
            if (expected != null && current !== expected) return
            DuskCapabilityResetRegistry.unregister(this)
            client = null
            current
        }
        previous.close()
    }
}
