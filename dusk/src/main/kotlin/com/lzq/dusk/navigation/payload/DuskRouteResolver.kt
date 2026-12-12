/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:05
 * @version 2.2.0
 * @description: 页面指令与深链规则的统一解析器
 *
 * 解析顺序固定为：解码器 → 注册表与配置门控 → 参数解码 → 解码错误接管 →
 * 兜底路由 → 忽略；深链规则复用同一注册表与门控，保证两条入口行为一致。
 */
package com.lzq.dusk.navigation.payload

import com.lzq.dusk.core.util.DuskVersion
import com.lzq.dusk.navigation.config.DuskFallback
import com.lzq.dusk.navigation.config.DuskNavigationOptions
import com.lzq.dusk.navigation.config.DuskRouteConfig
import com.lzq.dusk.navigation.config.compareVersionNames
import com.lzq.dusk.navigation.deeplink.DuskDeepLink
import com.lzq.dusk.navigation.h5.DuskH5Route
import com.lzq.dusk.navigation.route.DuskRoute
import kotlinx.coroutines.CancellationException

/** 把一份生效配置与宿主注册表组合成解析器。 */
internal class DuskRouteResolver(
    private val options: DuskNavigationOptions,
    private val config: DuskRouteConfig,
    private val registry: DuskRouteRegistry,
    private val currentVersion: String = DuskVersion.CURRENT,
) {
    /** 解码并解析一条原始页面指令。 */
    fun resolve(raw: String): DuskRouteResolution {
        val payload = try {
            options.payloadDecoder.decode(raw)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            return onDecodeFailure("", error)
        }
        return resolve(payload)
    }

    /** 解析一条已解码的页面指令。 */
    fun resolve(payload: DuskRoutePayload): DuskRouteResolution {
        val decoder = if (isEnabled(payload.page)) registry.decoderFor(payload.page) else null
        if (decoder == null) return onUnknown(payload)
        val route = try {
            decoder(payload.params)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            options.onDecodeError?.invoke(payload.page, error)?.let { return DuskRouteResolution.Resolved(it) }
            fallbackRoute()?.let { return DuskRouteResolution.Resolved(it) }
            return DuskRouteResolution.InvalidParams(payload.page, error)
        }
        return DuskRouteResolution.Resolved(route)
    }

    /** 把配置里的深链规则转换为可匹配的深链声明。 */
    fun configDeepLinks(): List<DuskDeepLink> = config.routes
        .filter { isEnabled(it.id) }
        .flatMap { rule ->
            rule.deepLinks.mapNotNull { link ->
                DuskDeepLink(
                    scheme = link.scheme,
                    host = link.host,
                    pathPattern = link.path,
                ) { params ->
                    registry.decoderFor(rule.id)?.let { decoder ->
                        runCatching { decoder(params.toRouteParams()) }.getOrNull()
                    }
                }
            }
        }

    /** 页面是否被配置启用且满足最低版本；未在配置中声明的页面按本地注册表放行。 */
    fun isEnabled(page: String): Boolean {
        val rule = config.routes.firstOrNull { it.id == page } ?: return true
        if (!rule.enabled) return false
        val minVersion = rule.minAppVersion ?: return true
        return compareVersionNames(currentVersion, minVersion) >= 0
    }

    /** 未知页面的接管顺序：宿主回调 → 兜底路由 → 兜底配置 → 忽略。 */
    private fun onUnknown(payload: DuskRoutePayload): DuskRouteResolution {
        options.onUnknownPage?.invoke(payload.page, payload)?.let { return DuskRouteResolution.Resolved(it) }
        fallbackRoute()?.let { return DuskRouteResolution.Resolved(it) }
        return DuskRouteResolution.Ignored(payload.page)
    }

    /** 解码失败时的接管顺序与未知页面一致。 */
    private fun onDecodeFailure(page: String, error: Throwable): DuskRouteResolution {
        options.onDecodeError?.invoke(page, error)?.let { return DuskRouteResolution.Resolved(it) }
        fallbackRoute()?.let { return DuskRouteResolution.Resolved(it) }
        return DuskRouteResolution.Ignored(page)
    }

    /** 宿主兜底路由优先，其次读取配置兜底策略。 */
    private fun fallbackRoute(): DuskRoute? {
        options.fallbackRoute?.let { return it }
        return when (val fallback = config.fallback) {
            DuskFallback.Home, DuskFallback.Ignore -> null
            is DuskFallback.H5 -> DuskH5Route(fallback.url)
        }
    }
}
