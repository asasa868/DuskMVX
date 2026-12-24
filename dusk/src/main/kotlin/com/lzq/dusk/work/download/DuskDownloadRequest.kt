/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:22
 * @version 2.1.0
 * @description: 断点续传下载请求
 *
 * 请求只描述「下载什么、写到哪」，不持有上下文与连接；
 * 参数在构造期完成校验，非法值不会进入 `WorkManager` 队列。
 */
package com.lzq.dusk.work.download

import android.net.Uri

/**
 * 一次断点续传下载请求。
 *
 * 下载先落到应用缓存目录的 `.part` 文件，完成并通过可选 SHA-256 校验后
 * 才复制到 [target]；因此 [target] 不会被写入半截内容。
 *
 * @param url 下载地址，只接受 `http` 与 `https`。
 * @param target 最终写入的 `content://` 地址，由宿主的 `ContentResolver` 打开。
 * @param headers 附加请求头，`Range` 由框架自行管理，宿主不得覆盖。
 * @param expectedSha256 可选的 SHA-256 十六进制摘要，为空表示不校验。
 * @param allowedOverMetered 是否允许在计费网络下下载，false 时要求不计费网络。
 * @param resume 是否允许复用已有 `.part` 文件续传。
 */
data class DuskDownloadRequest(
    val url: String,
    val target: Uri,
    val headers: Map<String, String> = emptyMap(),
    val expectedSha256: String? = null,
    val allowedOverMetered: Boolean = true,
    val resume: Boolean = true,
) {
    init {
        require(url.startsWith("http://") || url.startsWith("https://")) {
            "下载地址必须使用 http 或 https：$url"
        }
        require(url.length <= MAX_URL_LENGTH) { "下载地址过长：${url.length}" }
        require(target.scheme != null) { "目标地址必须带 scheme：$target" }
        // 目标地址会进入 WorkManager 的 Data 载荷（上限 10 KiB），构造期限制长度避免入队时才失败。
        require(target.toString().length <= MAX_TARGET_LENGTH) {
            "目标地址过长：${target.toString().length}"
        }
        require(expectedSha256 == null || SHA256_PATTERN.matches(expectedSha256)) {
            "SHA-256 必须是 64 位十六进制字符串"
        }
        require(headers.size <= MAX_HEADER_COUNT) { "请求头数量不得超过 $MAX_HEADER_COUNT" }
        headers.forEach { (name, value) ->
            require(name.isNotBlank()) { "请求头名称不得为空" }
            require(name.none { it == '\r' || it == '\n' || it == ':' }) { "请求头名称非法：$name" }
            require(value.none { it == '\r' || it == '\n' }) { "请求头取值不得包含换行：$name" }
            require(!name.equals(HEADER_RANGE, ignoreCase = true)) { "Range 请求头由框架管理，不允许宿主覆盖" }
        }
        require(headers.entries.sumOf { it.key.length + it.value.length } <= MAX_HEADER_BYTES) {
            "请求头总长度不得超过 $MAX_HEADER_BYTES 个字符"
        }
    }
}

/** 允许的最大地址长度。 */
private const val MAX_URL_LENGTH = 2_048

/** 允许的最大目标地址长度，与地址上限保持一致并保证入队数据不超过 WorkManager 载荷限制。 */
private const val MAX_TARGET_LENGTH = 2_048

/** 允许的最大请求头数量。 */
private const val MAX_HEADER_COUNT = 32

/** 请求头总长度上限，与 `Data` 的载荷上限保持余量。 */
private const val MAX_HEADER_BYTES = 4_096

/** 由框架独占的续传请求头。 */
private const val HEADER_RANGE = "Range"

/** SHA-256 十六进制格式。 */
private val SHA256_PATTERN = Regex("^[0-9a-fA-F]{64}$")
