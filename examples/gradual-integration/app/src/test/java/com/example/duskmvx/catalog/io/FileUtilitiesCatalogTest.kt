package com.example.duskmvx.catalog.io

import android.app.Application
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.DhcpInfo
import android.net.NetworkInfo
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Environment
import android.os.Looper
import android.os.Process
import android.telephony.TelephonyManager
import android.util.Log
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.file.*
import com.lzq.dawn.util.execution.thread.*
import com.lzq.dawn.util.execution.shell.*
import com.lzq.dawn.util.execution.process.ProcessUtils
import com.lzq.dawn.util.log.*
import com.lzq.dawn.util.network.*
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileFilter
import java.time.Duration
import java.util.UUID
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import org.junit.Before
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowNetworkInfo

/**
 * @projectName DuskMVX
 * @version 公开依赖零点零三十二
 * @description 在独立消费者中验证公开工具行为，不访问用户数据。
 */
class FileUtilitiesCatalogTest : IoCatalogTestBase() {
    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFileByPathOverload1() {
        val target = fixture("sample.txt", "abc")

        assertEquals(target, FileUtils.getFileByPath(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun isFileExistsOverload2() {
        val target = fixture("sample.txt", "abc")

        assertTrue(FileUtils.isFileExists(target))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun isFileExistsOverload3() {
        val target = fixture("sample.txt", "abc")

        assertTrue(FileUtils.isFileExists(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun renameOverload4() {
        val target = fixture("sample.txt", "abc")
        assertTrue(FileUtils.rename(target.absolutePath, "renamed.txt"))

        assertEquals("abc", File(root, "renamed.txt").readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun renameOverload5() {
        val target = fixture("sample.txt", "abc")
        assertTrue(FileUtils.rename(target, "renamed.txt"))

        assertEquals("abc", File(root, "renamed.txt").readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun isDirOverload6() {
        val target = root

        assertTrue(FileUtils.isDir(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun isDirOverload7() {
        val target = root

        assertTrue(FileUtils.isDir(target))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun isFileOverload8() {
        val target = fixture("sample.txt", "abc")

        assertTrue(FileUtils.isFile(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun isFileOverload9() {
        val target = fixture("sample.txt", "abc")

        assertTrue(FileUtils.isFile(target))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun createOrExistsDirOverload10() {
        val target = File(root, "new-entry")
        assertTrue(FileUtils.createOrExistsDir(target.absolutePath))

        assertTrue(target.isDirectory)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun createOrExistsDirOverload11() {
        val target = File(root, "new-entry")
        assertTrue(FileUtils.createOrExistsDir(target))

        assertTrue(target.isDirectory)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun createOrExistsFileOverload12() {
        val target = File(root, "new-entry")
        assertTrue(FileUtils.createOrExistsFile(target.absolutePath))

        assertTrue(target.isFile)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun createOrExistsFileOverload13() {
        val target = File(root, "new-entry")
        assertTrue(FileUtils.createOrExistsFile(target))

        assertTrue(target.isFile)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun createFileByDeleteOldFileOverload14() {
        val target = File(root, "new-entry")
        assertTrue(FileUtils.createFileByDeleteOldFile(target.absolutePath))

        assertTrue(target.isFile)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun createFileByDeleteOldFileOverload15() {
        val target = File(root, "new-entry")
        assertTrue(FileUtils.createFileByDeleteOldFile(target))

        assertTrue(target.isFile)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun copyOverload16() {
        val target = fixture("sample.txt", "abc")
        val destination = File(root, "copy.txt")
        assertTrue(FileUtils.copy(target.absolutePath, destination.absolutePath))
        assertEquals("abc", target.readText())

        assertEquals("abc", destination.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun copyOverload17() {
        val target = fixture("sample.txt", "abc")
        val destination = File(root, "copy.txt")
        assertTrue(FileUtils.copy(target.absolutePath, destination.absolutePath, null))
        assertEquals("abc", target.readText())

        assertEquals("abc", destination.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun copyOverload18() {
        val target = fixture("sample.txt", "abc")
        val destination = File(root, "copy.txt")
        assertTrue(FileUtils.copy(target, destination, null))
        assertEquals("abc", target.readText())

        assertEquals("abc", destination.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun moveOverload19() {
        val target = fixture("sample.txt", "abc")
        val destination = File(root, "missing/destination")

        assertFalse(FileUtils.move(null as String?, destination.absolutePath))
        assertFalse(destination.exists())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun moveOverload20() {
        val target = fixture("sample.txt", "abc")
        val destination = File(root, "missing/destination")

        assertFalse(FileUtils.move(null as String?, destination.absolutePath, null))
        assertFalse(destination.exists())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun moveOverload21() {
        val target = fixture("sample.txt", "abc")
        val destination = File(root, "missing/destination")

        assertFalse(FileUtils.move(null as File?, destination, null))
        assertFalse(destination.exists())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun moveDirOverload22() {
        val target = fixture("sample.txt", "abc")
        val destination = File(root, "missing/destination")

        assertFalse(FileUtils.moveDir(null as File?, destination, null))
        assertFalse(destination.exists())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun moveFileOverload23() {
        val target = fixture("sample.txt", "abc")
        val destination = File(root, "missing/destination")

        assertFalse(FileUtils.moveFile(null as File?, destination, null))
        assertFalse(destination.exists())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun deleteOverload24() {
        val target = fixture("sample.txt", "abc")
        val before = target.readText()

        assertFalse(FileUtils.delete(null as String?))
        assertEquals(before, target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun deleteOverload25() {
        val target = fixture("sample.txt", "abc")
        val before = target.readText()

        assertFalse(FileUtils.delete(null as File?))
        assertEquals(before, target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun deleteAllInDirOverload26() {
        val target = fixture("sample.txt", "abc")
        val before = target.readText()

        assertTrue(FileUtils.deleteAllInDir(File(root, "missing").absolutePath))
        assertEquals(before, target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun deleteAllInDirOverload27() {
        val target = fixture("sample.txt", "abc")
        val before = target.readText()

        assertTrue(FileUtils.deleteAllInDir(File(root, "missing")))
        assertEquals(before, target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun deleteFilesInDirOverload28() {
        val target = fixture("sample.txt", "abc")
        val before = target.readText()

        assertTrue(FileUtils.deleteFilesInDir(File(root, "missing").absolutePath))
        assertEquals(before, target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun deleteFilesInDirOverload29() {
        val target = fixture("sample.txt", "abc")
        val before = target.readText()

        assertTrue(FileUtils.deleteFilesInDir(File(root, "missing")))
        assertEquals(before, target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun deleteFilesInDirWithFilterOverload30() {
        val target = fixture("sample.txt", "abc")
        val before = target.readText()

        assertTrue(FileUtils.deleteFilesInDirWithFilter(File(root, "missing").absolutePath, FileFilter { false }))
        assertEquals(before, target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun deleteFilesInDirWithFilterOverload31() {
        val target = fixture("sample.txt", "abc")
        val before = target.readText()

        assertTrue(FileUtils.deleteFilesInDirWithFilter(File(root, "missing"), FileFilter { false }))
        assertEquals(before, target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun listFilesInDirOverload32() {
        val target = root
        fixture("a.txt", "A")
        fixture("b.bin", "B")
        val nested = File(root, "nested").apply { mkdirs() }
        File(nested, "c.txt").writeText("C")

        assertEquals(listOf("a.txt", "b.bin", "nested"), FileUtils.listFilesInDir(target.absolutePath, compareBy<File?> { it?.name }).map { it?.name }.sortedBy { it })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun listFilesInDirOverload33() {
        val target = root
        fixture("a.txt", "A")
        fixture("b.bin", "B")
        val nested = File(root, "nested").apply { mkdirs() }
        File(nested, "c.txt").writeText("C")

        assertEquals(listOf("a.txt", "b.bin", "nested"), FileUtils.listFilesInDir(target, compareBy<File?> { it?.name }).map { it?.name }.sortedBy { it })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun listFilesInDirOverload34() {
        val target = root
        fixture("a.txt", "A")
        fixture("b.bin", "B")
        val nested = File(root, "nested").apply { mkdirs() }
        File(nested, "c.txt").writeText("C")

        assertEquals(listOf("a.txt", "b.bin", "c.txt", "nested"), FileUtils.listFilesInDir(target.absolutePath, true).map { it?.name }.sortedBy { it })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun listFilesInDirOverload35() {
        val target = root
        fixture("a.txt", "A")
        fixture("b.bin", "B")
        val nested = File(root, "nested").apply { mkdirs() }
        File(nested, "c.txt").writeText("C")

        assertEquals(listOf("a.txt", "b.bin", "c.txt", "nested"), FileUtils.listFilesInDir(target.absolutePath, true, compareBy<File?> { it?.name }).map { it?.name }.sortedBy { it })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun listFilesInDirOverload36() {
        val target = root
        fixture("a.txt", "A")
        fixture("b.bin", "B")
        val nested = File(root, "nested").apply { mkdirs() }
        File(nested, "c.txt").writeText("C")

        assertEquals(listOf("a.txt", "b.bin", "c.txt", "nested"), FileUtils.listFilesInDir(target, true, compareBy<File?> { it?.name }).map { it?.name }.sortedBy { it })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun listFilesInDirWithFilterOverload37() {
        val target = root
        fixture("a.txt", "A")
        fixture("b.bin", "B")
        val nested = File(root, "nested").apply { mkdirs() }
        File(nested, "c.txt").writeText("C")

        assertEquals(listOf("a.txt"), FileUtils.listFilesInDirWithFilter(target.absolutePath, FileFilter { it.extension == "txt" }).map { it?.name }.sortedBy { it })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun listFilesInDirWithFilterOverload38() {
        val target = root
        fixture("a.txt", "A")
        fixture("b.bin", "B")
        val nested = File(root, "nested").apply { mkdirs() }
        File(nested, "c.txt").writeText("C")

        assertEquals(listOf("a.txt"), FileUtils.listFilesInDirWithFilter(target.absolutePath, FileFilter { it.extension == "txt" }, compareBy<File?> { it?.name }).map { it?.name }.sortedBy { it })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun listFilesInDirWithFilterOverload39() {
        val target = root
        fixture("a.txt", "A")
        fixture("b.bin", "B")
        val nested = File(root, "nested").apply { mkdirs() }
        File(nested, "c.txt").writeText("C")

        assertEquals(listOf("a.txt"), FileUtils.listFilesInDirWithFilter(target, FileFilter { it.extension == "txt" }, compareBy<File?> { it?.name }).map { it?.name }.sortedBy { it })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun listFilesInDirWithFilterOverload40() {
        val target = root
        fixture("a.txt", "A")
        fixture("b.bin", "B")
        val nested = File(root, "nested").apply { mkdirs() }
        File(nested, "c.txt").writeText("C")

        assertEquals(listOf("a.txt", "c.txt"), FileUtils.listFilesInDirWithFilter(target.absolutePath, FileFilter { it.extension == "txt" }, true).map { it?.name }.sortedBy { it })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun listFilesInDirWithFilterOverload41() {
        val target = root
        fixture("a.txt", "A")
        fixture("b.bin", "B")
        val nested = File(root, "nested").apply { mkdirs() }
        File(nested, "c.txt").writeText("C")

        assertEquals(listOf("a.txt", "c.txt"), FileUtils.listFilesInDirWithFilter(target.absolutePath, FileFilter { it.extension == "txt" }, true, compareBy<File?> { it?.name }).map { it?.name }.sortedBy { it })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun listFilesInDirWithFilterOverload42() {
        val target = root
        fixture("a.txt", "A")
        fixture("b.bin", "B")
        val nested = File(root, "nested").apply { mkdirs() }
        File(nested, "c.txt").writeText("C")

        assertEquals(listOf("a.txt", "c.txt"), FileUtils.listFilesInDirWithFilter(target, FileFilter { it.extension == "txt" }, true, compareBy<File?> { it?.name }).map { it?.name }.sortedBy { it })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFileLastModifiedOverload43() {
        val target = fixture("sample.txt", "abc")
        assertTrue(target.setLastModified(1700000000000L))

        assertEquals(1700000000000L, FileUtils.getFileLastModified(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFileLastModifiedOverload44() {
        val target = fixture("sample.txt", "abc")
        assertTrue(target.setLastModified(1700000000000L))

        assertEquals(1700000000000L, FileUtils.getFileLastModified(target))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFileCharsetSimpleOverload45() {
        val target = fixture("utf8.txt", "中文")

        assertEquals("UTF-8", FileUtils.getFileCharsetSimple(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFileCharsetSimpleOverload46() {
        val target = fixture("utf8.txt", "中文")

        assertEquals("UTF-8", FileUtils.getFileCharsetSimple(target))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun isUtf8Overload47() {
        val target = fixture("utf8.txt", "中文")

        assertTrue(FileUtils.isUtf8(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun isUtf8Overload48() {
        val target = fixture("utf8.txt", "中文")

        assertTrue(FileUtils.isUtf8(target))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFileLinesOverload49() {
        val target = fixture("sample.txt", "abc")

        assertEquals(1, FileUtils.getFileLines(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFileLinesOverload50() {
        val target = fixture("sample.txt", "abc")

        assertEquals(1, FileUtils.getFileLines(target))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getSizeOverload51() {
        val target = fixture("sample.txt", "abc")

        assertEquals("3.000B", FileUtils.getSize(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getSizeOverload52() {
        val target = fixture("sample.txt", "abc")

        assertEquals("3.000B", FileUtils.getSize(target))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getLengthOverload53() {
        val target = fixture("sample.txt", "abc")

        assertEquals(3L, FileUtils.getLength(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getLengthOverload54() {
        val target = fixture("sample.txt", "abc")

        assertEquals(3L, FileUtils.getLength(target))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFileLengthOverload55() {
        val target = fixture("sample.txt", "abc")

        assertEquals(3L, FileUtils.getFileLength(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFileMD5ToStringOverload56() {
        val target = fixture("sample.txt", "abc")

        assertEquals("900150983CD24FB0D6963F7D28E17F72", FileUtils.getFileMD5ToString(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFileMD5ToStringOverload57() {
        val target = fixture("sample.txt", "abc")

        assertEquals("900150983CD24FB0D6963F7D28E17F72", FileUtils.getFileMD5ToString(target))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFileMD5Overload58() {
        val target = fixture("sample.txt", "abc")

        assertArrayEquals(byteArrayOf(-112, 1, 80, -104, 60, -46, 79, -80, -42, -106, 63, 125, 40, -31, 127, 114), FileUtils.getFileMD5(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFileMD5Overload59() {
        val target = fixture("sample.txt", "abc")

        assertArrayEquals(byteArrayOf(-112, 1, 80, -104, 60, -46, 79, -80, -42, -106, 63, 125, 40, -31, 127, 114), FileUtils.getFileMD5(target))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getDirNameOverload60() {
        val target = fixture("sample.txt", "abc")

        assertEquals(root.absolutePath + File.separator, FileUtils.getDirName(target))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getDirNameOverload61() {
        val target = fixture("sample.txt", "abc")

        assertEquals(root.absolutePath + File.separator, FileUtils.getDirName(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFileNameOverload62() {
        val target = fixture("sample.txt", "abc")

        assertEquals("sample.txt", FileUtils.getFileName(target))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFileNameOverload63() {
        val target = fixture("sample.txt", "abc")

        assertEquals("sample.txt", FileUtils.getFileName(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFileNameNoExtensionOverload64() {
        val target = fixture("sample.txt", "abc")

        assertEquals("sample", FileUtils.getFileNameNoExtension(target))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFileNameNoExtensionOverload65() {
        val target = fixture("sample.txt", "abc")

        assertEquals("sample", FileUtils.getFileNameNoExtension(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFileExtensionOverload66() {
        val target = fixture("sample.txt", "abc")

        assertEquals("txt", FileUtils.getFileExtension(target))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFileExtensionOverload67() {
        val target = fixture("sample.txt", "abc")

        assertEquals("txt", FileUtils.getFileExtension(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFsTotalSizeOverload71() {
        val target = fixture("sample.txt", "abc")

        assertTrue(FileUtils.getFsTotalSize(root.absolutePath) >= 0L)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFsAvailableSizeOverload72() {
        val target = fixture("sample.txt", "abc")

        assertTrue(FileUtils.getFsAvailableSize(root.absolutePath) >= 0L)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun replacementRejectedPreservesBothFiles() {
        val source = fixture("source.txt", "source")
        val destination = fixture("destination.txt", "destination")
        val seen = mutableListOf<Pair<File?, File?>>()
        val listener = object : OnReplaceListener {
            override fun onReplace(srcFile: File?, destFile: File?): Boolean {
                seen.add(srcFile to destFile)
                return false
            }
        }
        assertTrue(FileUtils.copy(source, destination, listener))
        assertEquals(listOf(source to destination), seen)
        assertEquals("source", source.readText())
        assertEquals("destination", destination.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun mediaScanOverload68() {
        val target = fixture("scan.txt", "只扫描自有文件")
        val seen = AtomicReference<String>()
        FileUtils.notifySystemToScan(target.absolutePath)
        assertTrue(org.robolectric.shadows.ShadowMediaScannerConnection.getSavedPaths().contains(target.absolutePath))
        assertEquals("只扫描自有文件", target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun mediaScanOverload69() {
        val target = fixture("scan.txt", "只扫描自有文件")
        val seen = AtomicReference<String>()
        FileUtils.notifySystemToScan(target)
        assertTrue(org.robolectric.shadows.ShadowMediaScannerConnection.getSavedPaths().contains(target.absolutePath))
        assertEquals("只扫描自有文件", target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun mediaScanOverload70() {
        val target = fixture("scan.txt", "只扫描自有文件")
        val seen = AtomicReference<String>()
        FileUtils.notifySystemToScan(target, android.media.MediaScannerConnection.OnScanCompletedListener { path, _ -> seen.set(path) })
        assertTrue(org.robolectric.shadows.ShadowMediaScannerConnection.getSavedPaths().contains(target.absolutePath))
        assertEquals("只扫描自有文件", target.readText())
    }
}
