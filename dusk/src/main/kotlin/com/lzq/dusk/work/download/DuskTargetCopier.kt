/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 11:35
 * @version 2.11.0
 * @description: 下载结果写目标地址的原子替换与失败清理实现
 *
 * 文件目标先写同目录临时文件再原子替换，失败时原目标保持不变；
 * `content://` 目标受 Provider 能力限制无法原子替换，失败时把已写入的字节截断清空。
 * 目标对象本身始终保留：重试或宿主重新入队时同一个地址必须还能继续使用。
 */
package com.lzq.dusk.work.download

import android.content.ContentResolver
import android.net.Uri
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.work.runtime.DuskWorkException
import com.lzq.dusk.work.runtime.TAG_LOG
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** 把已完成的下载文件写入宿主目标。 */
internal object DuskTargetCopier {
    /**
     * 把 [source] 复制到 [target]。
     *
     * @param resolver 内容解析器，用于 `content://` 等非文件目标。
     * @throws DuskWorkException `content://` 目标无法打开，或文件目标无法替换时抛出。
     */
    fun copy(source: File, target: Uri, resolver: ContentResolver) {
        val path = target.path
        if (target.scheme == "file" && !path.isNullOrEmpty()) {
            copyToFileTarget(source, File(path))
            return
        }
        copyWithRollback(
            source = source,
            targetName = target.toString(),
            open = { mode -> resolver.openOutputStream(target, mode) },
        )
    }

    /**
     * 文件目标原子替换：先写同目录临时文件，完成后再移动覆盖目标。
     *
     * 复制或移动失败时删除临时文件，原有目标内容保持不变，不会留下半截输出。
     */
    internal fun copyToFileTarget(source: File, target: File) {
        val temp = File(target.parentFile ?: File("."), ".${target.name}.${System.nanoTime()}.tmp")
        try {
            source.inputStream().use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            }
            moveAtomically(temp, target)
        } catch (error: Throwable) {
            if (temp.exists() && !temp.delete()) {
                DuskLog.w(TAG_LOG, "清理下载目标临时文件失败：${temp.name}")
            }
            throw error
        }
    }

    /**
     * 复制到只能按输出流写入的目标；写入失败时清空已写入的字节。
     *
     * 供 `content://` 目标与测试注入的目标复用。只清内容不删目标：删除会让重试或
     * 重新入队时同一个地址无法打开，把一次瞬时失败变成永久失败。
     */
    internal fun copyWithRollback(
        source: File,
        targetName: String,
        open: (mode: String) -> OutputStream?,
    ) {
        val sink = open(WRITE_MODE) ?: throw DuskWorkException.fromKey(
            DuskErrorKey("dusk_error_work_download_cannot_open_target_uri"),
            targetName,
        )
        try {
            sink.use { output ->
                source.inputStream().use { input -> input.copyTo(output) }
            }
        } catch (error: Throwable) {
            clearWrittenBytes(targetName, open, error)
            throw error
        }
    }

    /** 把临时文件移动覆盖到目标；同目录优先原子移动，文件系统不支持时退化为普通替换。 */
    private fun moveAtomically(source: File, target: File) {
        try {
            try {
                Files.move(
                    source.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (error: IOException) {
            throw DuskWorkException.fromKey(
                DuskErrorKey("dusk_error_work_download_failed_write_target_uri"),
                target,
                cause = error,
            )
        }
    }

    /**
     * 写入失败后把目标截断为空。
     *
     * 优先用保证截断的 `wt`；个别 Provider 不识别该模式时退回普通写模式。
     * 清理失败不覆盖原始异常，只记录日志。
     */
    private fun clearWrittenBytes(targetName: String, open: (mode: String) -> OutputStream?, cause: Throwable) {
        val stream = runCatching { open(TRUNCATE_MODE) }
            .getOrElse { runCatching { open(WRITE_MODE) }.getOrNull() }
        val cleared = stream != null && runCatching { stream.use { } }.isSuccess
        if (!cleared) {
            DuskLog.w(TAG_LOG, "目标写入失败后无法清空半截内容：$targetName", cause)
        }
    }

    /** 目标写入模式：覆盖写。 */
    private const val WRITE_MODE: String = "w"

    /** 目标清空模式：覆盖写并截断。 */
    private const val TRUNCATE_MODE: String = "wt"
}
