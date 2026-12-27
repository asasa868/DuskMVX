/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 09:43
 * @version 2.11.3
 * @description: 限制正文读取并保留明确的失败原因
 *
 * 在转换成字符串前检查响应字节，并为自定义正文来源校验统一的存储编码体积。
 */
package com.example.duskmvx.wanandroid.core

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import okhttp3.ResponseBody
import okio.ByteString.Companion.decodeHex
import okio.utf8Size

internal const val WAN_ARTICLE_MAX_BYTES = 1024 * 1024
internal const val WAN_ARTICLE_TOO_LARGE_CODE = -18_001

private fun articleTooLarge() = WanFailure.Business(WAN_ARTICLE_TOO_LARGE_CODE, "正文超过离线阅读大小上限")

internal fun String.validateArticleHtml(): String {
    if (length > WAN_ARTICLE_MAX_BYTES || utf8Size() > WAN_ARTICLE_MAX_BYTES) throw articleTooLarge()
    if (isBlank()) throw WanFailure.Parse
    return this
}

internal class BoundedArticleContentSource(private val delegate: ArticleContentSource) : ArticleContentSource {
    override suspend fun fetch(url: String): String = delegate.fetch(url).validateArticleHtml()
}

internal fun ResponseBody.readBoundedArticle(): String {
    if (contentLength() > WAN_ARTICLE_MAX_BYTES) throw articleTooLarge()
    val source = source()
    // 多读一个字节来区别恰好到达上限与仍有后续，透明解压后的流同样受限。
    if (source.request(WAN_ARTICLE_MAX_BYTES + 1L)) throw articleTooLarge()
    val bytes = source.readByteArray(source.buffer.size)
    val bom = articleByteOrderMarks.firstOrNull { (prefix, _) -> prefix.rangeEquals(0, bytes, 0, prefix.size) }
    val offset = bom?.first?.size ?: 0
    val charset = bom?.second ?: contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
    val html = try {
        charset.newDecoder().decode(ByteBuffer.wrap(bytes, offset, bytes.size - offset)).toString()
    } catch (_: CharacterCodingException) {
        throw WanFailure.Parse
    }
    return html.validateArticleHtml()
}

// 四字节标记在前，避免把同前缀的正文识别成双字节编码。
private val articleByteOrderMarks = listOf(
    "0000feff".decodeHex() to Charsets.UTF_32BE,
    "fffe0000".decodeHex() to Charsets.UTF_32LE,
    "efbbbf".decodeHex() to Charsets.UTF_8,
    "feff".decodeHex() to Charsets.UTF_16BE,
    "fffe".decodeHex() to Charsets.UTF_16LE,
)
