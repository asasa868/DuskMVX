package com.example.duskmvx.catalog.algorithm

import android.provider.Settings
import com.example.duskmvx.quickstart.QuickStartApplication
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.time.TimeConstants
import com.lzq.dawn.util.time.TimeUtils
import com.lzq.dawn.util.zip.ZipUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.Date
import java.util.TimeZone

/**
 * @projectName DuskMVX 快速接入示例
 * @author DuskMVX 示例
 * @date 2026-11-28T00:00:00+08:00
 * @version 0.0.32
 * @description 补充验证公开时间格式和 ZIP 路径、多文件及筛选重载。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = QuickStartApplication::class, qualifiers = "mdpi")
class TimeZipAlgorithmApiTest {
    @Before
    fun initializeApplicationForAndroidBackedTimeProperty() {
        DawnBridge.init(RuntimeEnvironment.getApplication(), false)
    }

    @Test
    fun safeDateFormatAndThreadLocalExposeExpectedFormattingBehavior() {
        val utcFormat = TimeUtils.getSafeDateFormat("yyyy-MM-dd HH:mm:ss")
        val previousFormatTimeZone = utcFormat.timeZone
        val threadLocal = TimeUtils.TimeThreadLocal()
        try {
            utcFormat.timeZone = TimeZone.getTimeZone("UTC")
            assertEquals("1970-01-01 00:00:00", utcFormat.format(Date(0L)))
            assertEquals(Date(0L), utcFormat.parse("1970-01-01 00:00:00"))

            assertTrue(threadLocal.get().isEmpty())
            val formats = mapOf("utc" to utcFormat)
            threadLocal.set(formats)
            assertEquals(formats, threadLocal.get())
        } finally {
            utcFormat.timeZone = previousFormatTimeZone
            threadLocal.remove()
        }
    }

    @Test
    fun defaultDateOverloadsUseTheDocumentedPatternInUtc() {
        val defaultFormat = TimeUtils.getSafeDateFormat("yyyy-MM-dd HH:mm:ss")
        val previousFormatTimeZone = defaultFormat.timeZone
        val previousTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        defaultFormat.timeZone = TimeZone.getTimeZone("UTC")
        try {
            val start = "1970-01-01 00:00:00"
            val oneSecondLater = "1970-01-01 00:00:01"
            assertEquals(start, TimeUtils.millis2String(0L))
            assertEquals(0L, TimeUtils.string2Millis(start))
            assertEquals(Date(0L), TimeUtils.string2Date(start))
            assertEquals(start, TimeUtils.date2String(Date(0L)))

            assertEquals(1L, TimeUtils.getTimeSpan(oneSecondLater, start, TimeConstants.SEC))
            assertEquals(1_000L, TimeUtils.getTimeSpan(oneSecondLater, start, TimeConstants.MSEC))
            assertEquals("1秒", TimeUtils.getFitTimeSpan(oneSecondLater, start, 4))
            assertEquals(1_000L, TimeUtils.getMillis(start, 1L, TimeConstants.SEC))
            assertEquals(oneSecondLater, TimeUtils.getString(start, 1L, TimeConstants.SEC))
            assertEquals(Date(1_000L), TimeUtils.getDate(start, 1L, TimeConstants.SEC))
        } finally {
            defaultFormat.timeZone = previousFormatTimeZone
            TimeZone.setDefault(previousTimeZone)
        }
    }

    @Test
    fun networkTimePropertyTracksGlobalSettingAndRestoresItsPreviousValue() {
        val resolver = RuntimeEnvironment.getApplication().contentResolver
        val key = Settings.Global.AUTO_TIME
        val previousValue = Settings.Global.getInt(resolver, key, 0)
        try {
            Settings.Global.putInt(resolver, key, 0)
            assertFalse(TimeUtils.isUsingNetworkProvidedTime)
            Settings.Global.putInt(resolver, key, 1)
            assertTrue(TimeUtils.isUsingNetworkProvidedTime)
        } finally {
            Settings.Global.putInt(resolver, key, previousValue)
        }
    }

    @Test
    fun zipPathBatchCommentAndKeywordOverloadsStayWithinTaskTemporaryRoot() {
        val root = Files.createTempDirectory(
            File(System.getProperty("java.io.tmpdir")).toPath(),
            "DuskMVX-task27-time-zip-",
        ).toFile()
        try {
            val alpha = File(root, "alpha.txt").apply {
                writeText("alpha payload", StandardCharsets.UTF_8)
            }
            val beta = File(root, "beta.txt").apply {
                writeText("beta payload", StandardCharsets.UTF_8)
            }

            val fileArchive = File(root, "file-batch.zip")
            assertTrue(ZipUtils.zipFiles(listOf(alpha, beta), fileArchive, "file batch"))
            assertEquals(
                listOf("alpha.txt", "beta.txt"),
                ZipUtils.getFilesPath(fileArchive)?.sorted(),
            )
            assertEquals(
                listOf("file batch", "file batch"),
                ZipUtils.getComments(fileArchive),
            )

            val pathArchive = File(root, "path-batch.zip")
            assertTrue(ZipUtils.zipFiles(listOf(alpha.path, beta.path), pathArchive.path, "path batch"))
            assertEquals(
                listOf("alpha.txt", "beta.txt"),
                ZipUtils.getFilesPath(pathArchive.path)?.sorted(),
            )
            assertEquals(
                listOf("path batch", "path batch"),
                ZipUtils.getComments(pathArchive.path),
            )

            val selectedDirectory = File(root, "selected").apply { assertTrue(mkdir()) }
            val selected = ZipUtils.unzipFileByKeyword(
                pathArchive.path,
                selectedDirectory.path,
                "beta",
            )
            assertEquals(listOf("beta.txt"), selected?.map { it.name })
            assertEquals("beta payload", File(selectedDirectory, "beta.txt").readText(StandardCharsets.UTF_8))
            assertFalse(File(selectedDirectory, "alpha.txt").exists())

            val singleArchive = File(root, "single-path.zip")
            assertTrue(ZipUtils.zipFile(alpha.path, singleArchive.path, "single path"))
            assertEquals(listOf("single path"), ZipUtils.getComments(singleArchive.path))
            val fullDirectory = File(root, "full").apply { assertTrue(mkdir()) }
            val extracted = ZipUtils.unzipFile(singleArchive.path, fullDirectory.path)
            assertEquals(listOf("alpha.txt"), extracted?.map { it.name })
            assertEquals("alpha payload", File(fullDirectory, "alpha.txt").readText(StandardCharsets.UTF_8))
        } finally {
            root.deleteRecursively()
        }
        assertFalse(root.exists())
    }
}
