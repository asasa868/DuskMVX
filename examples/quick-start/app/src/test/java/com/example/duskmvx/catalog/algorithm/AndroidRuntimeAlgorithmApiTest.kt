package com.example.duskmvx.catalog.algorithm

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import com.example.duskmvx.quickstart.QuickStartApplication
import com.example.duskmvx.quickstart.R
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.convert.ConvertUtils
import com.lzq.dawn.util.encode.EncodeUtils
import com.lzq.dawn.util.gson.GsonUtils
import com.lzq.dawn.util.string.StringUtils
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.nio.charset.StandardCharsets

/**
 * @projectName DuskMVX 快速接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T00:00:00+08:00
 * @version 0.0.32
 * @description 通过 Robolectric 验证需要资源或 Android 框架类型的公开转换 API。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = QuickStartApplication::class, qualifiers = "mdpi")
class AndroidRuntimeAlgorithmApiTest {
    @Before
    fun initializeFrameworkWithRobolectricApplication() {
        DawnBridge.init(RuntimeEnvironment.getApplication(), false)
    }

    @Test
    fun stringResourceOverloadsUseApplicationResourcesAndFormatArguments() {
        assertEquals("DuskMVX 快速开始", StringUtils.getString(R.string.quick_start_app_label))
        assertEquals("DuskMVX 已初始化：ready", StringUtils.getString(R.string.quick_start_welcome, "ready"))
        assertArrayEquals(arrayOf("Application", "Activity"), StringUtils.getStringArray(R.array.quick_start_steps))
    }

    @Test
    fun bitmapAndDrawableConversionsPreserveDimensionsAndColor() {
        val source = Bitmap.createBitmap(2, 3, Bitmap.Config.ARGB_8888).apply {
            setPixel(0, 0, Color.RED)
        }
        val png = ConvertUtils.bitmap2Bytes(source, Bitmap.CompressFormat.PNG, 100)!!
        val decoded = ConvertUtils.bytes2Bitmap(png)!!
        assertEquals(2, decoded.width)
        assertEquals(3, decoded.height)
        assertEquals(Color.RED, decoded.getPixel(0, 0))

        val drawable = ConvertUtils.bitmap2Drawable(decoded)!!
        val fromDrawable = ConvertUtils.drawable2Bitmap(drawable)!!
        assertEquals(Color.RED, fromDrawable.getPixel(0, 0))
        val drawableBytes = ConvertUtils.drawable2Bytes(drawable, Bitmap.CompressFormat.PNG, 100)!!
        assertEquals(2, ConvertUtils.bytes2Drawable(drawableBytes)!!.intrinsicWidth)
        assertTrue(ConvertUtils.bitmap2Bytes(source)!!.isNotEmpty())
        assertTrue(ConvertUtils.drawable2Bytes(drawable)!!.isNotEmpty())
    }

    @Test
    fun parcelableAndJsonByteConversionsRoundTripValues() {
        val intent = Intent().putExtra("count", 7)
        val parcelBytes = ConvertUtils.parcelable2Bytes(intent)!!
        val restored = ConvertUtils.bytes2Parcelable(parcelBytes, Intent.CREATOR)!!
        assertEquals(7, restored.getIntExtra("count", -1))

        val jsonObject = JSONObject().put("name", "Lin").put("active", true)
        val objectBytes = ConvertUtils.jsonObject2Bytes(jsonObject)!!
        assertEquals("Lin", ConvertUtils.bytes2JSONObject(objectBytes)!!.getString("name"))
        val jsonArray = JSONArray().put("a").put("b")
        val arrayBytes = ConvertUtils.jsonArray2Bytes(jsonArray)!!
        assertEquals("b", ConvertUtils.bytes2JSONArray(arrayBytes)!!.getString(1))
        assertTrue(String(objectBytes, StandardCharsets.UTF_8).contains("\"active\":true"))
    }

    @Test
    fun densityConversionsUseTheDocumentedSystemMetrics() {
        assertEquals(2, ConvertUtils.dp2px(2f))
        assertEquals(2, ConvertUtils.px2dp(2f))
        assertEquals(2, ConvertUtils.sp2px(2f))
        assertEquals(2, ConvertUtils.px2sp(2f))
    }

    @Test
    fun encodeUtilsUsesStandardUrlBase64HtmlAndBinaryRepresentations() {
        assertEquals("a+b", EncodeUtils.urlEncode("a b", "UTF-8"))
        assertEquals("a b", EncodeUtils.urlDecode("a%20b", "UTF-8"))
        assertEquals("a+b", EncodeUtils.urlEncode("a b"))
        assertEquals("a b", EncodeUtils.urlDecode("a%20b"))
        val payload = "hello".toByteArray(StandardCharsets.UTF_8)
        assertArrayEquals("aGVsbG8=".toByteArray(StandardCharsets.UTF_8), EncodeUtils.base64Encode("hello"))
        assertArrayEquals("aGVsbG8=".toByteArray(StandardCharsets.UTF_8), EncodeUtils.base64Encode(payload))
        assertEquals("aGVsbG8=", EncodeUtils.base64Encode2String(payload))
        assertArrayEquals(payload, EncodeUtils.base64Decode("aGVsbG8="))
        assertArrayEquals(payload, EncodeUtils.base64Decode(EncodeUtils.base64Encode(payload)))
        assertEquals("&lt;p&gt;&lt;&amp;&gt;&lt;/p&gt;", EncodeUtils.htmlEncode("<p><&></p>"))
        assertEquals("<p><&></p>", EncodeUtils.htmlDecode("&lt;p&gt;&lt;&amp;&gt;&lt;/p&gt;").toString())
        assertEquals("1100001", EncodeUtils.binaryEncode("a"))
        assertEquals("a", EncodeUtils.binaryDecode("1100001"))
    }

    @Test
    fun gsonNamedInstancesCanBeConfiguredWithoutReplacingTheGlobalDelegate() {
        val key = "com.example.duskmvx.catalog.algorithm.named-gson"
        val configured = com.google.gson.Gson()
        GsonUtils.setGson(key, configured)
        assertTrue(GsonUtils.getGson(key) === configured)
        GsonUtils.setGson(key, null)
        assertTrue(GsonUtils.getGson(key) === configured)
        GsonUtils.setGson("", configured)
        assertTrue(GsonUtils.getGson("") == null)
    }
}
