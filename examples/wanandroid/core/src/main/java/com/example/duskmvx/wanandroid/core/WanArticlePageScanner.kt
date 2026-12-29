/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 16:07"
 * @version 2.11.5
 * @description 单遍扫描文章页面结构
 *
 * 收集标题、可见文本、登录表单位置与验证标记，不构建完整文档树；隐藏元素和脚本识别顺序保持不变。
 */
package com.example.duskmvx.wanandroid.core

import java.util.concurrent.ConcurrentHashMap

/** 页面里可供判定的部分：标题候选、可见文本、第一个外露密码输入框的位置，以及是否带验证组件标记。 */
internal class ArticlePageScan(
    val titles: List<String>,
    val text: String,
    val passwordOffset: Int?,
    val challengeMarkup: Boolean,
    val hostedChallenge: Boolean = false,
    val siteBody: Boolean = false,
) {
    /** 页面声明的标题；没有标题时为空串。 */
    val title: String get() = titles.firstOrNull().orEmpty()
}

/**
 * 单遍扫描 HTML，收集标题、可见文本与登录表单位置。
 *
 * 脚本、样式和不渲染的降级容器里的文字不算可见；只靠 `hidden` 属性或内联样式隐藏的元素视为不外露，
 * 依赖外链样式的隐藏无法得知，按外露处理。标签按出现顺序配对，不构建完整文档树。
 */
internal fun scanArticlePage(html: String, bodyId: String? = null): ArticlePageScan {
    val titles = ArrayList<String>()
    val text = StringBuilder()
    val openTags = ArrayList<String>()
    val hidden = ArrayList<Boolean>()
    var passwordOffset: Int? = null
    var challengeMarkup = false
    var hostedChallenge = false
    var siteBody = false
    var bodyDepth = -1
    var bodyStart = 0
    var pendingSpace = false
    var index = 0
    val length = html.length

    fun append(raw: String) {
        for (character in decodeEntities(raw)) {
            if (character.isWhitespace()) {
                pendingSpace = true
            } else {
                if (pendingSpace && text.isNotEmpty()) text.append(' ')
                text.append(character)
                pendingSpace = false
            }
        }
    }

    /** 返回元素的闭合标签之后的位置；找不到时直到文档末尾。 */
    fun afterClosing(name: String, from: Int): Pair<Int, Int> {
        val close = html.indexOf("</$name", from, ignoreCase = true)
        if (close < 0) return length to length
        val end = html.indexOf('>', close)
        return close to (if (end < 0) length else end + 1)
    }

    while (index < length) {
        val start = html.indexOf('<', index)
        if (start < 0) {
            if (hidden.lastOrNull() != true) append(html.substring(index))
            break
        }
        if (start > index && hidden.lastOrNull() != true) append(html.substring(index, start))
        if (start + 1 >= length) break
        val marker = html[start + 1]
        if (marker == '!') {
            val end = if (html.startsWith("<!--", start)) html.indexOf("-->", start + 4).let { if (it < 0) length else it + 3 } else html.indexOf('>', start + 2).let { if (it < 0) length else it + 1 }
            index = end
            continue
        }
        if (!marker.isLetter() && marker != '/' && marker != '?') {
            append("<")
            index = start + 1
            continue
        }
        val tagEnd = html.indexOf('>', start + 1)
        if (tagEnd < 0) {
            append(html.substring(start))
            break
        }
        val raw = html.substring(start + 1, tagEnd)
        index = tagEnd + 1
        val name = raw.trimStart('/').takeWhile { it.isLetterOrDigit() }.lowercase()
        if (raw.startsWith("/")) {
            val matched = openTags.lastIndexOf(name)
            if (matched >= 0) {
                if (bodyDepth >= matched) {
                    siteBody = siteBody || text.length - bodyStart >= MIN_SITE_BODY_CHARS
                    bodyDepth = -1
                }
                // 没有闭合的内层标签随外层一起出栈，避免它们一直留在栈顶。
                openTags.subList(matched, openTags.size).clear()
                hidden.subList(matched, hidden.size).clear()
            }
            continue
        }
        if (name.isEmpty()) continue
        if (!challengeMarkup && CHALLENGE_MARKUP.any { raw.contains(it, ignoreCase = true) }) challengeMarkup = true
        when (name) {
            "noscript" -> {
                val (close, next) = afterClosing(name, index)
                if (!hostedChallenge && HOSTED_CHALLENGE.containsMatchIn(html.substring(index, close))) hostedChallenge = true
                index = next
                continue
            }
            "script", "style", "textarea", "template", "iframe", "svg", "object", "embed", "canvas", "noembed", "noframes" -> {
                if (name !in VOID_ELEMENTS) index = afterClosing(name, index).second
                continue
            }
            "title" -> {
                val (close, next) = afterClosing(name, index)
                titles += collapsedTitle(html.substring(index, close))
                index = next
                continue
            }
            "meta" -> {
                val key = raw.attribute("property") ?: raw.attribute("name")
                if (key.equals("og:title", ignoreCase = true) || key.equals("twitter:title", ignoreCase = true)) {
                    raw.attribute("content")?.takeIf { it.isNotBlank() }?.let { titles += collapsedTitle(it) }
                }
            }
            "input" -> {
                if (passwordOffset == null && raw.attribute("type").equals("password", ignoreCase = true) &&
                    hidden.lastOrNull() != true && !raw.hidesContent()
                ) {
                    passwordOffset = text.length
                }
            }
        }
        if (name !in VOID_ELEMENTS && !raw.endsWith("/")) {
            val visible = hidden.lastOrNull() != true && !raw.hidesContent()
            if (bodyId != null && bodyDepth < 0 && visible && raw.attribute("id") == bodyId) {
                bodyDepth = openTags.size
                bodyStart = text.length
            }
            openTags += name
            hidden += !visible
        }
    }
    return ArticlePageScan(titles, text.toString(), passwordOffset, challengeMarkup, hostedChallenge, siteBody)
}

private val WHITESPACE = Regex("\\s+")

private fun collapsedTitle(raw: String): String = decodeEntities(raw.split(WHITESPACE).filter { it.isNotEmpty() }.joinToString(" "))

private val attributePatterns = ConcurrentHashMap<String, Regex>()

/** 读取标签上的属性值；每个属性名只编译一次表达式，页面标签很多时不重复编译。 */
private fun String.attribute(name: String): String? =
    attributePatterns.getOrPut(name) { Regex("(?is)(?:^|[\\s/])$name\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'>]+))") }
        .find(this)?.let { match -> match.groups.drop(1).firstOrNull { it != null }?.value }

/** 元素自身是否被 `hidden` 属性或内联样式隐藏。 */
private fun String.hidesContent(): Boolean =
    contains("hidden", ignoreCase = true) && HIDDEN_ATTRIBUTE.containsMatchIn(this) ||
        contains("style", ignoreCase = true) && attribute("style")?.let { HIDDEN_STYLE.containsMatchIn(it) } == true

private val ENTITY = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z][a-zA-Z0-9]*);")

/** 还原常见的字符转义；空格与不换行空格都按空白处理，未知转义保持原样。 */
private fun decodeEntities(raw: String): String {
    if (raw.indexOf('&') < 0) return raw
    return ENTITY.replace(raw) { match ->
        when (val body = match.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            "nbsp" -> " "
            else -> {
                val digits = body.removePrefix("#")
                val value = if (digits.startsWith("x", ignoreCase = true)) digits.substring(1).toIntOrNull(16) else digits.toIntOrNull(10)
                when {
                    value == null || !Character.isValidCodePoint(value) || value in 0xD800..0xDFFF -> match.value
                    value == 0xA0 -> " "
                    else -> String(Character.toChars(value))
                }
            }
        }
    }
}

/** 页面标签里出现的验证组件标记。 */
private val CHALLENGE_MARKUP = listOf("captcha", "geetest", "yidun", "cf_chl", "cf-chl", "challenge-platform", "aliyun_waf", "wappoc", "secitptpage", "turnstile")

private val HOSTED_CHALLENGE = Regex("(?i)<span\\s+id=['\"]challenge-error-text['\"]")
private const val MIN_SITE_BODY_CHARS = 80
private val VOID_ELEMENTS = setOf("area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr")
private val HIDDEN_ATTRIBUTE = Regex("(?:^|\\s)hidden(?:[\\s=/>]|$)")
private val HIDDEN_STYLE = Regex("(?i)display\\s*:\\s*none|visibility\\s*:\\s*hidden")
