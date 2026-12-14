/**
 * @projectName com.example.dusk.consumer25
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.5.0
 * @description: 2.4 域名容灾的外部消费示例
 *
 * 策略只描述何时、按什么顺序切换地址；GET/HEAD 默认可在备用地址重放，
 * 其它方法必须带幂等键头才允许重放，POST 默认不重放。
 */
package com.example.dusk.consumer25

import com.lzq.dusk.network.failover.DuskFailoverCallFactory
import com.lzq.dusk.network.failover.DuskFailoverFailure
import com.lzq.dusk.network.failover.DuskFailoverPolicy
import okhttp3.Call

/** 域名容灾的消费示例。 */
object FailoverSample {
    // region snippet:failover.policy
    /** 主地址失败后冷却 60 秒；冷却结束按 30 秒间隔半开放行一次主地址探测。 */
    fun policy(): DuskFailoverPolicy = DuskFailoverPolicy(
        backupBaseUrls = listOf("https://backup.example.com/"),
        failureTypes = setOf(DuskFailoverFailure.CONNECT, DuskFailoverFailure.TIMEOUT, DuskFailoverFailure.DNS),
        cooldownMillis = 60_000L,
        probeIntervalMillis = 30_000L,
        maxAttempts = 2,
        idempotencyHeader = "Idempotency-Key",
    )
    // endregion

    // region snippet:failover.client
    /** 宿主自建客户端时手动包装；NetworkPlugin 安装时会自动完成同样的包装。 */
    fun client(delegate: Call.Factory, policy: DuskFailoverPolicy): Call.Factory =
        DuskFailoverCallFactory(delegate, policy)
    // endregion
}
