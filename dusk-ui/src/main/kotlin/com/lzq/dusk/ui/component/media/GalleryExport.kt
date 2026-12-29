/**
 * @projectName com.lzq.dusk.ui.component.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 16:39
 * @version 2.8.0
 * @description: 画廊保存与分享
 *
 * 仅导出加载后的完整位图，避免分享原始地址和认证信息。写入失败时回收本次未完成的输出。
 */
package com.lzq.dusk.ui.component.media

import androidx.annotation.UiThread
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.lzq.dusk.core.share.DuskShare
import com.lzq.dusk.ui.R
import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 同一页写入期间禁用两个操作，离开页面后不再拉起系统选择器。 */
@UiThread
@Composable
internal fun GalleryExport(bitmap: Bitmap) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember(bitmap) { mutableStateOf(false) }
    val shareLabel = stringResource(R.string.dusk_ui_gallery_share)
    fun export(share: Boolean) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                if (share) {
                    val intent = withContext(Dispatchers.IO) { galleryShareIntent(context, bitmap, shareLabel) }
                    context.startActivity(intent)
                } else {
                    val message = withContext(Dispatchers.IO) { saveGalleryImage(context, bitmap) }
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                val error = if (share) R.string.dusk_ui_gallery_share_failed else R.string.dusk_ui_gallery_save_failed
                Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
            } finally {
                busy = false
            }
        }
    }
    GalleryButton(stringResource(R.string.dusk_ui_gallery_save), enabled = !busy) { export(false) }
    GalleryButton(shareLabel, enabled = !busy) { export(true) }
}

/** 共享目录仅存放本次导出副本，读取权限由主库的分享选择器授予。 */
internal fun galleryShareIntent(context: Context, bitmap: Bitmap, title: String): Intent {
    val file = bitmap.writeCopy(DuskShare.cacheDirectory(context))
    return DuskShare.intent(context, listOf(file), "image/png", title)
}

/** 系统支持分区存储时先写待发布项，旧版写应用专属目录，无需申请存储权限。 */
internal fun saveGalleryImage(context: Context, bitmap: Bitmap): Int {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        bitmap.writeCopy(checkNotNull(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)))
        return R.string.dusk_ui_gallery_private_saved
    }
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "Dusk-${System.currentTimeMillis()}.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Dusk")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
    try {
        checkNotNull(resolver.openOutputStream(uri)).use { bitmap.writePng(it) }
        val publish = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
        check(resolver.update(uri, publish, null, null) == 1)
    } catch (failure: Exception) {
        resolver.delete(uri, null, null)
        throw failure
    }
    return R.string.dusk_ui_gallery_saved
}

private fun Bitmap.writeCopy(directory: File): File {
    check(directory.isDirectory || directory.mkdirs())
    val file = File.createTempFile("Dusk-", ".png", directory)
    try {
        file.outputStream().use { writePng(it) }
        return file
    } catch (failure: Exception) {
        file.delete()
        throw failure
    }
}

private fun Bitmap.writePng(output: OutputStream) {
    check(compress(Bitmap.CompressFormat.PNG, 100, output))
}
