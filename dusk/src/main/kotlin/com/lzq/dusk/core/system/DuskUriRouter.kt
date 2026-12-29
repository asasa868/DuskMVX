/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 进程级 URI 路由注册表
 *
 * 推送点击、外部深链与 H5 跳转都把 URI 交给同一张注册表；路由之间互不感知，
 * 注册顺序即尝试顺序，首个返回 true 的路由生效。
 */
package com.lzq.dusk.core.system

import androidx.annotation.AnyThread
import java.util.concurrent.CopyOnWriteArrayList

/** 单条 URI 路由：返回 true 表示已消费该 URI。 */
@AnyThread
fun interface DuskUriRouter {
    /**
     * 尝试路由一个 URI。
     *
     * @return 已消费返回 true；无法处理返回 false。
     */
    fun route(uri: String): Boolean
}

/**
 * 线程安全的路由注册表。
 *
 * 注册与注销可在任意线程进行，同一实例重复注册保持幂等。单条路由抛出的异常会被
 * 吞掉并继续尝试后续路由，避免一条失效路由阻断整条链路。
 */
@AnyThread
object DuskUriRouters {
    private val routers = CopyOnWriteArrayList<DuskUriRouter>()

    /** 追加一条路由；同一实例重复注册不会产生第二份。 */
    fun register(router: DuskUriRouter) {
        routers.addIfAbsent(router)
    }

    /** 移除一条路由；未注册时无动作。 */
    fun unregister(router: DuskUriRouter) {
        routers.remove(router)
    }

    /**
     * 依次尝试已注册路由，首个返回 true 即成功。
     *
     * @return 是否有路由消费了该 URI；没有注册或全部返回 false 时为 false。
     */
    fun route(uri: String): Boolean {
        routers.forEach { router ->
            val handled = runCatching { router.route(uri) }.getOrDefault(false)
            if (handled) return true
        }
        return false
    }

    /** 清空全部路由，仅供测试隔离使用。 */
    internal fun reset() {
        routers.clear()
    }
}
