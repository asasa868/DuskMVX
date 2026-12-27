/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 15:26
 * @version 2.11.3
 * @description: 阅读类设备用例共用的受控页面与网页读取
 *
 * 长文每段固定高度并带序号，滚动位置可以直接从屏幕顶部是第几段读出来；
 * 验证页与登录墙沿用真实站点的结构，用来确认它们不会被当成离线正文。
 */
package com.example.duskmvx.wanandroid

import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import org.json.JSONTokener
import org.junit.Assert.assertTrue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** 受控长文：[paragraphs] 段固定高度的正文，每段带三位序号。 */
internal fun longArticleHtml(paragraphs: Int = 120): String = buildString {
    append("<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>受控阅读正文</title></head><body>")
    append("<h1>受控阅读正文</h1><p>阅读成功</p>")
    for (index in 1..paragraphs) {
        append("<p style=\"height:120px;margin:0\">第 ").append(index.toString().padStart(3, '0')).append(" 段 正文内容</p>")
    }
    append("</body></html>")
}

/** 公众号对非浏览器请求返回的验证页：标题为空，只有一句提示和一个验证按钮。 */
internal fun verificationPageHtml(): String = """
    <!DOCTYPE html>
    <html>
        <head>
            <meta charset="utf-8">
            <title></title>
            <link rel="stylesheet" href="//res.example.com/style/page/secitptpage/verify82c938.css" media="all">
        </head>
        <body>
            <div class="weui-msg">
                <h2 class="weui-msg__title">环境异常</h2>
                <p class="weui-msg__desc">当前环境异常，完成验证后即可继续访问。</p>
                <a class="weui-btn" id="js_verify">去验证</a>
            </div>
        </body>
    </html>
""".trimIndent()

/** 站点文章页：登录弹层只靠外链样式隐藏，登录表单排在正文之前；离线没有样式时表单直接外露。 */
internal fun loginWallPageHtml(title: String): String = """
    <!DOCTYPE html>
    <html>
        <head>
            <meta charset="utf-8">
            <title>$title</title>
            <link rel="stylesheet" href="/css/blog.css">
        </head>
        <body>
            <div class="nav_login"><a onclick="showLoginDialog()">登录</a><a onclick="showRegisterDialog()">注册</a></div>
            <div class="dialog_div login_dialog" id="loginDialog">
                <h2 class="title"><span>登录</span></h2>
                <input class="normal_input" type="text" name="username" placeholder="请输入用户名" />
                <input class="normal_input" type="password" name="password" placeholder="请输入密码" />
                <span class="btn save">登录</span>
            </div>
            <div id="article"><h1>$title</h1><p>受控阅读正文</p><p>阅读成功</p></div>
        </body>
    </html>
""".trimIndent()

/** 页面视图树里的全部正文网页。 */
internal fun webViews(view: View): List<WebView> = buildList {
    if (view is WebView) add(view)
    if (view is ViewGroup) (0 until view.childCount).flatMapTo(this) { webViews(view.getChildAt(it)) }
}

/** 正在展示的正文网页；页面重建的过渡期可能挂着两个，取已挂到窗口上且有尺寸的那个。 */
internal fun displayedWebPage(pages: List<WebView>): WebView? = pages.firstOrNull { it.isAttachedToWindow && it.width > 0 && it.height > 0 } ?: pages.firstOrNull()

internal fun findWebView(view: View): WebView? = displayedWebPage(webViews(view))

/** 读取当前阅读页网页的可见文字，用来确认离线正文里到底是哪份内容。 */
internal fun ActivityScenario<MainActivity>.webViewText(): String {
    val finished = CountDownLatch(1)
    var result = ""
    withActivity(15000, "读取网页文字") { activity ->
        val page = checkNotNull(findWebView(activity.window.decorView)) { "阅读页里没有网页" }
        page.evaluateJavascript("document.body.innerText") { value ->
            result = if (value == null) "" else JSONTokener(value).nextValue() as? String ?: value
            finished.countDown()
        }
    }
    assertTrue("读取网页文字超时", finished.await(10, TimeUnit.SECONDS))
    return result
}
