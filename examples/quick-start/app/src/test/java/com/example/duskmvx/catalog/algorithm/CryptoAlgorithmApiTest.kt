package com.example.duskmvx.catalog.algorithm

import com.lzq.dawn.util.encrypt.EncryptUtils
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.io.File
import java.nio.file.Files

/**
 * 用 RFC 1319、RFC 2202、RFC 4231 与 FIPS 180-4 固定向量验证发布版摘要和 HMAC API。
 * 每种算法单独处理提供者缺失情形；文件摘要使用专属临时文件并清理。
 */
class CryptoAlgorithmApiTest {
    @Test
    fun md5FileOverloadsMatchTheFixedAbcVectorAndCleanTheirTemporaryFile() {
        val root = Files.createTempDirectory("DuskMVX-task27-digest-").toFile()
        try {
            val input = File(root, "payload.bin").apply {
                writeBytes("abc".toByteArray(StandardCharsets.US_ASCII))
            }
            val expected = "900150983CD24FB0D6963F7D28E17F72"
            assertEquals(expected, EncryptUtils.encryptMD5File2String(input))
            assertEquals(expected, EncryptUtils.encryptMD5File2String(input.path))
            assertArrayEquals(hexToBytes(expected), EncryptUtils.encryptMD5File(input))
            assertArrayEquals(hexToBytes(expected), EncryptUtils.encryptMD5File(input.path))
        } finally {
            root.deleteRecursively()
        }
        assertFalse(root.exists())
    }

    @Test
    fun md2MatchesRfc1319VectorForStringAndByteOverloads() {
        val expected = "DA853B0D3F88D99B30283A69E6DED6BB"
        val input = "abc"
        val inputBytes = input.toByteArray(StandardCharsets.US_ASCII)
        assertEquals(expected, EncryptUtils.encryptMD2ToString(input))
        assertEquals(expected, EncryptUtils.encryptMD2ToString(inputBytes))
        assertArrayEquals(hexToBytes(expected), EncryptUtils.encryptMD2(inputBytes))
    }

    @Test
    fun sha224MatchesFipsVectorForStringAndByteOverloads() {
        val expected = "23097D223405D8228642A477BDA255B32AADBCE4BDA0B3F7E36C9DA7"
        val input = "abc"
        val inputBytes = input.toByteArray(StandardCharsets.US_ASCII)
        assertEquals(expected, EncryptUtils.encryptSHA224ToString(input))
        assertEquals(expected, EncryptUtils.encryptSHA224ToString(inputBytes))
        assertArrayEquals(hexToBytes(expected), EncryptUtils.encryptSHA224(inputBytes))
    }

    @Test
    fun sha384MatchesFipsVectorForStringAndByteOverloads() {
        val expected =
            "CB00753F45A35E8BB5A03D699AC65007272C32AB0EDED1631A8B605A43FF5BED" +
                "8086072BA1E7CC2358BAECA134C825A7"
        val input = "abc"
        val inputBytes = input.toByteArray(StandardCharsets.US_ASCII)
        assertEquals(expected, EncryptUtils.encryptSHA384ToString(input))
        assertEquals(expected, EncryptUtils.encryptSHA384ToString(inputBytes))
        assertArrayEquals(hexToBytes(expected), EncryptUtils.encryptSHA384(inputBytes))
    }

    @Test
    fun sha512MatchesFipsVectorForStringAndByteOverloads() {
        val expected =
            "DDAF35A193617ABACC417349AE20413112E6FA4E89A97EA20A9EEEE64B55D39A" +
                "2192992A274FC1A836BA3C23A3FEEBBD454D4423643CE80E2A9AC94FA54CA49F"
        val input = "abc"
        val inputBytes = input.toByteArray(StandardCharsets.US_ASCII)
        assertEquals(expected, EncryptUtils.encryptSHA512ToString(input))
        assertEquals(expected, EncryptUtils.encryptSHA512ToString(inputBytes))
        assertArrayEquals(hexToBytes(expected), EncryptUtils.encryptSHA512(inputBytes))
    }

    @Test
    fun hmacMd5MatchesRfc2202VectorForStringAndByteOverloads() {
        val expected = "9294727A3638BB1C13F48EF8158BFC9D"
        val data = "Hi There"
        val dataBytes = data.toByteArray(StandardCharsets.US_ASCII)
        val keyBytes = ByteArray(16) { 0x0b.toByte() }
        val keyText = String(keyBytes, StandardCharsets.ISO_8859_1)
        assertEquals(expected, EncryptUtils.encryptHmacMD5ToString(data, keyText))
        assertEquals(expected, EncryptUtils.encryptHmacMD5ToString(dataBytes, keyBytes))
        assertArrayEquals(hexToBytes(expected), EncryptUtils.encryptHmacMD5(dataBytes, keyBytes))
    }

    @Test
    fun hmacSha1MatchesRfc2202VectorForStringAndByteOverloads() {
        val expected = "B617318655057264E28BC0B6FB378C8EF146BE00"
        val data = "Hi There"
        val dataBytes = data.toByteArray(StandardCharsets.US_ASCII)
        val keyBytes = ByteArray(20) { 0x0b.toByte() }
        val keyText = String(keyBytes, StandardCharsets.ISO_8859_1)
        assertEquals(expected, EncryptUtils.encryptHmacSHA1ToString(data, keyText))
        assertEquals(expected, EncryptUtils.encryptHmacSHA1ToString(dataBytes, keyBytes))
        assertArrayEquals(hexToBytes(expected), EncryptUtils.encryptHmacSHA1(dataBytes, keyBytes))
    }

    @Test
    fun hmacSha224MatchesRfc4231VectorForStringAndByteOverloads() {
        val expected = "896FB1128ABBDF196832107CD49DF33F47B4B1169912BA4F53684B22"
        val data = "Hi There"
        val dataBytes = data.toByteArray(StandardCharsets.US_ASCII)
        val keyBytes = ByteArray(20) { 0x0b.toByte() }
        val keyText = String(keyBytes, StandardCharsets.ISO_8859_1)
        assertEquals(expected, EncryptUtils.encryptHmacSHA224ToString(data, keyText))
        assertEquals(expected, EncryptUtils.encryptHmacSHA224ToString(dataBytes, keyBytes))
        assertArrayEquals(hexToBytes(expected), EncryptUtils.encryptHmacSHA224(dataBytes, keyBytes))
    }

    @Test
    fun hmacSha256MatchesRfc4231VectorForStringAndByteOverloads() {
        val expected = "B0344C61D8DB38535CA8AFCEAF0BF12B881DC200C9833DA726E9376C2E32CFF7"
        val data = "Hi There"
        val dataBytes = data.toByteArray(StandardCharsets.US_ASCII)
        val keyBytes = ByteArray(20) { 0x0b.toByte() }
        val keyText = String(keyBytes, StandardCharsets.ISO_8859_1)
        assertEquals(expected, EncryptUtils.encryptHmacSHA256ToString(data, keyText))
        assertEquals(expected, EncryptUtils.encryptHmacSHA256ToString(dataBytes, keyBytes))
        assertArrayEquals(hexToBytes(expected), EncryptUtils.encryptHmacSHA256(dataBytes, keyBytes))
    }

    @Test
    fun hmacSha384MatchesRfc4231VectorForStringAndByteOverloads() {
        val expected =
            "AFD03944D84895626B0825F4AB46907F15F9DADBE4101EC682AA034C7CEBC59C" +
                "FAEA9EA9076EDE7F4AF152E8B2FA9CB6"
        val data = "Hi There"
        val dataBytes = data.toByteArray(StandardCharsets.US_ASCII)
        val keyBytes = ByteArray(20) { 0x0b.toByte() }
        val keyText = String(keyBytes, StandardCharsets.ISO_8859_1)
        assertEquals(expected, EncryptUtils.encryptHmacSHA384ToString(data, keyText))
        assertEquals(expected, EncryptUtils.encryptHmacSHA384ToString(dataBytes, keyBytes))
        assertArrayEquals(hexToBytes(expected), EncryptUtils.encryptHmacSHA384(dataBytes, keyBytes))
    }

    @Test
    fun hmacSha512MatchesRfc4231VectorForStringAndByteOverloads() {
        val expected =
            "87AA7CDEA5EF619D4FF0B4241A1D6CB02379F4E2CE4EC2787AD0B30545E17CDE" +
                "DAA833B7D6B8A702038B274EAEA3F4E4BE9D914EEB61F1702E696C203A126854"
        val data = "Hi There"
        val dataBytes = data.toByteArray(StandardCharsets.US_ASCII)
        val keyBytes = ByteArray(20) { 0x0b.toByte() }
        val keyText = String(keyBytes, StandardCharsets.ISO_8859_1)
        assertEquals(expected, EncryptUtils.encryptHmacSHA512ToString(data, keyText))
        assertEquals(expected, EncryptUtils.encryptHmacSHA512ToString(dataBytes, keyBytes))
        assertArrayEquals(hexToBytes(expected), EncryptUtils.encryptHmacSHA512(dataBytes, keyBytes))
    }

    private fun hexToBytes(hex: String): ByteArray = ByteArray(hex.length / 2) { index ->
        hex.substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }
}
