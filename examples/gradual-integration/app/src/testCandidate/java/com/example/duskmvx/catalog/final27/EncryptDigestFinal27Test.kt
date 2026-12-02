package com.example.duskmvx.catalog.final27

import com.lzq.dawn.util.encrypt.EncryptUtils
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T15:57:04+08:00
 * @version 1.0.0
 * @description EncryptUtils 摘要类（MD2/MD5 文件与加盐/SHA 系列/hashTemplate）公开重载的外部消费者示例。
 *
 * 输入固定为 ASCII “abc”（FIPS 180 / RFC 1319 / RFC 1321 向量），文件重载使用 JUnit 临时目录中的固定内容；
 * 每个测试方法只调用一个重载并逐位比较；空输入或不存在路径的失败边界在同一方法内断言。
 */
class EncryptDigestFinal27Test {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val abcBytes: ByteArray = "abc".toByteArray(Charsets.US_ASCII)
    private val abcText: String = "abc"

    /** 把固定十六进制向量还原为字节，仅用于构造期望值。 */
    private fun hex(text: String): ByteArray =
        ByteArray(text.length / 2) { index -> text.substring(index * 2, index * 2 + 2).toInt(16).toByte() }

    /** 在临时目录写入固定内容，供文件摘要重载读取。 */
    private fun payloadFile(): File =
        temporaryFolder.newFile("payload.bin").apply { writeBytes("dusk-file-payload".toByteArray(Charsets.US_ASCII)) }

    /** MD2 字节重载返回 RFC 1319 “abc” 原始摘要；空输入返回 null。 */
    @Test fun md2BytesReturnsRfcDigest() {
        val actual = EncryptUtils.encryptMD2(abcBytes)
        assertArrayEquals(hex(MD2_ABC), actual)
        assertNull(EncryptUtils.encryptMD2(ByteArray(0)))
    }

    /** MD2 字符串重载输出大写十六进制。 */
    @Test fun md2StringReturnsUpperHex() {
        val actual = EncryptUtils.encryptMD2ToString(abcText)
        assertEquals(MD2_ABC, actual)
    }

    /** MD2 字节转字符串重载输出大写十六进制。 */
    @Test fun md2BytesToStringReturnsUpperHex() {
        val actual = EncryptUtils.encryptMD2ToString(abcBytes)
        assertEquals(MD2_ABC, actual)
    }

    /** MD5 文件重载读取文件全部字节；null 文件返回 null。 */
    @Test fun md5FileReturnsDigestOfContent() {
        val file: File = payloadFile()
        val actual = EncryptUtils.encryptMD5File(file)
        assertArrayEquals(hex(MD5_PAYLOAD), actual)
        assertNull(EncryptUtils.encryptMD5File(null as File?))
    }

    /** MD5 文件路径重载与文件重载同值；空白路径返回 null。 */
    @Test fun md5FilePathReturnsDigestOfContent() {
        val path: String = payloadFile().absolutePath
        val actual = EncryptUtils.encryptMD5File(path)
        assertArrayEquals(hex(MD5_PAYLOAD), actual)
        assertNull(EncryptUtils.encryptMD5File(" "))
    }

    /** MD5 文件转字符串重载输出大写十六进制。 */
    @Test fun md5FileToStringReturnsUpperHex() {
        val file: File = payloadFile()
        val actual = EncryptUtils.encryptMD5File2String(file)
        assertEquals(MD5_PAYLOAD, actual)
    }

    /** MD5 文件路径转字符串重载输出大写十六进制；不存在的文件返回空串。 */
    @Test fun md5FilePathToStringReturnsUpperHex() {
        val path: String = payloadFile().absolutePath
        val actual = EncryptUtils.encryptMD5File2String(path)
        assertEquals(MD5_PAYLOAD, actual)
        assertEquals("", EncryptUtils.encryptMD5File2String(File(temporaryFolder.root, "absent.bin").absolutePath))
    }

    /** MD5 字节加盐重载对 data+salt 拼接求摘要（abc+def）。 */
    @Test fun md5BytesWithSaltDigestsConcatenation() {
        val salt: ByteArray = "def".toByteArray(Charsets.US_ASCII)
        val actual = EncryptUtils.encryptMD5ToString(abcBytes, salt)
        assertEquals(MD5_ABCDEF, actual)
    }

    /** SHA1 字节重载返回 FIPS 180 “abc” 原始摘要。 */
    @Test fun sha1BytesReturnsFipsDigest() {
        val actual = EncryptUtils.encryptSHA1(abcBytes)
        assertArrayEquals(hex(SHA1_ABC), actual)
    }

    /** SHA1 字节转字符串重载输出大写十六进制。 */
    @Test fun sha1BytesToStringReturnsUpperHex() {
        val actual = EncryptUtils.encryptSHA1ToString(abcBytes)
        assertEquals(SHA1_ABC, actual)
    }

    /** SHA224 字节重载返回 FIPS 180 “abc” 原始摘要。 */
    @Test fun sha224BytesReturnsFipsDigest() {
        val actual = EncryptUtils.encryptSHA224(abcBytes)
        assertArrayEquals(hex(SHA224_ABC), actual)
    }

    /** SHA224 字符串重载输出大写十六进制。 */
    @Test fun sha224StringReturnsUpperHex() {
        val actual = EncryptUtils.encryptSHA224ToString(abcText)
        assertEquals(SHA224_ABC, actual)
    }

    /** SHA224 字节转字符串重载输出大写十六进制。 */
    @Test fun sha224BytesToStringReturnsUpperHex() {
        val actual = EncryptUtils.encryptSHA224ToString(abcBytes)
        assertEquals(SHA224_ABC, actual)
    }

    /** SHA256 字节转字符串重载输出大写十六进制。 */
    @Test fun sha256BytesToStringReturnsUpperHex() {
        val actual = EncryptUtils.encryptSHA256ToString(abcBytes)
        assertEquals(SHA256_ABC, actual)
    }

    /** SHA384 字节重载返回 FIPS 180 “abc” 原始摘要。 */
    @Test fun sha384BytesReturnsFipsDigest() {
        val actual = EncryptUtils.encryptSHA384(abcBytes)
        assertArrayEquals(hex(SHA384_ABC), actual)
    }

    /** SHA384 字符串重载输出大写十六进制。 */
    @Test fun sha384StringReturnsUpperHex() {
        val actual = EncryptUtils.encryptSHA384ToString(abcText)
        assertEquals(SHA384_ABC, actual)
    }

    /** SHA384 字节转字符串重载输出大写十六进制。 */
    @Test fun sha384BytesToStringReturnsUpperHex() {
        val actual = EncryptUtils.encryptSHA384ToString(abcBytes)
        assertEquals(SHA384_ABC, actual)
    }

    /** SHA512 字节重载返回 FIPS 180 “abc” 原始摘要。 */
    @Test fun sha512BytesReturnsFipsDigest() {
        val actual = EncryptUtils.encryptSHA512(abcBytes)
        assertArrayEquals(hex(SHA512_ABC), actual)
    }

    /** SHA512 字符串重载输出大写十六进制。 */
    @Test fun sha512StringReturnsUpperHex() {
        val actual = EncryptUtils.encryptSHA512ToString(abcText)
        assertEquals(SHA512_ABC, actual)
    }

    /** SHA512 字节转字符串重载输出大写十六进制。 */
    @Test fun sha512BytesToStringReturnsUpperHex() {
        val actual = EncryptUtils.encryptSHA512ToString(abcBytes)
        assertEquals(SHA512_ABC, actual)
    }

    /** hashTemplate 按 JCA 算法名求摘要；未知算法与空输入返回 null。 */
    @Test fun hashTemplateUsesNamedAlgorithm() {
        val actual = EncryptUtils.hashTemplate(abcBytes, "SHA-256")
        assertArrayEquals(hex(SHA256_ABC), actual)
        assertNull(EncryptUtils.hashTemplate(abcBytes, "NO-SUCH-DIGEST"))
        assertNull(EncryptUtils.hashTemplate(ByteArray(0), "SHA-256"))
    }

    private companion object {
        const val MD2_ABC = "DA853B0D3F88D99B30283A69E6DED6BB"
        const val MD5_PAYLOAD = "6060C09659FAEF4B265158337C931837"
        const val MD5_ABCDEF = "E80B5017098950FC58AAD83C8C14978E"
        const val SHA1_ABC = "A9993E364706816ABA3E25717850C26C9CD0D89D"
        const val SHA224_ABC = "23097D223405D8228642A477BDA255B32AADBCE4BDA0B3F7E36C9DA7"
        const val SHA256_ABC = "BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD"
        const val SHA384_ABC = "CB00753F45A35E8BB5A03D699AC65007272C32AB0EDED1631A8B605A43FF5BED8086072BA1E7CC2358BAECA134C825A7"
        const val SHA512_ABC = "DDAF35A193617ABACC417349AE20413112E6FA4E89A97EA20A9EEEE64B55D39A2192992A274FC1A836BA3C23A3FEEBBD454D4423643CE80E2A9AC94FA54CA49F"
    }
}
