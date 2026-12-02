package com.example.duskmvx.catalog.final27

import com.lzq.dawn.util.encrypt.EncryptUtils
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.security.MessageDigest

/** 把字节数组转成小写十六进制，便于核对字节型重载。 */
private fun hexOf(bytes: ByteArray?): String = bytes!!.joinToString("") { "%02x".format(it) }

/** 测试统一使用的 UTF-8 字节。 */
private fun utf8(text: String): ByteArray = text.toByteArray(Charsets.UTF_8)

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T19:20:00+08:00
 * @version 1.0.0
 * @description EncryptUtils 摘要（MD2/MD5/SHA 系列）、HMAC（MD5/SHA 系列）、带盐拼接与通用 hashTemplate 的全部未覆盖重载示例。
 *
 * 前置条件：纯 JVM 环境；固定向量取自 RFC 1319、RFC 1321、FIPS 180 与 RFC 4231 第一组。
 * 限制：只验证标准算法向量，不涵盖 DES/AES/RSA 等已有示例覆盖的分支；字符串重载按框架约定返回大写十六进制。
 */
class EncryptRemainingFinal27Test {
    private val rfc4231Key = ByteArray(20) { 0x0b }
    private val rfc4231Data = utf8("Hi There")
    private val abc = utf8("abc")

    @Test fun md2OverloadsMatchRfc1319() {
        assertEquals("da853b0d3f88d99b30283a69e6ded6bb", hexOf(EncryptUtils.encryptMD2(abc)))
        assertEquals("DA853B0D3F88D99B30283A69E6DED6BB", EncryptUtils.encryptMD2ToString("abc"))
        assertEquals("DA853B0D3F88D99B30283A69E6DED6BB", EncryptUtils.encryptMD2ToString(abc))
    }

    @Test fun saltedMd5MatchesDigestOfConcatenation() {
        val expected = MessageDigest.getInstance("MD5").digest(utf8("abc").plus(utf8("salt")))
        assertEquals(hexOf(expected).uppercase(), EncryptUtils.encryptMD5ToString(abc, utf8("salt")))
    }

    @Test fun sha1OverloadsMatchFips180() {
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", hexOf(EncryptUtils.encryptSHA1(abc)))
        assertEquals("A9993E364706816ABA3E25717850C26C9CD0D89D", EncryptUtils.encryptSHA1ToString(abc))
    }

    @Test fun sha224OverloadsMatchFips180() {
        assertEquals("23097d223405d8228642a477bda255b32aadbce4bda0b3f7e36c9da7", hexOf(EncryptUtils.encryptSHA224(abc)))
        assertEquals("23097D223405D8228642A477BDA255B32AADBCE4BDA0B3F7E36C9DA7", EncryptUtils.encryptSHA224ToString("abc"))
        assertEquals("23097D223405D8228642A477BDA255B32AADBCE4BDA0B3F7E36C9DA7", EncryptUtils.encryptSHA224ToString(abc))
    }

    @Test fun sha256StringOverloadMatchesFips180() {
        assertEquals("BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD", EncryptUtils.encryptSHA256ToString(abc))
    }

    @Test fun sha384OverloadsMatchFips180() {
        val expected = "CB00753F45A35E8BB5A03D699AC65007272C32AB0EDED1631A8B605A43FF5BED8086072BA1E7CC2358BAECA134C825A7"
        assertEquals(expected.lowercase(), hexOf(EncryptUtils.encryptSHA384(abc)))
        assertEquals(expected, EncryptUtils.encryptSHA384ToString("abc"))
        assertEquals(expected, EncryptUtils.encryptSHA384ToString(abc))
    }

    @Test fun sha512OverloadsMatchFips180() {
        val expected = "DDAF35A193617ABACC417349AE20413112E6FA4E89A97EA20A9EEEE64B55D39A" +
            "2192992A274FC1A836BA3C23A3FEEBBD454D4423643CE80E2A9AC94FA54CA49F"
        assertEquals(expected.lowercase(), hexOf(EncryptUtils.encryptSHA512(abc)))
        assertEquals(expected, EncryptUtils.encryptSHA512ToString("abc"))
        assertEquals(expected, EncryptUtils.encryptSHA512ToString(abc))
    }

    @Test fun hmacMd5OverloadsMatchRfc4231CaseOne() {
        val expected = "5CCEC34EA9656392457FA1AC27F08FBC"
        assertEquals(expected.lowercase(), hexOf(EncryptUtils.encryptHmacMD5(rfc4231Data, rfc4231Key)))
        assertEquals(expected, EncryptUtils.encryptHmacMD5ToString(rfc4231Data, rfc4231Key))
        assertEquals(expected, EncryptUtils.encryptHmacMD5ToString("Hi There", String(rfc4231Key)))
    }

    @Test fun hmacSha1OverloadsMatchRfc4231CaseOne() {
        val expected = "B617318655057264E28BC0B6FB378C8EF146BE00"
        assertEquals(expected.lowercase(), hexOf(EncryptUtils.encryptHmacSHA1(rfc4231Data, rfc4231Key)))
        assertEquals(expected, EncryptUtils.encryptHmacSHA1ToString(rfc4231Data, rfc4231Key))
        assertEquals(expected, EncryptUtils.encryptHmacSHA1ToString("Hi There", String(rfc4231Key)))
    }

    @Test fun hmacSha224OverloadsMatchRfc4231CaseOne() {
        val expected = "896FB1128ABBDF196832107CD49DF33F47B4B1169912BA4F53684B22"
        assertEquals(expected.lowercase(), hexOf(EncryptUtils.encryptHmacSHA224(rfc4231Data, rfc4231Key)))
        assertEquals(expected, EncryptUtils.encryptHmacSHA224ToString(rfc4231Data, rfc4231Key))
        assertEquals(expected, EncryptUtils.encryptHmacSHA224ToString("Hi There", String(rfc4231Key)))
    }

    @Test fun hmacSha256OverloadsMatchRfc4231CaseOne() {
        val expected = "B0344C61D8DB38535CA8AFCEAF0BF12B881DC200C9833DA726E9376C2E32CFF7"
        assertEquals(expected.lowercase(), hexOf(EncryptUtils.encryptHmacSHA256(rfc4231Data, rfc4231Key)))
        assertEquals(expected, EncryptUtils.encryptHmacSHA256ToString(rfc4231Data, rfc4231Key))
        assertEquals(expected, EncryptUtils.encryptHmacSHA256ToString("Hi There", String(rfc4231Key)))
    }

    @Test fun hmacSha384OverloadsMatchRfc4231CaseOne() {
        val expected = "AFD03944D84895626B0825F4AB46907F15F9DADBE4101EC682AA034C7CEBC59C" +
            "FAEA9EA9076EDE7F4AF152E8B2FA9CB6"
        assertEquals(expected.lowercase(), hexOf(EncryptUtils.encryptHmacSHA384(rfc4231Data, rfc4231Key)))
        assertEquals(expected, EncryptUtils.encryptHmacSHA384ToString(rfc4231Data, rfc4231Key))
        assertEquals(expected, EncryptUtils.encryptHmacSHA384ToString("Hi There", String(rfc4231Key)))
    }

    @Test fun hmacSha512OverloadsMatchRfc4231CaseOne() {
        val expected = "87AA7CDEA5EF619D4FF0B4241A1D6CB02379F4E2CE4EC2787AD0B30545E17CDE" +
            "DAA833B7D6B8A702038B274EAEA3F4E4BE9D914EEB61F1702E696C203A126854"
        assertEquals(expected.lowercase(), hexOf(EncryptUtils.encryptHmacSHA512(rfc4231Data, rfc4231Key)))
        assertEquals(expected, EncryptUtils.encryptHmacSHA512ToString(rfc4231Data, rfc4231Key))
        assertEquals(expected, EncryptUtils.encryptHmacSHA512ToString("Hi There", String(rfc4231Key)))
    }

    @Test fun hashTemplateMatchesPlatformSha1() {
        val expected = MessageDigest.getInstance("SHA-1").digest(abc)
        assertArrayEquals(expected, EncryptUtils.hashTemplate(abc, "SHA-1"))
    }
}
