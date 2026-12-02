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
class LogCatalogTest : IoCatalogTestBase() {
    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun setLogSwitchOverload1() {
        val config = LogUtils.Config()
        assertSame(config, config.setLogSwitch(false))
        assertEquals(false, config.isLogSwitch)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun setConsoleSwitchOverload2() {
        val config = LogUtils.Config()
        assertSame(config, config.setConsoleSwitch(false))
        assertEquals(false, config.isLog2ConsoleSwitch)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun setGlobalTagOverload3() {
        val config = LogUtils.Config()
        assertSame(config, config.setGlobalTag("目录日志"))
        assertEquals("目录日志", config.globalTag)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun setLogHeadSwitchOverload4() {
        val config = LogUtils.Config()
        assertSame(config, config.setLogHeadSwitch(false))
        assertEquals(false, config.isLogHeadSwitch)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun setLog2FileSwitchOverload5() {
        val config = LogUtils.Config()
        assertSame(config, config.setLog2FileSwitch(true))
        assertEquals(true, config.isLog2FileSwitch)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun setDirOverload6() {
        val config = LogUtils.Config()
        assertSame(config, config.setDir(root.absolutePath))
        assertEquals(root.absolutePath + File.separator, config.dir)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun setDirOverload7() {
        val config = LogUtils.Config()
        assertSame(config, config.setDir(root))
        assertEquals(root.absolutePath + File.separator, config.dir)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun setFilePrefixOverload8() {
        val config = LogUtils.Config()
        assertSame(config, config.setFilePrefix("catalog"))
        assertEquals("catalog", config.filePrefix)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun setFileExtensionOverload9() {
        val config = LogUtils.Config()
        assertSame(config, config.setFileExtension("log"))
        assertEquals(".log", config.fileExtension)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun setBorderSwitchOverload10() {
        val config = LogUtils.Config()
        assertSame(config, config.setBorderSwitch(false))
        assertEquals(false, config.isLogBorderSwitch)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun setSingleTagSwitchOverload11() {
        val config = LogUtils.Config()
        assertSame(config, config.setSingleTagSwitch(false))
        assertEquals(false, config.isSingleTagSwitch)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun setConsoleFilterOverload12() {
        val config = LogUtils.Config()
        assertSame(config, config.setConsoleFilter(Log.ERROR))
        assertEquals(Log.ERROR, config.mConsoleFilter)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun setFileFilterOverload13() {
        val config = LogUtils.Config()
        assertSame(config, config.setFileFilter(Log.WARN))
        assertEquals(Log.WARN, config.mFileFilter)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun setStackDeepOverload14() {
        val config = LogUtils.Config()
        assertSame(config, config.setStackDeep(3))
        assertEquals(3, config.stackDeep)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun setStackOffsetOverload15() {
        val config = LogUtils.Config()
        assertSame(config, config.setStackOffset(2))
        assertEquals(2, config.stackOffset)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun setSaveDaysOverload16() {
        val config = LogUtils.Config()
        assertSame(config, config.setSaveDays(7))
        assertEquals(7, config.saveDays)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun toStringOverload25() {
        val config = LogUtils.Config().setFilePrefix("catalog")
        assertTrue(config.toString().contains("filePrefix: catalog"))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun listenersAndWriterRoundTrip() {
        val config = LogUtils.Config()
        val writes = mutableListOf<String?>()
        val writer = object : LogClass.IFileWriter {
            override fun write(file: String?, content: String?) { writes.add(content) }
        }
        val console = mutableListOf<String?>()
        val listener = object : LogClass.OnConsoleOutputListener {
            override fun onConsoleOutput(type: Int, tag: String?, content: String?) { console.add(content) }
        }
        val files = mutableListOf<String?>()
        val fileListener = object : LogClass.OnFileOutputListener {
            override fun onFileOutput(filePath: String?, content: String?) { files.add(content) }
        }
        try {
            assertSame(config, config.setFileWriter(writer))
            assertSame(config, config.setOnConsoleOutputListener(listener))
            assertSame(config, config.setOnFileOutputListener(fileListener))
            assertTrue(config.haveSetOnConsoleOutputListener())
            assertTrue(config.haveSetOnFileOutputListener())
            assertSame(writer, config.mFileWriter)
            assertSame(listener, config.mOnConsoleOutputListener)
            assertSame(fileListener, config.mOnFileOutputListener)
            config.mFileWriter?.write("私有日志", "写入")
            config.mOnConsoleOutputListener?.onConsoleOutput(Log.INFO, "目录", "控制台")
            config.mOnFileOutputListener?.onFileOutput("私有日志", "文件")
            assertEquals(listOf("写入"), writes)
            assertEquals(listOf("控制台"), console)
            assertEquals(listOf("文件"), files)
        } finally {
            config.setFileWriter(null)
            config.setOnConsoleOutputListener(null)
            config.setOnFileOutputListener(null)
        }
        assertFalse(config.haveSetOnConsoleOutputListener())
        assertFalse(config.haveSetOnFileOutputListener())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun extraHeadersAndMutableFlags() {
        val config = LogUtils.Config()
        config.addFileExtraHead(mapOf("场景" to "目录"))
        config.addFileExtraHead("构建", "公开依赖")
        assertTrue(config.toString().contains("场景"))
        assertTrue(config.toString().contains("目录"))
        assertTrue(config.mFileHead.toString().contains("构建"))
        config.mTagIsSpace = false
        config.mConsoleFilter = Log.ERROR
        config.mFileFilter = Log.WARN
        assertFalse(config.mTagIsSpace)
        assertEquals(Log.ERROR, config.mConsoleFilter)
        assertEquals(Log.WARN, config.mFileFilter)
        assertFalse(config.processName.contains(":"))
        assertTrue(config.dir!!.endsWith(File.separator))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun blankConfigUsesDocumentedFallbacks() {
        val config = LogUtils.Config().setGlobalTag(" ").setFilePrefix(" ").setFileExtension(" ")
        assertEquals("", config.globalTag)
        assertTrue(config.mTagIsSpace)
        assertEquals("util", config.filePrefix)
        assertEquals(".txt", config.fileExtension)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun formatterIsRemovedInFinally() {
        val config = LogUtils.Config()
        val formatter = object : LogClass.IFormatter<CatalogLogValue>() {
            override fun format(t: CatalogLogValue): String = "编号=" + t.number
        }
        try {
            config.addFormatter(CatalogLogValue::class.java, formatter)
            assertEquals("编号=7", LogUtils.formatObject(CatalogLogValue(7)))
        } finally {
            config.addFormatter(CatalogLogValue::class.java, null)
        }
        assertEquals("原始值", LogUtils.formatObject(CatalogLogValue(7)))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun primitiveAndNestedArraysHaveFixedText() {
        assertEquals("[1, 2]", LogFormatter.object2String(intArrayOf(1, 2)))
        assertEquals("[true, false]", LogFormatter.object2String(booleanArrayOf(true, false)))
        assertEquals("[1, 2]", LogFormatter.object2String(byteArrayOf(1, 2)))
        assertEquals("[中, 文]", LogFormatter.object2String(charArrayOf('中', '文')))
        assertEquals("[1.0, 2.0]", LogFormatter.object2String(doubleArrayOf(1.0, 2.0)))
        assertEquals("[1.0, 2.0]", LogFormatter.object2String(floatArrayOf(1f, 2f)))
        assertEquals("[1, 2]", LogFormatter.object2String(longArrayOf(1L, 2L)))
        assertEquals("[1, 2]", LogFormatter.object2String(shortArrayOf(1, 2)))
        assertEquals("[[1, 2], [a]]", LogFormatter.object2String(arrayOf<Any>(intArrayOf(1, 2), arrayOf("a"))))
        assertEquals("null", LogUtils.formatObject(null))
        assertEquals(listOf("{", """  "编号": 7""", "}"), LogFormatter.object2String(mapOf("编号" to 7), LogUtils.JSON).lines())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun vOutputOverload1() {
        ShadowLog.clear()
        LogUtils.v("固定日志")
        assertTrue(ShadowLog.getLogs().any { it.type == 2 && it.msg.contains("固定日志") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun vTagOutputOverload2() {
        ShadowLog.clear()
        LogUtils.vTag("目录日志", "固定日志")
        assertTrue(ShadowLog.getLogs().any { it.type == 2 && it.msg.contains("固定日志") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun dOutputOverload3() {
        ShadowLog.clear()
        LogUtils.d("固定日志")
        assertTrue(ShadowLog.getLogs().any { it.type == 3 && it.msg.contains("固定日志") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun dTagOutputOverload4() {
        ShadowLog.clear()
        LogUtils.dTag("目录日志", "固定日志")
        assertTrue(ShadowLog.getLogs().any { it.type == 3 && it.msg.contains("固定日志") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun iOutputOverload5() {
        ShadowLog.clear()
        LogUtils.i("固定日志")
        assertTrue(ShadowLog.getLogs().any { it.type == 4 && it.msg.contains("固定日志") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun iTagOutputOverload6() {
        ShadowLog.clear()
        LogUtils.iTag("目录日志", "固定日志")
        assertTrue(ShadowLog.getLogs().any { it.type == 4 && it.msg.contains("固定日志") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun wOutputOverload7() {
        ShadowLog.clear()
        LogUtils.w("固定日志")
        assertTrue(ShadowLog.getLogs().any { it.type == 5 && it.msg.contains("固定日志") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun wTagOutputOverload8() {
        ShadowLog.clear()
        LogUtils.wTag("目录日志", "固定日志")
        assertTrue(ShadowLog.getLogs().any { it.type == 5 && it.msg.contains("固定日志") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun eOutputOverload9() {
        ShadowLog.clear()
        LogUtils.e("固定日志")
        assertTrue(ShadowLog.getLogs().any { it.type == 6 && it.msg.contains("固定日志") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun eTagOutputOverload10() {
        ShadowLog.clear()
        LogUtils.eTag("目录日志", "固定日志")
        assertTrue(ShadowLog.getLogs().any { it.type == 6 && it.msg.contains("固定日志") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun aOutputOverload11() {
        ShadowLog.clear()
        LogUtils.a("固定日志")
        assertTrue(ShadowLog.getLogs().any { it.type == 7 && it.msg.contains("固定日志") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun aTagOutputOverload12() {
        ShadowLog.clear()
        LogUtils.aTag("目录日志", "固定日志")
        assertTrue(ShadowLog.getLogs().any { it.type == 7 && it.msg.contains("固定日志") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun jsonOutputOverload17() {
        ShadowLog.clear()
        LogUtils.json(mapOf("编号" to 7))
        assertTrue(ShadowLog.getLogs().any { it.type == 3 && it.msg.contains("编号") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun jsonOutputOverload18() {
        ShadowLog.clear()
        LogUtils.json(Log.INFO, mapOf("编号" to 7))
        assertTrue(ShadowLog.getLogs().any { it.type == 4 && it.msg.contains("编号") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun jsonOutputOverload19() {
        ShadowLog.clear()
        LogUtils.json("目录日志", mapOf("编号" to 7))
        assertTrue(ShadowLog.getLogs().any { it.type == 3 && it.msg.contains("编号") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun jsonOutputOverload20() {
        ShadowLog.clear()
        LogUtils.json(Log.INFO, "目录日志", mapOf("编号" to 7))
        assertTrue(ShadowLog.getLogs().any { it.type == 4 && it.msg.contains("编号") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun xmlOutputOverload21() {
        ShadowLog.clear()
        LogUtils.xml("<root>固定日志</root>")
        assertTrue(ShadowLog.getLogs().any { it.type == 3 && it.msg.contains("固定日志") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun xmlOutputOverload22() {
        ShadowLog.clear()
        LogUtils.xml(Log.INFO, "<root>固定日志</root>")
        assertTrue(ShadowLog.getLogs().any { it.type == 4 && it.msg.contains("固定日志") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun xmlOutputOverload23() {
        ShadowLog.clear()
        LogUtils.xml("目录日志", "<root>固定日志</root>")
        assertTrue(ShadowLog.getLogs().any { it.type == 3 && it.msg.contains("固定日志") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun xmlOutputOverload24() {
        ShadowLog.clear()
        LogUtils.xml(Log.INFO, "目录日志", "<root>固定日志</root>")
        assertTrue(ShadowLog.getLogs().any { it.type == 4 && it.msg.contains("固定日志") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun logOutputOverload25() {
        ShadowLog.clear()
        LogUtils.log(Log.INFO, "目录日志", "固定日志")
        assertTrue(ShadowLog.getLogs().any { it.type == 4 && it.msg.contains("固定日志") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun FILEConstant() {
        assertEquals(16, LogUtils.FILE)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun JSONConstant() {
        assertEquals(32, LogUtils.JSON)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun XMLConstant() {
        assertEquals(48, LogUtils.XML)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun lineSeparatorUsesHost() {
        assertEquals(System.lineSeparator(), LogUtils.LINE_SEP)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun fileOutputOverload13() {
        val marker = "目录日志-" + UUID.randomUUID()
        val output = File(LogUtils.currentLogFilePath)
        LogUtils.file(marker)
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
        while ((!output.isFile || !output.readText().contains(marker)) && System.nanoTime() < deadline) {
            Thread.sleep(20L)
        }
        assertTrue(output.readText().contains(marker))
        assertTrue(LogUtils.logFiles.any { it.absolutePath == output.absolutePath })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun fileOutputOverload14() {
        val marker = "目录日志-" + UUID.randomUUID()
        val output = File(LogUtils.currentLogFilePath)
        LogUtils.file(Log.INFO, marker)
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
        while ((!output.isFile || !output.readText().contains(marker)) && System.nanoTime() < deadline) {
            Thread.sleep(20L)
        }
        assertTrue(output.readText().contains(marker))
        assertTrue(LogUtils.logFiles.any { it.absolutePath == output.absolutePath })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun fileOutputOverload15() {
        val marker = "目录日志-" + UUID.randomUUID()
        val output = File(LogUtils.currentLogFilePath)
        LogUtils.file("目录文件", marker)
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
        while ((!output.isFile || !output.readText().contains(marker)) && System.nanoTime() < deadline) {
            Thread.sleep(20L)
        }
        assertTrue(output.readText().contains(marker))
        assertTrue(LogUtils.logFiles.any { it.absolutePath == output.absolutePath })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun fileOutputOverload16() {
        val marker = "目录日志-" + UUID.randomUUID()
        val output = File(LogUtils.currentLogFilePath)
        LogUtils.file(Log.INFO, "目录文件", marker)
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
        while ((!output.isFile || !output.readText().contains(marker)) && System.nanoTime() < deadline) {
            Thread.sleep(20L)
        }
        assertTrue(output.readText().contains(marker))
        assertTrue(LogUtils.logFiles.any { it.absolutePath == output.absolutePath })
    }
}
