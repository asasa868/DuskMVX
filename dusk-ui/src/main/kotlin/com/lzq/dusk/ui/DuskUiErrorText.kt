/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date Created by Lzq on 2026/12/29 15:40
 * @version 2.12.0
 * @description 界面库错误与文本资源的独立多语言解析入口
 */
package com.lzq.dusk.ui

import android.content.Context
import androidx.annotation.AnyThread
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.ui.token.resolveDuskUiError

/**
 * 界面库错误与文本资源解析器。
 *
 * 复用主库的 [DuskErrorKey]，但只读取界面库自己的资源表；每个调用按当前语言重新解析，不缓存最终字符串。
 */
@AnyThread
object DuskUiErrorText {
    /**
     * 解析界面库资源键。
     *
     * 显式 [context] 优先；为空时使用主库桥接的当前应用上下文。应用语言覆盖沿用
     * `DuskContainer` 中 `DuskAppearanceController.appLocales` 的配置，覆盖 API 26–32。
     * 未知键、跨库键、资源缺失或格式失败时返回 [DuskErrorKey.value]，不抛出异常。
     *
     * @param context 可选的当前界面上下文。
     * @param key 稳定的资源键。
     * @param args 与译文位置占位符对应的参数。
     * @return 当前语言的文案，失败时返回资源键本身。
     */
    @JvmStatic
    @JvmName("resolve")
    fun resolve(
        context: Context? = null,
        key: DuskErrorKey,
        vararg args: Any?,
    ): String = resolveDuskUiError(context, key.value, *args)
}
