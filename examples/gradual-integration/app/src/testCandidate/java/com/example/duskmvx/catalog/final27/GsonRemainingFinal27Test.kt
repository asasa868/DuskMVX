package com.example.duskmvx.catalog.final27

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import android.app.Application
import com.lzq.dawn.util.gson.GsonUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.StringReader
import java.lang.reflect.Type

/** Gson 转换使用的样例数据。 */
data class GsonSample(val name: String, val count: Int)

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T19:10:00+08:00
 * @version 1.0.0
 * @description GsonUtils 带 Gson 实例、Reader、Class 与 Type 的全部反序列化重载，以及委托设置与日志专用实例的外部消费者示例。
 *
 * 前置条件：样例类型只含字符串与整数；Type 由 TypeToken 取得。
 * 限制：委托设置为进程级状态，用例结束恢复为标准 Gson，避免影响其他用例。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class GsonRemainingFinal27Test {
    private val json = "{\"name\":\"dusk\",\"count\":2}"

    @Test fun toJsonWithExplicitGsonSerializesFields() {
        assertEquals("{\"name\":\"dusk\",\"count\":2}", GsonUtils.toJson(Gson(), GsonSample("dusk", 2)))
    }

    @Test fun toJsonWithExplicitTypeSerializesFields() {
        assertEquals("{\"name\":\"dusk\",\"count\":2}", GsonUtils.toJson(GsonSample("dusk", 2), GsonSample::class.java))
    }

    @Test fun fromJsonWithGsonAndClassReadsFields() {
        val sample = GsonUtils.fromJson(Gson(), json, GsonSample::class.java)
        assertEquals("dusk", sample.name)
        assertEquals(2, sample.count)
    }

    @Test fun fromJsonWithGsonAndTypeReadsFields() {
        val type: Type = object : TypeToken<GsonSample>() {}.type
        val sample: GsonSample = GsonUtils.fromJson(Gson(), json, type)
        assertEquals(2, sample.count)
    }

    @Test fun fromJsonWithReaderAndClassReadsFields() {
        val sample = GsonUtils.fromJson(StringReader(json), GsonSample::class.java)
        assertEquals("dusk", sample.name)
    }

    @Test fun fromJsonWithReaderAndTypeReadsFields() {
        val type: Type = object : TypeToken<GsonSample>() {}.type
        val sample: GsonSample = GsonUtils.fromJson(StringReader(json), type)
        assertEquals("dusk", sample.name)
    }

    @Test fun fromJsonWithGsonReaderAndClassReadsFields() {
        val sample = GsonUtils.fromJson(Gson(), StringReader(json), GsonSample::class.java)
        assertEquals(2, sample.count)
    }

    @Test fun fromJsonWithGsonReaderAndTypeReadsFields() {
        val type: Type = object : TypeToken<GsonSample>() {}.type
        val sample: GsonSample = GsonUtils.fromJson(Gson(), StringReader(json), type)
        assertEquals(2, sample.count)
    }

    @Test fun delegateGsonIsUsedByDefaultEntryPoints() {
        GsonUtils.setGsonDelegate(GsonBuilder().serializeNulls().create())
        try {
            assertTrue(GsonUtils.toJson(mapOf("missing" to null)).contains("\"missing\":null"))
        } finally {
            GsonUtils.setGsonDelegate(Gson())
        }
    }

    @Test fun logGsonInstanceIsAvailable() {
        assertNotNull(GsonUtils.gson4LogUtils)
    }
}
