/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 域名容灾策略
 *
 * 策略只描述何时、按什么顺序切换地址，不持有客户端实例；同一份策略可被多个网络实例复用。
 */
package com.lzq.dusk.network.failover

import com.lzq.dusk.core.i18n.DuskErrorText
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * 域名容灾策略。
 *
 * 备用地址按声明顺序尝试，[maxAttempts] 是包含首次请求在内的总尝试次数。
 * 主地址连续失败后进入冷却期，冷却期内直接走备用地址；冷却结束后按 [probeIntervalMillis]
 * 节流地放行一次主地址探测请求，探测成功即恢复主地址。
 *
 * 会话注意事项：Cookie 按真实请求地址匹配，主备域名不同时不会互相携带 Cookie；
 * `Authorization` 等显式请求头会被完整保留。备用站点必须与主站同源信任，
 * 或由宿主自行提供与会话无关的鉴权头，否则切换后可能读到他人的会话数据。
 *
 * 集合字段在通过 [com.lzq.dusk.network.http.DuskNetwork.Builder] 构建时会复制并冻结；
 * 不要依赖构造后继续修改传入的可变集合来动态调整策略。
 *
 * @param backupBaseUrls 备用基础地址，至少一个；只使用其中的 scheme、host、port 与路径前缀，
 *   请求路径与查询参数始终取自原始请求。
 * @param failureTypes 允许触发切换的失败类型，默认三类全部启用。
 * @param cooldownMillis 主地址失败后的冷却时长，冷却期内不再尝试主地址。
 * @param probeIntervalMillis 冷却结束后两次主地址探测之间的最小间隔。
 * @param maxAttempts 单次请求的总尝试次数（含主地址），至少为 2。
 * @param idempotencyHeader 幂等键请求头名；配置后带该头的非 GET/HEAD 请求也允许重放到备用地址。
 */
data class DuskFailoverPolicy(
    val backupBaseUrls: List<String>,
    val failureTypes: Set<DuskFailoverFailure> = DuskFailoverFailure.entries.toSet(),
    val cooldownMillis: Long = 60_000L,
    val probeIntervalMillis: Long = 30_000L,
    val maxAttempts: Int = 2,
    val idempotencyHeader: String? = null,
) {
    init {
        require(backupBaseUrls.isNotEmpty()) {
            DuskErrorText.resolveKey("dusk_error_failover_least_one_backup_url_required")
        }
        backupBaseUrls.forEach { url ->
            require(url == url.trim()) {
                DuskErrorText.resolveKey("dusk_error_failover_backup_url_must_not_contain_leading_trailing", url)
            }
            require(url.toHttpUrlOrNull() != null) {
                DuskErrorText.resolveKey("dusk_error_failover_backup_url_must_valid_http_https_url", url)
            }
        }
        require(failureTypes.isNotEmpty()) {
            DuskErrorText.resolveKey("dusk_error_failover_failure_type_set_must_not_empty")
        }
        require(cooldownMillis >= 0L) {
            DuskErrorText.resolveKey("dusk_error_failover_cooldown_duration_must_not_negative", cooldownMillis)
        }
        require(probeIntervalMillis >= 0L) {
            DuskErrorText.resolveKey("dusk_error_failover_probe_interval_must_not_negative", probeIntervalMillis)
        }
        require(maxAttempts >= 2) {
            DuskErrorText.resolveKey("dusk_error_failover_attempts_at_least_two", maxAttempts)
        }
        require(idempotencyHeader == null || idempotencyHeader.isNotBlank()) {
            DuskErrorText.resolveKey("dusk_error_failover_idempotency_header_name_must_not_blank")
        }
    }
}
