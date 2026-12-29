/**
 * @projectName com.lzq.dusk.debug.i18n
 * @author Lzq
 * @date Created by Lzq on 2026/12/29 18:10
 * @version 2.12.0
 * @description debug 源集专属资源解析辅助
 */
package com.lzq.dusk.debug.i18n

import android.content.Context
import android.content.res.Resources
import com.lzq.dusk.core.i18n.DuskErrorText

/**
 * 返回遵循框架当前应用语言的 debug 资源。
 *
 * 容器尚未绑定应用或本地化上下文创建失败时回退到调用方上下文，避免诊断面板因本地化失败而不可用。
 */
internal fun localizedDebugResources(context: Context): Resources =
    DuskErrorText.localizedApplicationContext()?.resources ?: context.resources
