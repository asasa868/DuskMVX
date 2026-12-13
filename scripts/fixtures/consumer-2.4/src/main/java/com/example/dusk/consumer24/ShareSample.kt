/**
 * @projectName com.example.dusk.consumer24
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 2.4 通用文件分享的外部消费示例
 *
 * 只允许分享 `cache/share` 与 `files/share` 两个目录下的文件；`..` 穿越、
 * 目录本身与不存在的文件都会抛出 `IllegalArgumentException`。
 */
package com.example.dusk.consumer24

import android.content.Context
import android.content.Intent
import com.lzq.dusk.core.share.DuskShare
import java.io.File

/** 通用文件分享的消费示例。 */
object ShareSample {
    // region snippet:share.intent
    /** 把文本写入缓存分享目录，再构造带读取授权的系统分享选择器。 */
    fun shareText(context: Context, text: String): Intent {
        val directory = DuskShare.cacheDirectory(context).apply { mkdirs() }
        val file = File(directory, "consumer24-share.txt").apply { writeText(text) }
        return DuskShare.intent(context, files = listOf(file), mimeType = "text/plain", title = "分享示例")
    }
    // endregion

    /** 分享完成后撤销读取授权。 */
    fun revoke(context: Context, file: File) =
        DuskShare.revoke(context, listOf(DuskShare.uri(context, file)))
}
