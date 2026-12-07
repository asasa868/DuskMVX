package com.example.duskmvx.migration

import android.app.Application
import android.content.ContentValues
import android.os.Build
import android.os.Debug
import android.os.Process
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** 媒体下载区中的堆证据不随测试安装包清理丢失，不增加存储权限。 */
fun exportHeap(application: Application, name: String) {
    val file = File(application.filesDir, "$name.hprof")
    Debug.dumpHprofData(file.absolutePath)
    check(file.length() > 0) { "堆导出为空" }
    if (Build.VERSION.SDK_INT >= 29) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "dusk-compose140-$name-${Build.VERSION.SDK_INT}-${Process.myPid()}.hprof")
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/dusk-compose140")
            put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
        }
        val uri = checkNotNull(application.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values))
        checkNotNull(application.contentResolver.openOutputStream(uri)).use { output -> file.inputStream().use { it.copyTo(output) } }
    } else {
        // 旧系统借用测试壳复制证据；应用卸载后仍保留，不给生产包增加存储权限。
        val destination = "/sdcard/Download/dusk-compose140/dusk-compose140-$name-${Build.VERSION.SDK_INT}-${Process.myPid()}.hprof"
        // executeShellCommand 不解释带引号的参数，交给独立脚本处理重定向。
        val script = File(checkNotNull(application.getExternalFilesDir(null)), "export-heap.sh")
        // 管道的写入端保留测试壳身份，避免 run-as 的安全域直接写共享存储。
        script.writeText("set -e\nmkdir -p /sdcard/Download/dusk-compose140\nrun-as ${application.packageName} cat files/$name.hprof | cat > $destination\ntest -s $destination\necho COPIED\n")
        val command = "sh ${script.absolutePath}"
        val descriptor = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        val result = ParcelFileDescriptor.AutoCloseInputStream(descriptor).bufferedReader().use { it.readText() }
        check(result.trim() == "COPIED") { "堆证据复制失败：$result" }
    }
}
