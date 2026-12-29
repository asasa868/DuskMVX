/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:05
 * @version 2.2.0
 * @description: 后端下发路由与深链规则契约
 *
 * 远端配置是不可信输入：每一级都要整体解码并做语义校验，任一级失败静默回退下一级；
 * 配置只描述页面开关、最低版本、深链与 H5 主机，不携带可执行内容。
 */
package com.lzq.dusk.navigation.config

import com.lzq.dusk.core.i18n.DuskErrorText
import java.net.URI
import java.util.Locale
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 远端路由配置来源；失败返回空值或抛异常，由框架回退缓存与内置默认值。 */
fun interface DuskRouteConfigSource {
    /** 拉取远端 JSON 文本。 */
    suspend fun fetch(): String?
}

/**
 * 一份完整的路由配置。
 *
 * @param version 配置版本号，必须非负且不小于已有缓存版本才会被采纳。
 * @param routes 页面规则集合，id 不得重复。
 * @param fallback 未知页面与解析失败时的兜底策略。
 */
@Serializable
data class DuskRouteConfig(
    val version: Int,
    val routes: List<DuskRouteRule> = emptyList(),
    val fallback: DuskFallback = DuskFallback.Home,
)

/**
 * 单个页面的下发规则。
 *
 * @param id 页面 id，与 [DuskRouteRegistry] 的注册键一致。
 * @param enabled 是否启用该页面，关闭后视同未知页面。
 * @param minAppVersion 最低应用版本，低于该版本视同未知页面。
 * @param deepLinks 该页面的深链规则。
 * @param h5Hosts 该页面允许加载的 H5 主机，参与 H5 白名单交集。
 */
@Serializable
data class DuskRouteRule(
    val id: String,
    val enabled: Boolean = true,
    val minAppVersion: String? = null,
    val deepLinks: List<DuskDeepLinkRule> = emptyList(),
    val h5Hosts: List<String> = emptyList(),
)

/**
 * 后端下发的深链规则。
 *
 * @param scheme 深链协议，必须是合法且非危险的 scheme。
 * @param host 主机，空值表示不限制 host。
 * @param path 路径模式，如 `/article/{id}`，命名段会作为页面参数。
 */
@Serializable
data class DuskDeepLinkRule(
    val scheme: String,
    val host: String? = null,
    val path: String,
)

/** 未知页面或解析失败时的兜底策略。 */
@Serializable
sealed interface DuskFallback {
    /** 回到首页，由宿主在配置中提供 `fallbackRoute` 决定具体路由。 */
    @Serializable
    @SerialName("home")
    data object Home : DuskFallback

    /** 打开指定 H5 页面，地址必须是 https。 */
    @Serializable
    @SerialName("h5")
    data class H5(val url: String) : DuskFallback

    /** 放弃处理。 */
    @Serializable
    @SerialName("ignore")
    data object Ignore : DuskFallback
}

/** 生效配置的来源级别。 */
enum class DuskRouteConfigOrigin {
    /** 本次刷新从远端成功获取。 */
    REMOTE,

    /** 远端不可用或校验失败，使用持久化缓存。 */
    CACHE,

    /** 远端与缓存都不可用，使用内置默认配置。 */
    DEFAULT,
}

/**
 * 当前生效配置的状态快照。
 *
 * @param origin 生效级别。
 * @param updatedAt 本次刷新时间戳，毫秒。
 * @param error 本次刷新中发生的最后一次失败原因，成功且无失败时为空。
 */
data class DuskRouteConfigState(
    val origin: DuskRouteConfigOrigin,
    val updatedAt: Long,
    val error: String? = null,
)

/** 配置语义校验器。 */
internal object DuskRouteConfigValidator {
    private val hostPattern = Regex("^[a-z0-9]([a-z0-9.-]*[a-z0-9])?(:[0-9]{1,5})?$")
    private val schemePattern = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*$")
    private val versionPattern = Regex("^[0-9]+(\\.[0-9]+)*$")
    private val dangerousSchemes = setOf("javascript", "file", "content", "data", "about", "blob")

    /**
     * 校验一份配置。
     *
     * @return 为空表示通过；否则返回可直接记录的中文失败原因。
     */
    fun validate(config: DuskRouteConfig): String? {
        if (config.version < 0) {
            return DuskErrorText.resolveKey(
                "dusk_error_route_config_configuration_version_must_not_negative",
                config.version,
            )
        }
        val ids = HashSet<String>()
        config.routes.forEach { rule ->
            if (rule.id.isBlank()) {
                return DuskErrorText.resolveKey("dusk_error_route_config_route_id_must_not_blank")
            }
            if (!ids.add(rule.id)) {
                return DuskErrorText.resolveKey("dusk_error_route_config_duplicate_route_id", rule.id)
            }
            rule.minAppVersion?.let { version ->
                if (!versionPattern.matches(version)) {
                    return DuskErrorText.resolveKey(
                        "dusk_error_route_config_invalid_minimum_version_format",
                        version,
                    )
                }
            }
            rule.h5Hosts.forEach { host ->
                if (!hostPattern.matches(host.lowercase(Locale.ROOT))) {
                    return DuskErrorText.resolveKey("dusk_error_route_config_invalid_h5_host", host)
                }
            }
            rule.deepLinks.forEach { link -> validateDeepLink(link)?.let { return it } }
        }
        return when (val fallback = config.fallback) {
            is DuskFallback.H5 -> validateHttpsUrl(fallback.url)
            else -> null
        }
    }

    /** 校验深链规则的 scheme、host 与路径。 */
    fun validateDeepLink(link: DuskDeepLinkRule): String? {
        val scheme = link.scheme.lowercase(Locale.ROOT)
        if (!schemePattern.matches(link.scheme) || scheme in dangerousSchemes) {
            return DuskErrorText.resolveKey("dusk_error_route_config_invalid_deep_link_scheme", link.scheme)
        }
        link.host?.let { host ->
            if (!hostPattern.matches(host.lowercase(Locale.ROOT))) {
                return DuskErrorText.resolveKey("dusk_error_route_config_invalid_deep_link_host", host)
            }
        }
        if (!link.path.startsWith("/")) {
            return DuskErrorText.resolveKey("dusk_error_route_config_deep_link_path_must_start", link.path)
        }
        return null
    }

    /** 兜底 H5 地址必须是 https 且不含用户信息。 */
    private fun validateHttpsUrl(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull()
            ?: return DuskErrorText.resolveKey("dusk_error_route_config_invalid_fallback_h5_url", url)
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank() || uri.rawUserInfo != null) {
            return DuskErrorText.resolveKey("dusk_error_route_config_fallback_h5_url_must_use_https", url)
        }
        return null
    }
}

/** 比较点分版本号，缺失位按 0 处理。 */
internal fun compareVersionNames(current: String, required: String): Int {
    fun parts(value: String): List<Int> = value.trim().split('.').map { part ->
        part.takeWhile(Char::isDigit).toIntOrNull() ?: 0
    }
    val left = parts(current)
    val right = parts(required)
    for (index in 0 until maxOf(left.size, right.size)) {
        val difference = left.getOrElse(index) { 0 }.compareTo(right.getOrElse(index) { 0 })
        if (difference != 0) return difference
    }
    return 0
}
