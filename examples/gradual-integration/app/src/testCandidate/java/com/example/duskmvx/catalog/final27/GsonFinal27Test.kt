package com.example.duskmvx.catalog.final27

import com.google.gson.FieldNamingPolicy
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import com.lzq.dawn.util.gson.GsonUtils
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.Reader
import java.io.StringReader
import java.lang.reflect.Type

/** Gson 示例使用的固定载荷，字段顺序即序列化顺序。 */
data class GsonFinal27Payload(val name: String, val count: Int)

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T16:40:12+08:00
 * @version 1.0.0
 * @description GsonUtils 解析、序列化、日志专用实例与全局委托各公开重载的外部消费者示例。
 *
 * 前置条件：Robolectric API 28 普通宿主（GsonUtils 通过 TextUtils 校验委托键，需 Android 运行时）；
 * GsonUtils 的默认实例为 serializeNulls + disableHtmlEscaping。
 * 限制：全局委托设置后无法清除，示例结束时以与默认实例同配置的 Gson 复位，避免影响同进程其他用例。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class GsonFinal27Test {
    private val json: String = "{\"name\":\"dusk\",\"count\":3}"
    private val listJson: String = "[{\"name\":\"dusk\",\"count\":3}]"
    private val listType: Type = object : TypeToken<List<GsonFinal27Payload>>() {}.type
    private val plainGson: Gson = GsonBuilder().create()

    /** 字符串 + Class 重载解析为载荷对象。 */
    @Test fun fromJsonTextWithClass() {
        val actual = GsonUtils.fromJson(json, GsonFinal27Payload::class.java)
        assertEquals(GsonFinal27Payload("dusk", 3), actual)
    }

    /** 字符串 + Type 重载解析为泛型列表。 */
    @Test fun fromJsonTextWithType() {
        val actual = GsonUtils.fromJson<List<GsonFinal27Payload>>(listJson, listType)
        assertEquals(listOf(GsonFinal27Payload("dusk", 3)), actual)
    }

    /** Reader + Class 重载解析为载荷对象。 */
    @Test fun fromJsonReaderWithClass() {
        val reader: Reader = StringReader(json)
        val actual = GsonUtils.fromJson(reader, GsonFinal27Payload::class.java)
        assertEquals(GsonFinal27Payload("dusk", 3), actual)
    }

    /** Reader + Type 重载解析为泛型列表。 */
    @Test fun fromJsonReaderWithType() {
        val reader: Reader = StringReader(listJson)
        val actual = GsonUtils.fromJson<List<GsonFinal27Payload>>(reader, listType)
        assertEquals(listOf(GsonFinal27Payload("dusk", 3)), actual)
    }

    /** 指定 Gson + 字符串 + Class 重载使用传入实例解析。 */
    @Test fun fromJsonWithGsonTextAndClass() {
        val actual = GsonUtils.fromJson(plainGson, json, GsonFinal27Payload::class.java)
        assertEquals(GsonFinal27Payload("dusk", 3), actual)
    }

    /** 指定 Gson + 字符串 + Type 重载使用传入实例解析泛型列表。 */
    @Test fun fromJsonWithGsonTextAndType() {
        val actual = GsonUtils.fromJson<List<GsonFinal27Payload>>(plainGson, listJson, listType)
        assertEquals(listOf(GsonFinal27Payload("dusk", 3)), actual)
    }

    /** 指定 Gson + Reader + Class 重载使用传入实例解析。 */
    @Test fun fromJsonWithGsonReaderAndClass() {
        val reader: Reader = StringReader(json)
        val actual = GsonUtils.fromJson(plainGson, reader, GsonFinal27Payload::class.java)
        assertEquals(GsonFinal27Payload("dusk", 3), actual)
    }

    /** 指定 Gson + Reader + Type 重载使用传入实例解析泛型列表。 */
    @Test fun fromJsonWithGsonReaderAndType() {
        val reader: Reader = StringReader(listJson)
        val actual = GsonUtils.fromJson<List<GsonFinal27Payload>>(plainGson, reader, listType)
        assertEquals(listOf(GsonFinal27Payload("dusk", 3)), actual)
    }

    /** 指定 Gson 序列化：未开启 serializeNulls 的实例省略空字段。 */
    @Test fun toJsonWithSuppliedGsonDropsNulls() {
        val actual = GsonUtils.toJson(plainGson, mapOf("name" to null, "count" to 3))
        assertEquals("{\"count\":3}", actual)
    }

    /** 按 Type 序列化泛型列表，字段顺序与声明一致。 */
    @Test fun toJsonWithTypeSerializesList() {
        val actual = GsonUtils.toJson(listOf(GsonFinal27Payload("dusk", 3)), listType)
        assertEquals(listJson, actual)
    }

    /** 日志专用实例开启美化输出并保留空值。 */
    @Test fun gsonForLogUtilsPrettyPrintsNulls() {
        val actual = GsonUtils.gson4LogUtils
        assertEquals("{\n  \"name\": null\n}", actual!!.toJson(mapOf("name" to null)))
    }

    /** 设置全局委托后，默认序列化改用委托实例的字段命名策略；结束时复位为默认同配置实例。 */
    @Test fun gsonDelegateReplacesDefaultSerialization() {
        val delegate: Gson = GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.UPPER_CAMEL_CASE).create()
        val payload = GsonFinal27Payload("dusk", 3)
        try {
            GsonUtils.setGsonDelegate(delegate)
            assertEquals(delegate.toJson(payload), GsonUtils.toJson(payload))
            assertEquals("{\"Name\":\"dusk\",\"Count\":3}", GsonUtils.toJson(payload))
        } finally {
            GsonUtils.setGsonDelegate(GsonBuilder().serializeNulls().disableHtmlEscaping().create())
        }
    }
}
