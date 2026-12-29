/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 00:40
 * @version 2.0.0
 * @description: 不可变的网页协议安全策略
 *
 * 冻结允许协议、超时、暗色策略与多进程目录后缀；高危本地及脚本协议始终拒绝，
 * SSL 错误一律取消，绝不提供无条件 `proceed()` 的开关。
 */
package com.lzq.dusk.webview.core

import androidx.annotation.AnyThread
import com.lzq.dusk.core.i18n.DuskErrorText
import java.net.URI
import java.util.Collections
import java.util.Locale

/** 算法暗色策略。 */
enum class DuskWebViewDarkMode {
    /** 不启用算法暗色。 */
    NONE,

    /** 系统深色时启用官方算法暗色。 */
    ALGORITHMIC,
}

/** SSL 错误处置结论。 */
enum class DuskSslDecision {
    /** 取消加载，默认且唯一允许的结论。 */
    CANCEL,

    /** 继续加载；框架永不返回该结论。 */
    PROCEED,
}

/**
 * 网页安全策略。
 *
 * @param allowedSchemes 允许的协议集合，只接受 `https` 与 `http`。
 * @param timeoutSeconds 加载超时秒数。
 * @param darkMode 算法暗色策略。
 * @param dataDirectorySuffix 多进程数据目录后缀，空值表示不设置。
 */
@AnyThread
class DuskWebViewPolicy(
    allowedSchemes: Set<String> = setOf("https", "http"),
    val timeoutSeconds: Long = 20L,
    val darkMode: DuskWebViewDarkMode = DuskWebViewDarkMode.ALGORITHMIC,
    dataDirectorySuffix: String? = null,
) {
    /** 返回已规范化且不可修改的网络协议集合。 */
    val allowedSchemes: Set<String> = Collections.unmodifiableSet(allowedSchemes.map { it.lowercase(Locale.ROOT) }.toSet())

    /** 返回已校验的多进程目录后缀。 */
    val dataDirectorySuffix: String? = dataDirectorySuffix?.also { suffix ->
        require(suffix.isNotBlank()) {
            DuskErrorText.resolveKey("dusk_error_webview_data_directory_suffix_must_not_blank")
        }
        require(!suffix.contains('/') && !suffix.contains('\\')) {
            DuskErrorText.resolveKey("dusk_error_webview_data_directory_suffix_must_not_contain_path")
        }
    }

    init {
        require(timeoutSeconds > 0L) {
            DuskErrorText.resolveKey("dusk_error_webview_timeout_must_greater_than_zero")
        }
        require(this.allowedSchemes.all { it == "https" || it == "http" }) {
            DuskErrorText.resolveKey("dusk_error_webview_only_secure_network_schemes_are_allowed")
        }
    }

    /** 校验完整网络地址，拒绝空串、非法地址、缺失主机与不受信任协议。 */
    fun isUrlAllowed(url: String): Boolean {
        if (url.isBlank() || url != url.trim()) return false
        val uri = try {
            URI(url)
        } catch (_: java.net.URISyntaxException) {
            return false
        }
        return uri.scheme?.lowercase(Locale.ROOT) in allowedSchemes &&
            !uri.host.isNullOrBlank() && !uri.isOpaque && uri.rawUserInfo == null
    }

    /**
     * 决定 SSL 错误是否继续加载。
     *
     * 框架永远返回 [DuskSslDecision.CANCEL]，宿主不得通过参数绕过。
     */
    @Suppress("UNUSED_PARAMETER")
    fun sslErrorDecision(url: String, primaryError: Int): DuskSslDecision = DuskSslDecision.CANCEL

    /** 系统深色时是否应启用官方算法暗色。 */
    fun shouldAlgorithmicDarken(systemDark: Boolean): Boolean =
        systemDark && darkMode == DuskWebViewDarkMode.ALGORITHMIC
}
