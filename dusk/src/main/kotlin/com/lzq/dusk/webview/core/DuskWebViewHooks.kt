/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 01:08
 * @version 2.0.0
 * @description: 文件选择与下载协同钩子
 *
 * 与核心包的权限、下载能力完全解耦：框架只转发系统回调，
 * 具体选择文件、落盘与进度展示由宿主通过回调注入。
 *
 * Cookie 边界：WebView 的 Cookie 存于 `CookieManager` 全局单例，
 * 框架不会自动跨 WebView 同步；需要登录态隔离的宿主应在创建前显式清理或按域注入。
 */
package com.lzq.dusk.webview.core

import android.net.Uri
import androidx.annotation.MainThread

/** 文件选择请求处理器。 */
@MainThread
interface DuskWebViewFileChooserHandler {
    /**
     * 处理一次文件选择请求。
     *
     * @param acceptTypes 接受的 MIME 类型列表。
     * @param allowMultiple 是否允许多选。
     * @param onResult 选择完成后回调，空列表表示取消。
     * @return 是否已接管本次请求；`false` 时框架回退到系统默认行为。
     */
    fun onShowFileChooser(
        acceptTypes: List<String>,
        allowMultiple: Boolean,
        onResult: (List<Uri>) -> Unit,
    ): Boolean
}

/** 一次下载请求。 */
data class DuskWebViewDownloadRequest(
    /** 下载地址。 */
    val url: String,
    /** 触发下载的页面 User-Agent。 */
    val userAgent: String?,
    /** 服务端内容处置头。 */
    val contentDisposition: String?,
    /** MIME 类型。 */
    val mimeType: String?,
    /** 内容长度，未知时为负。 */
    val contentLength: Long,
)

/** 下载请求处理器。 */
@MainThread
interface DuskWebViewDownloadHandler {
    /** 处理一次下载请求。 */
    fun onDownloadRequest(request: DuskWebViewDownloadRequest)
}

/** WebView 协同钩子集合。 */
class DuskWebViewHooks(
    /** 文件选择处理器。 */
    val fileChooser: DuskWebViewFileChooserHandler? = null,
    /** 下载处理器。 */
    val download: DuskWebViewDownloadHandler? = null,
)
