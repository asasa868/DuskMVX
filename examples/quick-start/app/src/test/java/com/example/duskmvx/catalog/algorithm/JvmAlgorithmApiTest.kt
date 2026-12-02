package com.example.duskmvx.catalog.algorithm

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.lzq.dawn.util.convert.ConvertUtils
import com.lzq.dawn.util.gson.GsonUtils
import com.lzq.dawn.util.reflect.ReflectUtils
import com.lzq.dawn.util.zip.ZipUtils
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.StringReader
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.zip.ZipFile

/**
 * @projectName DuskMVX 快速接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T00:00:00+08:00
 * @version 0.0.32
 * @description 验证公开转换、编码、JSON、反射和 ZIP API 的 JVM 用法。
 */
class JvmAlgorithmApiTest {
    @Test
    fun convertUtilsRoundTripsBitsHexAndTextBytes() {
        val bytes = byteArrayOf(65, 66)
        assertEquals("0100000101000010", ConvertUtils.bytes2Bits(bytes))
        assertArrayEquals(bytes, ConvertUtils.bits2Bytes("0100000101000010"))
        assertArrayEquals(byteArrayOf(0x02, 0xbf.toByte()), ConvertUtils.bits2Bytes("1010111111"))
        assertEquals("ff", ConvertUtils.int2HexString(255))
        assertEquals(255, ConvertUtils.hexString2Int("ff"))
        val mixedHex = byteArrayOf(0xab.toByte(), 0xcd.toByte())
        assertEquals("abcd", ConvertUtils.bytes2HexString(mixedHex, false))
        assertEquals("ABCD", ConvertUtils.bytes2HexString(mixedHex))
        assertArrayEquals(bytes, ConvertUtils.hexString2Bytes("4142"))
        assertArrayEquals(byteArrayOf(0x0a), ConvertUtils.hexString2Bytes("a"))
        assertArrayEquals(charArrayOf('A', 'B'), ConvertUtils.bytes2Chars(bytes))
        assertArrayEquals(bytes, ConvertUtils.chars2Bytes(charArrayOf('A', 'B')))
        assertNull(ConvertUtils.bytes2Chars(byteArrayOf()))
        assertNull(ConvertUtils.chars2Bytes(charArrayOf()))
        assertEquals("Aé", ConvertUtils.bytes2String("Aé".toByteArray(StandardCharsets.UTF_8), "UTF-8"))
        assertEquals("Aé", ConvertUtils.bytes2String("Aé".toByteArray(StandardCharsets.UTF_8), "UNSUPPORTED-CHARSET"))
        assertArrayEquals("Aé".toByteArray(StandardCharsets.UTF_8), ConvertUtils.string2Bytes("Aé", "UTF-8"))
        assertArrayEquals("Aé".toByteArray(StandardCharsets.UTF_8), ConvertUtils.string2Bytes("Aé", "  "))
        assertEquals("", ConvertUtils.bytes2Bits(null))
        assertArrayEquals(charArrayOf(0.toChar(), 127.toChar(), 255.toChar()), ConvertUtils.bytes2Chars(byteArrayOf(0, 127, -1)))
    }

    @Test
    fun convertUtilsStreamAndMemoryOperationsPreserveContent() {
        val content = "stream data".toByteArray(StandardCharsets.UTF_8)
        assertArrayEquals(content, ConvertUtils.inputStream2Bytes(ByteArrayInputStream(content)))
        assertEquals("stream data", ConvertUtils.inputStream2String(ByteArrayInputStream(content), "UTF-8"))
        val copied = ConvertUtils.input2OutputStream(ByteArrayInputStream(content))!!
        assertArrayEquals(content, ConvertUtils.outputStream2Bytes(copied))
        assertArrayEquals(content, ConvertUtils.output2InputStream(copied)?.readBytes())
        assertEquals("stream data", ConvertUtils.outputStream2String(copied, "UTF-8"))
        assertArrayEquals(content, ConvertUtils.outputStream2Bytes(ByteArrayOutputStream().apply { write(content) }))
        assertArrayEquals(content, ConvertUtils.bytes2InputStream(content)?.readBytes())
        assertEquals("stream data", ConvertUtils.string2InputStream("stream data", "UTF-8")?.readBytes()?.toString(StandardCharsets.UTF_8))
        assertArrayEquals(content, ConvertUtils.outputStream2Bytes(ConvertUtils.string2OutputStream("stream data", "UTF-8")))
        assertEquals("stream data", ConvertUtils.bytes2OutputStream(content)?.let { ConvertUtils.outputStream2String(it, "UTF-8") })
        assertEquals(2_048L, ConvertUtils.memorySize2Byte(2L, 1_024))
        assertEquals(2.0, ConvertUtils.byte2MemorySize(2_048L, 1_024), 0.0)
        assertEquals("1.00KB", ConvertUtils.byte2FitMemorySize(1_024L, 2))
        assertEquals("1.000KB", ConvertUtils.byte2FitMemorySize(1_024L))
        assertThrows(IllegalArgumentException::class.java) { ConvertUtils.byte2FitMemorySize(-1L, 2) }
        assertThrows(IllegalArgumentException::class.java) { ConvertUtils.byte2FitMemorySize(1L, -1) }
        assertEquals(60_000L, ConvertUtils.timeSpan2Millis(1L, 60_000))
        assertEquals(1L, ConvertUtils.millis2TimeSpan(60_000L, 60_000))
        assertEquals("1小时", ConvertUtils.millis2FitTimeSpan(3_600_000L, 2))
    }

    @Test
    fun inputStream2LinesReturnsTheFixedLinesForNormalUtf8Input() {
        assertEquals(
            listOf("a", "b"),
            ConvertUtils.inputStream2Lines(ByteArrayInputStream("a\nb".toByteArray()), "UTF-8"),
        )
    }

    @Test
    fun gsonUtilsSupportsClassAndParameterizedCollectionTypes() {
        val userJson = "{\"name\":\"Lin\",\"age\":3}"
        val user = GsonUtils.fromJson(userJson, User::class.java)
        assertEquals(User("Lin", 3), user)
        assertEquals(userJson, GsonUtils.toJson(user))
        assertEquals(userJson, GsonUtils.toJson(user, User::class.java))
        assertEquals(userJson, GsonUtils.toJson(Gson(), user, User::class.java))
        val listType = object : TypeToken<List<User>>() {}.type
        val listJson = "[{\"name\":\"Lin\",\"age\":3}]"
        val users = GsonUtils.fromJson<List<User>>(listJson, listType)
        assertEquals(listOf(User("Lin", 3)), users)
        assertEquals(listOf(User("Lin", 3)), GsonUtils.fromJson<List<User>>(listJson, GsonUtils.getListType(User::class.java)))
        assertEquals("{\"name\":\"Lin\",\"age\":3}", GsonUtils.toJson(Gson(), user))
        assertEquals(User("Lin", 3), GsonUtils.fromJson(Gson(), userJson, User::class.java))
        assertEquals(User("Lin", 3), GsonUtils.fromJson(StringReader(userJson), User::class.java))
        assertEquals(User("Lin", 3), GsonUtils.fromJson(Gson(), StringReader(userJson), User::class.java))
        assertEquals(listOf(User("Lin", 3)), GsonUtils.fromJson<List<User>>(StringReader(listJson), listType))
        assertEquals(listOf(User("Lin", 3)), GsonUtils.fromJson<List<User>>(Gson(), listJson, listType))
        assertEquals(listOf(User("Lin", 3)), GsonUtils.fromJson<List<User>>(Gson(), StringReader(listJson), listType))

        val setType = GsonUtils.getSetType(User::class.java)
        assertEquals(setOf(User("Lin", 3)), GsonUtils.fromJson<Set<User>>(listJson, setType))
        val mapType = GsonUtils.getMapType(String::class.java, User::class.java)
        assertEquals(mapOf("user" to User("Lin", 3)), GsonUtils.fromJson<Map<String, User>>("{\"user\":$userJson}", mapType))
        val arrayType = GsonUtils.getArrayType(User::class.java)
        assertArrayEquals(arrayOf(User("Lin", 3)), GsonUtils.fromJson<Array<User>>(listJson, arrayType))
        val listFromParameterizedType = GsonUtils.getType(List::class.java, User::class.java)
        assertEquals(listOf(User("Lin", 3)), GsonUtils.fromJson<List<User>>(listJson, listFromParameterizedType))
        assertTrue(GsonUtils.gson4LogUtils?.toJson(user)?.contains("name") == true)
        assertThrows(com.google.gson.JsonSyntaxException::class.java) {
            GsonUtils.fromJson("{bad json", User::class.java)
        }
    }

    @Test
    fun reflectUtilsCallsPublicMembersAndReportsValueTypes() {
        val target = ReflectTarget("before")
        val wrapped = ReflectUtils.reflect(target)
        assertEquals("before", wrapped.field("label").get(String::class.java))
        wrapped.field("label", "after")
        assertEquals("after", target.label)
        assertEquals("after:sample", wrapped.method("describe", "sample").get(String::class.java))
        assertTrue(wrapped.equals(ReflectUtils.reflect(target)))
        assertEquals(target.hashCode(), wrapped.hashCode())
        assertEquals(target.toString(), wrapped.toString())
        assertNotNull(ReflectUtils.reflect(ReflectTarget::class.java).newInstance().get(ReflectTarget::class.java))
    }

    @Test
    fun zipUtilsCreatesAndReadsArchivesOnlyInsideItsTemporaryRoot() {
        val root = Files.createTempDirectory("DuskMVX-task27-algorithm-zip-").toFile()
        println("本组 ZIP 测试临时目录：" + root.canonicalPath)
        try {
            val source = File(root, "source")
            assertTrue(source.mkdir())
            val payload = File(source, "note.txt")
            payload.writeText("private test payload", StandardCharsets.UTF_8)
            val archive = File(root, "example.zip")
            assertTrue(ZipUtils.zipFile(payload, archive))
            ZipFile(archive).use { zip ->
                assertEquals("private test payload", zip.getInputStream(zip.getEntry("note.txt")).bufferedReader().use { it.readText() })
            }
            assertEquals(listOf("note.txt"), ZipUtils.getFilesPath(archive)?.map { File(it).name })
            val extracted = File(root, "extracted")
            assertTrue(extracted.mkdir())
            val extractedFiles = ZipUtils.unzipFile(archive, extracted)
            assertEquals("private test payload", File(extracted, "note.txt").readText(StandardCharsets.UTF_8))
            assertEquals(1, extractedFiles?.size)
            assertEquals(extracted.canonicalFile, extractedFiles?.singleOrNull()?.parentFile?.canonicalFile)
        } finally {
            root.deleteRecursively()
        }
        assertFalse(root.exists())
    }

    /**
     * @projectName DuskMVX 快速接入示例
     * @author DuskMVX 示例
     * @date 2026-11-29T00:00:00+08:00
     * @version 0.0.32
     * @description Gson 示例使用的本地用户值对象。
     */
    private data class User(val name: String, val age: Int)

    /**
     * @projectName DuskMVX 快速接入示例
     * @author DuskMVX 示例
     * @date 2026-11-29T00:00:00+08:00
     * @version 0.0.32
     * @description 反射示例使用的本地可控对象。
     */
    private class ReflectTarget(var label: String = "default") {
        fun describe(value: String): String = "$label:$value"
    }
}
