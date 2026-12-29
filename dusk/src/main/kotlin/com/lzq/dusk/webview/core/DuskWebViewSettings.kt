/**
 * @projectName com.lzq.dusk.webview.core
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 17:16"
 * @version 2.11.5
 * @description WebView 安全设置
 *
 * 集中描述 WebView 的脚本、存储、文件访问、User-Agent、缩放与图片加载开关。
 */
package com.lzq.dusk.webview.core

import androidx.annotation.AnyThread

/**
 * WebView 安全设置。
 *
 * 构造后不可变，可跨线程读取；写入真实 WebSettings 时由 [DuskWebViews] 在主线程应用。
 */
@AnyThread
class DuskWebViewSettings(
    /** 是否启用 JavaScript，默认开启以承载现代页面。 */
    val javaScriptEnabled: Boolean = true,
    /** 是否启用 DOM Storage。 */
    val domStorageEnabled: Boolean = true,
    /** 是否允许访问本地文件，默认关闭。 */
    val allowFileAccess: Boolean = false,
    /** 是否允许访问内容提供者，默认关闭。 */
    val allowContentAccess: Boolean = false,
    /** 自定义 User-Agent，空值表示系统默认。 */
    val userAgent: String? = null,
    /** 正文缩放百分比，默认一百。 */
    val textZoom: Int = 100,
    /** 是否自动加载图片，默认开启。 */
    val loadsImagesAutomatically: Boolean = true,
    /** 是否拦截网络图片，默认不拦截。 */
    val blockNetworkImage: Boolean = false,
)
