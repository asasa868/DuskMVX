/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 19:50
 * @version 2.0.0
 * @description: 分区存储 Uri 读取与拷贝辅助
 *
 * 全程通过 `ContentResolver` 与 `Uri` 访问文件，绝不拼接外置存储裸路径，
 * 因此天然适配 Android 10 起的分区存储与 Android 13 起的细粒度媒体权限。
 */
package com.lzq.dusk.core.system

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.WorkerThread
import com.lzq.dusk.core.i18n.DuskErrorText
import java.io.OutputStream

/** 以 `Uri` 为唯一入口的存储辅助工具。 */
@WorkerThread
object ScopedStorageUriHelper {
    /** 查询文件显示名，缺失时返回空值。 */
    fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? =
        queryColumn(resolver, uri, OpenableColumns.DISPLAY_NAME)?.toString()

    /** 查询文件字节大小，缺失或非法时返回空值。 */
    fun querySize(resolver: ContentResolver, uri: Uri): Long? =
        queryColumn(resolver, uri, OpenableColumns.SIZE)?.let { if (it is Long) it else it.toString().toLongOrNull() }

    /** 查询 MIME 类型，缺失时返回空值。 */
    fun queryMimeType(resolver: ContentResolver, uri: Uri): String? = resolver.getType(uri)

    /**
     * 流式拷贝到调用方提供的输出流。
     *
     * 只 flush 不 close，输出流的生命周期由调用方负责；返回实际拷贝的字节数。
     */
    fun copyTo(resolver: ContentResolver, source: Uri, output: OutputStream): Long {
        val input = resolver.openInputStream(source) ?: throw IllegalStateException(
            DuskErrorText.resolveKey("dusk_error_scoped_storage_input_open_failed", source),
        )
        return input.use { stream ->
            val copied = stream.copyTo(output, DEFAULT_BUFFER)
            output.flush()
            copied
        }
    }

    /**
     * 流式拷贝到另一个可写 `Uri`。
     *
     * 目标流由本方法负责关闭；返回实际拷贝的字节数。
     */
    fun copyTo(resolver: ContentResolver, source: Uri, target: Uri): Long {
        val output = resolver.openOutputStream(target, "w") ?: throw IllegalStateException(
            DuskErrorText.resolveKey("dusk_error_scoped_storage_output_open_failed", target),
        )
        return output.use { copyTo(resolver, source, it) }
    }

    private fun queryColumn(resolver: ContentResolver, uri: Uri, column: String): Any? {
        val projection = arrayOf(column)
        resolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return null
            val index = cursor.getColumnIndex(column)
            if (index < 0 || cursor.isNull(index)) return null
            return when (cursor.getType(index)) {
                android.database.Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(index)
                android.database.Cursor.FIELD_TYPE_STRING -> cursor.getString(index)
                else -> null
            }
        }
        return null
    }

    private const val DEFAULT_BUFFER = 8 * 1024
}
