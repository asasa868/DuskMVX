/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 14:46
 * @version 2.11.3
 * @description 校验抓取到的原文是否为可离线阅读的文章
 *
 * 站点会把人机验证页、登录页或错误页以 200 返回，直接存入缓存后离线看到的就是这些页面。
 * 这里依次看落地地址、响应类型和页面结构，判定为不可用时抛出带专用错误码的业务失败，
 * 调用方据此不写入缓存、不覆盖已有有效缓存，也不重试。
 */
package com.example.duskmvx.wanandroid.core

import java.util.concurrent.ConcurrentHashMap
import okhttp3.HttpUrl
import okhttp3.MediaType

/** 原文抓取结果不可用于离线阅读的原因；错误码接在大小上限 -18001 之后。 */
enum class WanArticleProblem(val code: Int, val detail: String) {
    /** 响应不是网页。 */
    NOT_HTML(-18_002, "原文地址返回的不是网页"),

    /** 站点要求先完成人机验证。 */
    VERIFICATION(-18_003, "原文站点要求先完成验证"),

    /** 页面需要登录，或登录表层会排在离线正文之前。 */
    LOGIN(-18_004, "原文页面需要登录后才能阅读"),

    /** 地址已失效或服务出错。 */
    ERROR_PAGE(-18_005, "原文地址返回的是错误页"),

    /** 页面里没有可阅读的文字。 */
    EMPTY(-18_006, "原文地址没有可阅读的正文"),
    ;

    /** 对应的业务失败。 */
    internal fun failure(): WanFailure.Business = WanFailure.Business(code, detail)
}

/** 失败是否因为原文内容不可用；是则返回原因，否则返回空。 */
fun Throwable.articleProblem(): WanArticleProblem? {
    val failure = this as? WanFailure.Business ?: return null
    return WanArticleProblem.entries.firstOrNull { it.code == failure.code }
}

/** 失败是否由同一地址必然复现：大小超限或内容不可用都不值得重试。 */
internal fun Throwable.isDeterministicArticleFailure(): Boolean =
    this is WanFailure.Business && (code == WAN_ARTICLE_TOO_LARGE_CODE || articleProblem() != null)

/** 响应类型明确不是网页时返回原因；缺少类型时交给页面结构判定。 */
internal fun MediaType?.articleProblem(): WanArticleProblem? {
    val mediaType = this ?: return null
    val html = mediaType.type == "text" && mediaType.subtype.startsWith("html") ||
        mediaType.type == "application" && mediaType.subtype.startsWith("xhtml")
    return if (html) null else WanArticleProblem.NOT_HTML
}

/**
 * 重定向后的落地地址是否表明这次抓取要的是验证或登录。
 *
 * 只在看落地地址时使用：文章自己的地址里带这些词并不能说明页面内容，仍按页面结构判定。
 * verify、challenge 这类通用词只在恰好是路径的一段时才算数，文章地址里带着它们并照常跳转不会被误伤。
 */
internal fun redirectProblem(landed: HttpUrl): WanArticleProblem? {
    val segments = landed.pathSegments.map { it.lowercase() }
    val target = landed.encodedPath.lowercase() + "?" + landed.query.orEmpty().lowercase()
    if (segments.any { it in CHALLENGE_SEGMENTS } || CAPTCHA_MARKERS.any { target.contains(it) }) return WanArticleProblem.VERIFICATION
    if (segments.any { LOGIN_SEGMENT.matches(it) }) return WanArticleProblem.LOGIN
    return null
}

/** 页面内容可用时原样返回，否则抛出对应原因的业务失败。 */
internal fun String.validateArticleContent(expectedTitle: String, rule: WanArticleSiteRule? = null): String {
    articleContentProblem(scanArticlePage(this, rule?.bodyId), expectedTitle, rule)?.let { throw it.failure() }
    return this
}

/** 判断抓取到的页面是否为可离线阅读的文章，不可用时返回原因。 */
internal fun articleContentProblem(html: String, expectedTitle: String): WanArticleProblem? =
    articleContentProblem(scanArticlePage(html), expectedTitle)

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
 * 页面结构的判定顺序。
 *
 * 不依赖关键词的可见结构先判定：没有文字、以登录为标题、登录表单排在正文前。
 * 强拦截信号优先于文章元数据，标题和受信正文容器只豁免弱关键词规则。
 */
internal fun articleContentProblem(page: ArticlePageScan, expectedTitle: String, rule: WanArticleSiteRule? = null): WanArticleProblem? {
    val text = page.text
    if (page.hostedChallenge) return WanArticleProblem.VERIFICATION
    if (text.isBlank()) return WanArticleProblem.EMPTY
    if (page.titles.any { LOGIN_TITLE.containsMatchIn(it) }) return WanArticleProblem.LOGIN
    page.passwordOffset?.let { offset ->
        // 登录表单靠外链样式隐藏时，离线没有样式，表单会直接排在正文前。
        if (offset <= LOGIN_FORM_LEADING_CHARS || offset * LOGIN_FORM_LEADING_SHARE <= text.length) return WanArticleProblem.LOGIN
    }
    val interstitial = text.length <= INTERSTITIAL_TEXT_CHARS
    val searchable = page.titles.joinToString("\n") + "\n" + text.take(VERIFICATION_SEARCH_CHARS)
    val evidence = VERIFICATION_COPY.count { it.containsMatchIn(searchable) }
    if (page.challengeMarkup && evidence >= (if (interstitial) 1 else 2)) return WanArticleProblem.VERIFICATION
    if (page.titles.any { BARE_HTTP_ERROR.matches(it.trim()) } && ERROR_TEXT.containsMatchIn(text)) return WanArticleProblem.ERROR_PAGE
    if (page.confirms(expectedTitle) || rule != null && page.siteBody) return null
    if (interstitial && evidence >= 2) return WanArticleProblem.VERIFICATION

    val title = page.title
    if (ERROR_TITLE.any { it.containsMatchIn(title) } && (text.length <= ERROR_TEXT_CHARS || SERVER_SIGNATURE.containsMatchIn(text))) {
        return WanArticleProblem.ERROR_PAGE
    }
    if (text.length <= SHORT_ERROR_TEXT_CHARS && ERROR_TEXT.containsMatchIn(text)) return WanArticleProblem.ERROR_PAGE
    return null
}

/** 页面标题是否就是文章标题：忽略空白、大小写与站点前后缀，转义字符在扫描时已还原。 */
internal fun ArticlePageScan.confirms(expectedTitle: String): Boolean {
    val expected = expectedTitle.compact()
    if (expected.length < MIN_EXPECTED_TITLE_CHARS) return false
    if (titles.any { it.compact().contains(expected) }) return true
    val tokens = TITLE_TOKEN.findAll(expectedTitle).map { it.value.compact() }.distinct().toList()
    return tokens.isNotEmpty() && titles.any { title -> tokens.all { title.compact().contains(it) } }
}

private fun String.compact(): String = filterNot { it.isWhitespace() || it == '\u00A0' }.lowercase()

/** 文章标题里的连续文字片段：英文单词或整段中文，逐个到页面标题里找。 */
private val TITLE_TOKEN = Regex("[\\p{L}\\p{N}]{2,}")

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

/** 验证页常见的路径段。 */
private val CHALLENGE_SEGMENTS = setOf("verify", "verification", "challenge", "captcha")

/** 地址里出现的验证组件标记。 */
private val CAPTCHA_MARKERS = listOf("captcha", "poc_token", "wappoc", "secitpt", "/waf/", "cf_chl")
private val LOGIN_SEGMENT = Regex("(?i)^(login|signin|sign-in|sign_in|log-in|register|reg|signup|sign-up|passport|auth)([._-].*)?$")

/** 以登录或注册为标题的页面：登录词后只允许站点后缀或简短的英文名。 */
private val LOGIN_TITLE = Regex(
    "(?i)^\\s*(?:(?:用户|账号|会员|手机|短信|微信|扫码)?(?:登录|登陆)(?:\\s*[-_|·:：—–]\\s*.*|[\\sA-Za-z0-9]{0,12})" +
        "|(?:注册|sign[ -]?up|register|login|log[ -]?in|sign[ -]?in)\\b.{0,32})$",
)

/** 验证页的提示语；命中数量越多越能确定，单个词不足以定性。 */
private val VERIFICATION_COPY = listOf(
    Regex("完成.{0,6}验证"), Regex("(?:安全|人机|滑块|滑动|行为|访问|身份)验证"), Regex("环境异常"), Regex("去验证|点此验证|立即验证|点击.{0,4}验证"),
    Regex("拖动滑块|滑动滑块|拖动.{0,6}滑块"), Regex("安全检查|浏览器检查"), Regex("访问过于频繁|操作频繁|访问太频繁"),
    Regex("(?i)just a moment"), Regex("(?i)checking (?:your|if) (?:browser|the site)"), Regex("(?i)verif(?:y|ying|ication) (?:you are|that you are) human"),
    Regex("(?i)access denied|attention required"), Regex("(?i)security check|browser check"), Regex("(?i)unusual traffic|suspicious activity|automated (?:queries|access|requests)"),
)

/** 页面标签里出现的验证组件标记。 */
private val CHALLENGE_MARKUP = listOf("captcha", "geetest", "yidun", "cf_chl", "cf-chl", "challenge-platform", "aliyun_waf", "wappoc", "secitptpage", "turnstile")

private val ERROR_TITLE = listOf(
    Regex("^\\s*(?:4\\d\\d|5\\d\\d)\\b"), Regex("(?i)not found|forbidden|internal server error|bad gateway|service unavailable|gateway timeout"),
    Regex("页面不存在|页面未找到|找不到(?:该|此|这个)?页面|出错了|错误页面|服务器(?:内部)?错误|系统异常"),
    Regex("(?i)whitelabel error page|http error|error occurred|request blocked|unavailable for legal reasons"),
)
private val SERVER_SIGNATURE = Regex("(?i)\\b(?:nginx|apache|openresty|tomcat|iis|jetty|cloudflare|whitelabel)\\b")
private val ERROR_TEXT = Regex(
    "^\\s*(?:40[0-9]|5\\d\\d)\\b|页面不存在|页面未找到|找不到(?:该|此|这个)?页面|访问的页面不存在|出错了|系统异常|服务不可用|请求失败|请求出错|接口异常|服务器(?:内部)?错误" +
        "|(?i)not found|forbidden|internal server error|bad gateway|service unavailable|gateway timeout",
)

private val BARE_HTTP_ERROR = Regex("(?i)^[45]\\d\\d(?:[ :]+(?:not found|forbidden|bad gateway|internal server error|service unavailable|gateway timeout))?$")
private val HOSTED_CHALLENGE = Regex("(?i)<span\\s+id=['\"]challenge-error-text['\"]")
private const val MIN_SITE_BODY_CHARS = 80
private val VOID_ELEMENTS = setOf("area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr")
private val HIDDEN_ATTRIBUTE = Regex("(?:^|\\s)hidden(?:[\\s=/>]|$)")
private val HIDDEN_STYLE = Regex("(?i)display\\s*:\\s*none|visibility\\s*:\\s*hidden")

/** 登录表单位于正文前部的判定：绝对位置或相对篇幅任一满足。 */
internal const val LOGIN_FORM_LEADING_CHARS: Int = 300
private const val LOGIN_FORM_LEADING_SHARE: Int = 5

/** 验证页的可见篇幅上限，以及检索提示语时最多查看的字符数。 */
internal const val INTERSTITIAL_TEXT_CHARS: Int = 400
private const val VERIFICATION_SEARCH_CHARS: Int = 20_000

/** 错误页的判定篇幅：带错误标题时的上限，以及没有标题时直接按正文判定的上限。 */
internal const val ERROR_TEXT_CHARS: Int = 600
private const val SHORT_ERROR_TEXT_CHARS: Int = 80

/** 文章标题过短时不用于确认页面身份。 */
private const val MIN_EXPECTED_TITLE_CHARS: Int = 4
