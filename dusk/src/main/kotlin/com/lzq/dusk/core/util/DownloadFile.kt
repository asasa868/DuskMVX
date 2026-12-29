/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/25 17:02
 * @version 2.11.2
 * @description: 下载文件的隔离写入与发布
 *
 * 每次下载独占同目录暂存文件，写入和校验成功后再替换目标，避免跨实例清理冲突。
 */
package com.lzq.dusk.core.util

import com.lzq.dusk.core.i18n.DuskErrorText
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** 返回本次写入的字节数，避免并发替换后读取到其他请求的长度。 */
internal suspend fun writeDownloadFile(target: File, write: suspend (File) -> Unit): Long {
    val directory = target.absoluteFile.parentFile ?: throw IOException(
        DuskErrorText.resolveKey("dusk_error_download_target_has_no_parent_directory", target),
    )
    if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
        throw IOException(
            DuskErrorText.resolveKey("dusk_error_download_cannot_create_download_directory", directory),
        )
    }
    val part = File.createTempFile("dusk-download-", ".part", directory)
    try {
        write(part)
        val size = part.length()
        currentCoroutineContext().ensureActive()
        try {
            Files.move(part.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        return size
    } catch (error: Throwable) {
        if (part.exists() && !part.delete()) {
            error.addSuppressed(
                IOException(
                    DuskErrorText.resolveKey(
                        "dusk_error_download_cannot_clean_up_temporary_download_file",
                        part,
                    ),
                ),
            )
        }
        throw error
    }
}
