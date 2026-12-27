/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 平台能力与导航参数编解码
 *
 * 2.0 删除了 1.x 的全局工具类，示例只保留自己真正需要的少量平台调用；
 * 导航参数改用 kotlinx.serialization + URL 安全 Base64，避免路由里出现脚本化 JSON。
 */
package com.example.duskmvx.wanandroid

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.duskmvx.wanandroid.core.WanJson
import java.util.Base64

/** 复制纯文本到系统剪贴板。 */
fun copyText(context: Context, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText("暮光阅读", text))
}

/** 构造系统分享纯文本的意图。 */
fun shareTextIntent(text: String): Intent = Intent.createChooser(
    Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    },
    "分享文章",
)

/** 清理应用内部缓存目录，返回是否全部删除成功。 */
fun cleanInternalCache(context: Context): Boolean {
    val cache = context.cacheDir
    return cache.listFiles()?.all { file -> file.deleteRecursively() || !file.exists() } ?: true
}

/** 当前应用版本名。 */
fun appVersionName(): String = BuildConfig.VERSION_NAME

/** 当前设备厂商与型号，只读取公开字段。 */
fun deviceLabel(): String = Build.MANUFACTURER + " " + Build.MODEL

/** 导航参数编解码：URL 安全 Base64 承载 kotlinx.serialization 文本。 */
object WanRoutes {
    /** 编码二级列表路由。 */
    fun encodeFeed(destination: FeedDestination): String = encode(WanJson.encodeToString(FeedDestination.serializer(), destination))

    /** 解码二级列表路由，非法值返回空。 */
    fun decodeFeed(value: String?): FeedDestination? = decode(value) { WanJson.decodeFromString(FeedDestination.serializer(), it) }

    private const val READER_PREFIX = "r2."

    /** 保存单篇阅读引用，忽略仅用于界面展示的相邻文章。 */
    fun encodeReader(destination: ReaderDestination): String = encodeReference(ReaderReference(destination.article, null))

    /** 解码阅读器路由，非法值返回空。 */
    fun decodeReader(value: String?): ReaderDestination? = if (value?.startsWith(READER_PREFIX) == true) {
        decodeReference(value)?.fallback()?.let { ReaderDestination(it) }
    } else {
        decode(value) { WanJson.decodeFromString(ReaderDestination.serializer(), it) }
    }

    internal fun encodeReference(reference: ReaderReference): String =
        READER_PREFIX + encode(WanJson.encodeToString(ReaderReference.serializer(), reference))

    internal fun decodeReference(value: String): ReaderReference? = if (value.startsWith(READER_PREFIX)) {
        decode(value.removePrefix(READER_PREFIX)) { WanJson.decodeFromString(ReaderReference.serializer(), it) }
    } else null

    private fun encode(raw: String): String = Base64.getUrlEncoder().withoutPadding().encodeToString(raw.toByteArray(Charsets.UTF_8))

    private fun <T> decode(value: String?, parser: (String) -> T): T? = value
        ?.let { runCatching { String(Base64.getUrlDecoder().decode(it), Charsets.UTF_8) }.getOrNull() }
        ?.let { runCatching { parser(it) }.getOrNull() }
}
