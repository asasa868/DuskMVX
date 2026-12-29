/**
 * @projectName com.lzq.dusk.camera.capture
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 17:16"
 * @version 2.11.5
 * @description CameraX 拍照与录像输出策略
 *
 * API 29 起写入系统 MediaStore，更低版本写入应用专属外部目录并经 FileProvider 暴露；
 * 照片缺少 EXIF 方向时按期望角度补齐。
 */
package com.lzq.dusk.camera.capture

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.MainThread
import androidx.camera.core.ImageCapture
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.MediaStoreOutputOptions
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 拍照与录像的输出选项、低版本文件地址及 EXIF 方向补齐策略。
 *
 * 输出选项构造与地址转换沿用相机引擎的主线程调用路径；EXIF 补齐为挂起入口，
 * 不绑定调用线程，并在内部切到 IO 执行。
 */
internal class DuskCameraCaptureOutput(
    private val context: Context,
) {
    private val contentResolver: ContentResolver = context.contentResolver
    private val fileProviderAuthority: String = context.packageName + FILE_PROVIDER_SUFFIX

    /** 构造拍照输出选项；API 29 起写 MediaStore，更低版本写应用专属目录。 */
    @MainThread
    fun photoOutput(): PhotoOutput {
        val name = "Dusk_" + System.currentTimeMillis() + ".jpg"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Dusk")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val options = ImageCapture.OutputFileOptions.Builder(
                contentResolver,
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                values,
            ).build()
            return PhotoOutput(options, legacyFile = null)
        }
        val file = File(mediaDirectory(Environment.DIRECTORY_PICTURES), name)
        return PhotoOutput(ImageCapture.OutputFileOptions.Builder(file).build(), legacyFile = file)
    }

    /** 构造录像输出选项；API 29 起写 MediaStore，更低版本写应用专属目录。 */
    @MainThread
    fun videoOutput(): VideoOutput {
        val name = "Dusk_" + System.currentTimeMillis() + ".mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Dusk")
            }
            val options = MediaStoreOutputOptions.Builder(contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
                .setContentValues(values)
                .build()
            return VideoOutput.MediaStoreOutput(options)
        }
        val file = File(mediaDirectory(Environment.DIRECTORY_MOVIES), name)
        return VideoOutput.LegacyFileOutput(FileOutputOptions.Builder(file).build(), file)
    }

    /** 把低版本回退文件转换为 FileProvider 内容地址。 */
    @MainThread
    fun uriForFile(file: File): Uri = FileProvider.getUriForFile(context, fileProviderAuthority, file)

    /** 仅在照片缺少 EXIF 方向时补齐，避免对已正确写入的文件重复旋转；挂起入口不绑定调用线程，内部切到 IO。 */
    suspend fun fixMissingOrientation(uri: Uri, expectedDegrees: Int) {
        if (expectedDegrees == 0) return
        withContext(Dispatchers.IO) {
            runCatching {
                contentResolver.openFileDescriptor(uri, "rw")?.use { descriptor ->
                    val exif = ExifInterface(descriptor.fileDescriptor)
                    val current = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)
                    if (current == ExifInterface.ORIENTATION_UNDEFINED) {
                        exif.setAttribute(ExifInterface.TAG_ORIENTATION, DuskExifOrientation.exifValue(expectedDegrees).toString())
                        exif.saveAttributes()
                    }
                }
            }
        }
    }

    /** 应用专属外部目录下的 Dusk 子目录，无存储权限也能写入。 */
    private fun mediaDirectory(kind: String): File {
        val base = context.getExternalFilesDir(kind) ?: File(context.filesDir, kind)
        return File(base, "Dusk").apply { mkdirs() }
    }

    /** 录像输出选项，API 29 前后分别使用 MediaStore 与应用专属文件。 */
    internal sealed interface VideoOutput {
        class MediaStoreOutput(val options: MediaStoreOutputOptions) : VideoOutput
        class LegacyFileOutput(val options: FileOutputOptions, val file: File) : VideoOutput
    }

    /** 拍照输出选项与低版本回退文件。 */
    internal class PhotoOutput(
        val options: ImageCapture.OutputFileOptions,
        val legacyFile: File?,
    )

    private companion object {
        /** FileProvider 授权后缀，与库清单中的 `${applicationId}.dusk.media` 对应。 */
        const val FILE_PROVIDER_SUFFIX: String = ".dusk.media"
    }
}
