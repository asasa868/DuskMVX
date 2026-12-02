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
class FileIoCatalogTest : IoCatalogTestBase() {
    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun setBufferSizeOverload1() {
        FileIOUtils.setBufferSize(524288)
        val target = fixture("buffer.bin", "AB")
        assertArrayEquals(byteArrayOf(65, 66), FileIOUtils.readFile2BytesByStream(target))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromISOverload2() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))

        assertTrue(FileIOUtils.writeFileFromIS(target.absolutePath, input))
        assertEquals("BC", target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromISOverload3() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))

        assertTrue(FileIOUtils.writeFileFromIS(target.absolutePath, input, true))
        assertEquals("ABC", target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromISOverload4() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))
        val values = mutableListOf<Double>()
        val listener = object : OnProgressUpdateListener {
            override fun onProgressUpdate(progress: Double) { values.add(progress) }
        }

        assertTrue(FileIOUtils.writeFileFromIS(target.absolutePath, input, listener))
        assertEquals("BC", target.readText())
        assertEquals(0.0, values.first(), 0.0)
        assertEquals(1.0, values.last(), 0.0)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromISOverload5() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))
        val values = mutableListOf<Double>()
        val listener = object : OnProgressUpdateListener {
            override fun onProgressUpdate(progress: Double) { values.add(progress) }
        }

        assertTrue(FileIOUtils.writeFileFromIS(target.absolutePath, input, true, listener))
        assertEquals("ABC", target.readText())
        assertEquals(0.0, values.first(), 0.0)
        assertEquals(1.0, values.last(), 0.0)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromISOverload6() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))
        val values = mutableListOf<Double>()
        val listener = object : OnProgressUpdateListener {
            override fun onProgressUpdate(progress: Double) { values.add(progress) }
        }

        assertTrue(FileIOUtils.writeFileFromIS(target, input, listener))
        assertEquals("BC", target.readText())
        assertEquals(0.0, values.first(), 0.0)
        assertEquals(1.0, values.last(), 0.0)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromBytesByStreamOverload7() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))

        assertTrue(FileIOUtils.writeFileFromBytesByStream(target.absolutePath, byteArrayOf(66, 67)))
        assertEquals("BC", target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromBytesByStreamOverload8() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))

        assertTrue(FileIOUtils.writeFileFromBytesByStream(target.absolutePath, byteArrayOf(66, 67), true))
        assertEquals("ABC", target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromBytesByStreamOverload9() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))
        val values = mutableListOf<Double>()
        val listener = object : OnProgressUpdateListener {
            override fun onProgressUpdate(progress: Double) { values.add(progress) }
        }

        assertTrue(FileIOUtils.writeFileFromBytesByStream(target.absolutePath, byteArrayOf(66, 67), listener))
        assertEquals("BC", target.readText())
        assertEquals(0.0, values.first(), 0.0)
        assertEquals(1.0, values.last(), 0.0)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromBytesByStreamOverload10() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))
        val values = mutableListOf<Double>()
        val listener = object : OnProgressUpdateListener {
            override fun onProgressUpdate(progress: Double) { values.add(progress) }
        }

        assertTrue(FileIOUtils.writeFileFromBytesByStream(target.absolutePath, byteArrayOf(66, 67), true, listener))
        assertEquals("ABC", target.readText())
        assertEquals(0.0, values.first(), 0.0)
        assertEquals(1.0, values.last(), 0.0)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromBytesByStreamOverload11() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))
        val values = mutableListOf<Double>()
        val listener = object : OnProgressUpdateListener {
            override fun onProgressUpdate(progress: Double) { values.add(progress) }
        }

        assertTrue(FileIOUtils.writeFileFromBytesByStream(target, byteArrayOf(66, 67), listener))
        assertEquals("BC", target.readText())
        assertEquals(0.0, values.first(), 0.0)
        assertEquals(1.0, values.last(), 0.0)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromBytesByStreamOverload12() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))
        val values = mutableListOf<Double>()
        val listener = object : OnProgressUpdateListener {
            override fun onProgressUpdate(progress: Double) { values.add(progress) }
        }

        assertTrue(FileIOUtils.writeFileFromBytesByStream(target, byteArrayOf(66, 67), true, listener))
        assertEquals("ABC", target.readText())
        assertEquals(0.0, values.first(), 0.0)
        assertEquals(1.0, values.last(), 0.0)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromISOverload13() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))
        val values = mutableListOf<Double>()
        val listener = object : OnProgressUpdateListener {
            override fun onProgressUpdate(progress: Double) { values.add(progress) }
        }

        assertTrue(FileIOUtils.writeFileFromIS(target, input, true, listener))
        assertEquals("ABC", target.readText())
        assertEquals(0.0, values.first(), 0.0)
        assertEquals(1.0, values.last(), 0.0)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromBytesByChannelOverload14() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))

        assertTrue(FileIOUtils.writeFileFromBytesByChannel(target.absolutePath, byteArrayOf(66, 67), true))
        assertEquals("BC", target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromBytesByChannelOverload15() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))

        assertTrue(FileIOUtils.writeFileFromBytesByChannel(target.absolutePath, byteArrayOf(66, 67), true, true))
        assertEquals("ABC", target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromBytesByChannelOverload16() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))

        assertTrue(FileIOUtils.writeFileFromBytesByChannel(target, byteArrayOf(66, 67), true))
        assertEquals("BC", target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromBytesByChannelOverload17() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))

        assertTrue(FileIOUtils.writeFileFromBytesByChannel(target, byteArrayOf(66, 67), true, true))
        assertEquals("ABC", target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromBytesByMapOverload18() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))

        assertTrue(FileIOUtils.writeFileFromBytesByMap(target.absolutePath, byteArrayOf(66, 67), true))
        assertEquals("BC", target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromBytesByMapOverload19() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))

        assertTrue(FileIOUtils.writeFileFromBytesByMap(target.absolutePath, byteArrayOf(66, 67), true, true))
        assertEquals("ABC", target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromBytesByMapOverload20() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))

        assertTrue(FileIOUtils.writeFileFromBytesByMap(target, byteArrayOf(66, 67), true))
        assertEquals("BC", target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromBytesByMapOverload21() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))

        assertTrue(FileIOUtils.writeFileFromBytesByMap(target, byteArrayOf(66, 67), true, true))
        assertEquals("ABC", target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromStringOverload22() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))

        assertTrue(FileIOUtils.writeFileFromString(target.absolutePath, "BC"))
        assertEquals("BC", target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromStringOverload23() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))

        assertTrue(FileIOUtils.writeFileFromString(target.absolutePath, "BC", true))
        assertEquals("ABC", target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun writeFileFromStringOverload24() {
        val target = fixture("write.bin", "A")
        val input = ByteArrayInputStream(byteArrayOf(66, 67))

        assertTrue(FileIOUtils.writeFileFromString(target, "BC", true))
        assertEquals("ABC", target.readText())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun readFile2ListOverload25() {
        val target = fixture("read.txt", "one\ntwo\nthree")

        assertEquals(listOf("one", "two", "three"), FileIOUtils.readFile2List(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun readFile2ListOverload26() {
        val target = fixture("read.txt", "one\ntwo\nthree")

        assertEquals(listOf("one", "two", "three"), FileIOUtils.readFile2List(target.absolutePath, "UTF-8"))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun readFile2ListOverload27() {
        val target = fixture("read.txt", "one\ntwo\nthree")

        assertEquals(listOf("one", "two", "three"), FileIOUtils.readFile2List(target, "UTF-8"))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun readFile2ListOverload28() {
        val target = fixture("read.txt", "one\ntwo\nthree")

        assertEquals(listOf("two"), FileIOUtils.readFile2List(target.absolutePath, 2, 2))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun readFile2ListOverload29() {
        val target = fixture("read.txt", "one\ntwo\nthree")

        assertEquals(listOf("two"), FileIOUtils.readFile2List(target.absolutePath, 2, 2, "UTF-8"))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun readFile2ListOverload30() {
        val target = fixture("read.txt", "one\ntwo\nthree")

        assertEquals(listOf("two"), FileIOUtils.readFile2List(target, 2, 2, "UTF-8"))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun readFile2StringOverload31() {
        val target = fixture("read.txt", "one\ntwo\nthree")

        assertEquals("one\ntwo\nthree", FileIOUtils.readFile2String(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun readFile2StringOverload32() {
        val target = fixture("read.txt", "one\ntwo\nthree")

        assertEquals("one\ntwo\nthree", FileIOUtils.readFile2String(target.absolutePath, "UTF-8"))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun readFile2StringOverload33() {
        val target = fixture("read.txt", "one\ntwo\nthree")

        assertEquals("one\ntwo\nthree", FileIOUtils.readFile2String(target, "UTF-8"))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun readFile2BytesByStreamOverload34() {
        val target = fixture("read.txt", "one\ntwo\nthree")

        assertArrayEquals(byteArrayOf(111, 110, 101, 10, 116, 119, 111, 10, 116, 104, 114, 101, 101), FileIOUtils.readFile2BytesByStream(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun readFile2BytesByStreamOverload35() {
        val target = fixture("read.txt", "one\ntwo\nthree")
        val values = mutableListOf<Double>()
        val listener = object : OnProgressUpdateListener {
            override fun onProgressUpdate(progress: Double) { values.add(progress) }
        }

        assertArrayEquals(byteArrayOf(111, 110, 101, 10, 116, 119, 111, 10, 116, 104, 114, 101, 101), FileIOUtils.readFile2BytesByStream(target.absolutePath, listener))
        assertEquals(1.0, values.last(), 0.0)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun readFile2BytesByStreamOverload36() {
        val target = fixture("read.txt", "one\ntwo\nthree")
        val values = mutableListOf<Double>()
        val listener = object : OnProgressUpdateListener {
            override fun onProgressUpdate(progress: Double) { values.add(progress) }
        }

        assertArrayEquals(byteArrayOf(111, 110, 101, 10, 116, 119, 111, 10, 116, 104, 114, 101, 101), FileIOUtils.readFile2BytesByStream(target, listener))
        assertEquals(1.0, values.last(), 0.0)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun readFile2BytesByChannelOverload37() {
        val target = fixture("read.txt", "one\ntwo\nthree")

        assertArrayEquals(byteArrayOf(111, 110, 101, 10, 116, 119, 111, 10, 116, 104, 114, 101, 101), FileIOUtils.readFile2BytesByChannel(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun readFile2BytesByChannelOverload38() {
        val target = fixture("read.txt", "one\ntwo\nthree")

        assertArrayEquals(byteArrayOf(111, 110, 101, 10, 116, 119, 111, 10, 116, 104, 114, 101, 101), FileIOUtils.readFile2BytesByChannel(target))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun readFile2BytesByMapOverload39() {
        val target = fixture("read.txt", "one\ntwo\nthree")

        assertArrayEquals(byteArrayOf(111, 110, 101, 10, 116, 119, 111, 10, 116, 104, 114, 101, 101), FileIOUtils.readFile2BytesByMap(target.absolutePath))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun readFile2BytesByMapOverload40() {
        val target = fixture("read.txt", "one\ntwo\nthree")

        assertArrayEquals(byteArrayOf(111, 110, 101, 10, 116, 119, 111, 10, 116, 104, 114, 101, 101), FileIOUtils.readFile2BytesByMap(target))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun nullAndInvalidRange() {
        assertFalse(FileIOUtils.writeFileFromString(null as File?, "value"))
        assertFalse(FileIOUtils.writeFileFromBytesByStream(fixture("empty.bin", ""), null))
        val target = fixture("range.txt", "one\ntwo")
        assertNull(FileIOUtils.readFile2List(target, 3, 2, "UTF-8"))
    }
}
