/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.2.0
 * @description: 深链声明与零正则匹配
 *
 * 只支持「scheme + 可选 host + 命名路径段」三种匹配条件，命名段形如 `/article/{id}`；
 * 匹配过程按字符拆分比较，不编译任何正则，外部 URI 无法注入匹配表达式。
 */
package com.lzq.dusk.navigation.deeplink

import android.net.Uri
import com.lzq.dusk.navigation.route.DuskRoute

/**
 * 一条深链规则。
 *
 * @param scheme 必须匹配的 scheme，大小写不敏感，如 `dusk`。
 * @param host 必须匹配的 host，大小写不敏感；空值表示不限制 host。
 * @param pathPattern 路径模式，如 `/article/{id}`；命名段必须以整段 `{name}` 出现。
 * @param build 用命名段参数构造路由；返回空值表示放弃该规则并继续尝试下一条。
 */
data class DuskDeepLink(
    val scheme: String,
    val host: String? = null,
    val pathPattern: String,
    val build: (Map<String, String>) -> DuskRoute?,
) {
    /**
     * 判断 URI 是否命中本规则。
     *
     * @return 命中时返回命名段参数（已由 [Uri] 解码）；不命中或模式非法时返回空值。
     */
    internal fun match(uri: Uri): Map<String, String>? {
        val uriScheme = uri.scheme ?: return null
        if (!uriScheme.equals(scheme, ignoreCase = true)) return null
        if (host != null && !host.equals(uri.host, ignoreCase = true)) return null

        val patternSegments = splitPath(pathPattern) ?: return null
        val uriSegments = uri.pathSegments
        if (patternSegments.size != uriSegments.size) return null

        val params = LinkedHashMap<String, String>()
        patternSegments.forEachIndexed { index, pattern ->
            val name = placeholderName(pattern)
            if (name != null) {
                params[name] = uriSegments[index]
            } else if (pattern.contains('{') || pattern.contains('}') || pattern != uriSegments[index]) {
                // 字面段带花括号视为非法模式，不做模糊匹配。
                return null
            }
        }
        return params
    }

    private companion object {
        /** 拆分路径为段；出现非法命名段时返回空值。 */
        fun splitPath(path: String): List<String>? {
            val segments = path.split('/').filter { it.isNotEmpty() }
            segments.forEach { segment ->
                if (segment.contains('{') || segment.contains('}')) {
                    if (placeholderName(segment) == null) return null
                }
            }
            return segments
        }

        /** 识别整段命名参数，非法或非参数段返回空值。 */
        fun placeholderName(segment: String): String? {
            if (segment.length < 3 || segment.first() != '{' || segment.last() != '}') return null
            val name = segment.substring(1, segment.length - 1)
            if (name.isEmpty() || name.first().isDigit()) return null
            if (!name.all { it.isLetterOrDigit() || it == '_' }) return null
            return name
        }
    }
}
