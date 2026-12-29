/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 通用文件分享入口
 *
 * 把应用内部文件以 `content://` 交给系统分享面板。所有路径先归一化再做白名单前缀校验，
 * 只允许 `cache/share` 与 `files/share` 两个目录，防止 `..` 穿越把私有文件暴露给外部应用。
 */
package com.lzq.dusk.core.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.AnyThread
import androidx.core.content.FileProvider
import com.lzq.dusk.core.i18n.DuskErrorText
import java.io.File
import java.io.IOException

/**
 * 通用文件分享入口，配合库清单中的 `DuskShareFileProvider` 使用。
 *
 * 宿主把要分享的内容写入 [cacheDirectory] 或 [filesDirectory]，再用 [uri] / [intent] 交给系统。
 * 目录之外的任何路径（包括经 `..` 穿越到该目录之外的路径、目录本身、不存在的文件）都会抛出
 * [IllegalArgumentException]，避免误把应用私有文件暴露出去。
 */
@AnyThread
object DuskShare {
    /** authority 后缀，前缀为宿主 applicationId。 */
    private const val AUTHORITY_SUFFIX = ".dusk.share"

    /** 分享目录名，必须与 `res/xml/dusk_share_paths.xml` 保持一致。 */
    private const val SHARE_DIRECTORY = "share"

    /** 未指定 MIME 类型时的兜底值。 */
    private const val DEFAULT_MIME_TYPE = "*/*"

    /**
     * 返回默认缓存分享目录：`context.cacheDir/share`。
     *
     * 该目录与库清单中的 FileProvider `cache-path` 一一对应，系统可能在空间不足时清理其内容。
     */
    fun cacheDirectory(context: Context): File = File(context.cacheDir, SHARE_DIRECTORY)

    /**
     * 返回默认私有文件分享目录：`context.filesDir/share`。
     *
     * 该目录与库清单中的 FileProvider `files-path` 一一对应，适合需要跨进程存活的分享内容。
     */
    fun filesDirectory(context: Context): File = File(context.filesDir, SHARE_DIRECTORY)

    /**
     * 为分享文件生成 `content://` Uri。
     *
     * @throws IllegalArgumentException 文件不存在、不是普通文件，或位于两个分享目录之外。
     */
    fun uri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, authority(context), requireSharedFile(context, file))

    /**
     * 构造系统分享 Intent。
     *
     * 单文件使用 [Intent.ACTION_SEND]，多文件使用 [Intent.ACTION_SEND_MULTIPLE]；
     * 全部 Uri 通过 ClipData 暴露，并附带 [Intent.FLAG_GRANT_READ_URI_PERMISSION] 读取授权。
     * 返回的是带标题的选择器 Intent，真正的分享目标可通过 [Intent.EXTRA_INTENT] 读取。
     *
     * @param files 待分享文件，至少一个，且必须位于两个分享目录内。
     * @param mimeType 分享内容的 MIME 类型，空白时按通配类型处理。
     * @param title 分享面板标题，空白时使用默认标题。
     * @throws IllegalArgumentException 文件列表为空，或任一文件不满足 [uri] 的路径约束。
     */
    fun intent(
        context: Context,
        files: List<File>,
        mimeType: String,
        title: String? = null,
    ): Intent {
        require(files.isNotEmpty()) {
            DuskErrorText.resolveKey(context, "dusk_error_share_files_required")
        }
        val uris = files.map { uri(context, it) }
        val type = mimeType.trim().ifEmpty { DEFAULT_MIME_TYPE }
        val send = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
            this.type = type
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (uris.size == 1) {
                putExtra(Intent.EXTRA_STREAM, uris.first())
            } else {
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            }
        }
        // 显式构造 ClipData，避免依赖 ContentResolver 查询 MIME 类型；createChooser 会把
        // ClipData 与读取授权一并迁移到选择器上，接收方因此能读到每一项。
        val clip = ClipData(
            DuskErrorText.resolveKey(context, "dusk_text_share_dusk_shared_file"),
            arrayOf(type),
            ClipData.Item(uris.first()),
        )
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        send.clipData = clip
        return Intent.createChooser(
            send,
            title?.trim()?.takeIf { it.isNotEmpty() }
                ?: DuskErrorText.resolveKey(context, "dusk_text_share_file"),
        )
    }

    /**
     * 撤销此前授予的读取权限。
     *
     * 分享完成后调用可尽快收回访问权；已经交给接收方的授权也会在接收方进程结束时自动失效。
     */
    fun revoke(context: Context, uris: List<Uri>) {
        uris.forEach { uri -> context.revokeUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    /** 返回库清单中为本应用生成的 FileProvider authority。 */
    internal fun authority(context: Context): String = context.packageName + AUTHORITY_SUFFIX

    /**
     * 把路径归一化后校验是否落在分享白名单内。
     *
     * 先取 canonical path 再比较前缀，`..` 与符号链接都会在比较前被解析掉；
     * 前缀补上分隔符，避免 `share-evil` 这类同级目录被误判为白名单内。
     */
    private fun requireSharedFile(context: Context, file: File): File {
        val canonical = try {
            file.canonicalFile
        } catch (error: IOException) {
            throw IllegalArgumentException(
                DuskErrorText.resolveKey(context, "dusk_error_share_file_path_invalid", file),
                error,
            )
        }
        require(canonical.isFile) {
            DuskErrorText.resolveKey(context, "dusk_error_share_file_not_found", file)
        }
        val roots = listOf(cacheDirectory(context), filesDirectory(context)).map { root ->
            try {
                root.canonicalFile
            } catch (error: IOException) {
                throw IllegalArgumentException(
                    DuskErrorText.resolveKey(context, "dusk_error_share_directory_path_invalid", root),
                    error,
                )
            }
        }
        require(roots.any { root -> canonical.path.startsWith(root.path + File.separatorChar) }) {
            DuskErrorText.resolveKey(
                context,
                "dusk_error_share_file_outside_directory",
                SHARE_DIRECTORY,
                file,
            )
        }
        return canonical
    }
}
