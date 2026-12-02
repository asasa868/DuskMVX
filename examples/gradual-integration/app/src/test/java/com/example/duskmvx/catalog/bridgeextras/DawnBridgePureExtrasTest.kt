package com.example.duskmvx.catalog.bridgeextras

import android.app.Application
import android.graphics.Rect
import com.google.gson.reflect.TypeToken
import com.lzq.dawn.DawnBridge
import java.security.MessageDigest
import java.util.Locale
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX 渐进接入
 * @author DuskMVX 示例
 * @date 2026-11-30
 * @version 1.0.0候选消费者示例
 * @description 通过固定输入验证 DawnBridge 纯转换、格式化和显示属性。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = "mdpi")
class DawnBridgePureExtrasTest {
    private lateinit var app: Application

    /** 初始化当前沙箱应用，避免依赖示例业务 Application 的副作用。 */
    @Before
    fun initializePublishedBridge() {
        app = RuntimeEnvironment.getApplication()
        DawnBridge.init(app, false)
    }

    /** 验证二进制单位边界及格式化精度。 */
    @Test
    fun byte2FitMemorySizeUsesBinaryUnitBoundary() {
        val previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            assertEquals("1.000KB", DawnBridge.byte2FitMemorySize(1024L))
            assertEquals("0.000B", DawnBridge.byte2FitMemorySize(0L))
        } finally {
            Locale.setDefault(previousLocale)
        }
    }

    /** 验证摘要字节与标准 SHA-256 实现一致，并检查未知算法的失败结果。 */
    @Test
    fun hashTemplateMatchesPlatformSha256() {
        val payload = "DawnBridge".toByteArray(Charsets.UTF_8)
        val expected = MessageDigest.getInstance("SHA-256").digest(payload)

        assertArrayEquals(expected, DawnBridge.hashTemplate(payload, "SHA-256"))
        assertNull(DawnBridge.hashTemplate(payload, "NO-SUCH-DIGEST"))
    }

    /** 验证空白输入和有效文本的分类结果。 */
    @Test
    fun isSpaceRecognizesNullAndWhitespace() {
        assertTrue(DawnBridge.isSpace(null))
        assertTrue(DawnBridge.isSpace("   "))
        assertFalse(DawnBridge.isSpace("Dawn"))
    }

    /** 验证不同 CharSequence 实例按内容比较。 */
    @Test
    fun equalsComparesCharSequenceContents() {
        assertTrue(DawnBridge.equals("Dawn", StringBuilder("Dawn")))
        assertFalse(DawnBridge.equals("Dawn", "dawn"))
        assertTrue(DawnBridge.equals(null, null))
    }

    /** 验证占位符按给定参数格式化。 */
    @Test
    fun formatSubstitutesFixedArguments() {
        assertEquals("Dusk 83", DawnBridge.format("Dusk %d", 83))
    }

    /** 验证基本类型别名和已存在 JVM 类型的解析结果。 */
    @Test
    fun getClassNameMapsPrimitiveAndLoadsKnownJvmType() {
        assertSame(Int::class.javaPrimitiveType, DawnBridge.getClassName("int"))
        assertEquals(String::class.java, DawnBridge.getClassName("java.lang.String"))
        assertNull(DawnBridge.getClassName(null))
    }

    /** 验证异常类型和消息保留在格式化堆栈中。 */
    @Test
    fun getFullStackTraceRetainsExceptionMessage() {
        val result = DawnBridge.getFullStackTrace(IllegalArgumentException("固定输入错误"))

        assertTrue(result.startsWith("java.lang.IllegalArgumentException: 固定输入错误"))
    }

    /** 验证天、小时、分钟、秒和毫秒按精度顺序输出。 */
    @Test
    fun millis2FitTimeSpanFormatsAllUnitsAtRequestedPrecision() {
        assertEquals("1天1小时1分钟1秒1毫秒", DawnBridge.millis2FitTimeSpan(90_061_001L, 5))
        assertNull(DawnBridge.millis2FitTimeSpan(1000L, 0))
    }

    /** 验证 mdpi 下 dp 到 px 的换算结果。 */
    @Test
    fun dp2pxUsesMdpiMetrics() {
        assertEquals(12, DawnBridge.dp2px(12f))
    }

    /** 验证 mdpi 下 px 到 dp 的换算结果。 */
    @Test
    fun px2dpUsesMdpiMetrics() {
        assertEquals(12, DawnBridge.px2dp(12f))
    }

    /** 验证 mdpi 下 px 到 sp 的换算结果。 */
    @Test
    fun px2spUsesMdpiMetrics() {
        assertEquals(12, DawnBridge.px2sp(12f))
    }

    /** 验证 mdpi 下 sp 到 px 的换算结果。 */
    @Test
    fun sp2pxUsesMdpiMetrics() {
        assertEquals(12, DawnBridge.sp2px(12f))
    }

    /** 验证 JSON 输出保留键顺序和固定值。 */
    @Test
    fun toJsonPreservesInsertionOrderAndValues() {
        val value = linkedMapOf("name" to "Dawn", "count" to 83)

        assertEquals("""{"name":"Dawn","count":83}""", DawnBridge.toJson(value))
    }

    /** 验证反序列化保留参数化集合的元素和值。 */
    @Test
    fun fromJsonReadsParameterizedList() {
        val type = object : TypeToken<List<Int>>() {}.type
        val result: List<Int> = DawnBridge.fromJson("[3,8,13]", type)

        assertEquals(listOf(3, 8, 13), result)
    }

    /** 验证 Parcelable 字节往返保留矩形边界。 */
    @Test
    fun parcelableBridgeRoundTripsAndroidRect() {
        val expected = Rect(3, 8, 21, 34)
        val bytes = DawnBridge.parcelable2Bytes(expected)

        assertNotNull(bytes)
        val actual: Rect = DawnBridge.bytes2Parcelable(bytes, Rect.CREATOR)!!
        assertEquals(expected, actual)
    }

    /** 验证日志 Gson 输出缩进并保留 null 字段。 */
    @Test
    fun gson4LogUtilsFormatsAndSerializesNullFields() {
        val gson = DawnBridge.gson4LogUtils
        assertNotNull(gson)
        val value = linkedMapOf<String, Any?>("name" to "Dawn", "optional" to null)

        assertEquals(
            """{
  "name": "Dawn",
  "optional": null
}""",
            gson!!.toJson(value)
        )
    }

    /** 验证初始化时指定的调试标志可由公开属性读取。 */
    @Test
    fun isDebugReflectsExplicitInitializationFlag() {
        assertFalse(DawnBridge.isDebug)
    }

    /** 验证 API 28 下应用窗口宽度来自当前显示指标。 */
    @Test
    fun appScreenWidthMatchesMdpiWindowMetrics() {
        assertEquals(app.resources.displayMetrics.widthPixels, DawnBridge.appScreenWidth)
    }
}
