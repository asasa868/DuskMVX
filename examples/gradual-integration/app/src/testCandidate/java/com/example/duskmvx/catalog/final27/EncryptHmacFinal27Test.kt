package com.example.duskmvx.catalog.final27

import com.lzq.dawn.util.encrypt.EncryptUtils
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T15:54:42+08:00
 * @version 1.0.0
 * @description EncryptUtils 全部 HMAC 公开重载的外部消费者示例。
 *
 * 统一使用 RFC 2202 / RFC 4231 的 “Jefe / what do ya want for nothing?” 固定向量；
 * 每个测试方法只调用一个重载，结果与大写十六进制或原始字节向量逐位比较，空密钥边界返回空值。
 * 依赖：仅 JDK 自带 Mac 实现，无需 Android 初始化、权限或网络。
 */
class EncryptHmacFinal27Test {
    private val dataBytes: ByteArray = "what do ya want for nothing?".toByteArray(Charsets.US_ASCII)
    private val keyBytes: ByteArray = "Jefe".toByteArray(Charsets.US_ASCII)
    private val dataText: String = "what do ya want for nothing?"
    private val keyText: String = "Jefe"

    /** 把固定十六进制向量还原为字节，仅用于构造期望值。 */
    private fun hex(text: String): ByteArray =
        ByteArray(text.length / 2) { index -> text.substring(index * 2, index * 2 + 2).toInt(16).toByte() }

    /** HMAC-MD5 字节重载返回 RFC 2202 原始摘要；空密钥返回 null。 */
    @Test fun hmacMd5BytesReturnsRfcDigest() {
        val actual = EncryptUtils.encryptHmacMD5(dataBytes, keyBytes)
        assertArrayEquals(hex(HMAC_MD5), actual)
        assertNull(EncryptUtils.encryptHmacMD5(dataBytes, ByteArray(0)))
    }

    /** HMAC-MD5 字符串重载输出大写十六进制。 */
    @Test fun hmacMd5StringReturnsUpperHex() {
        val actual = EncryptUtils.encryptHmacMD5ToString(dataText, keyText)
        assertEquals(HMAC_MD5, actual)
    }

    /** HMAC-MD5 字节转字符串重载输出大写十六进制；空数据返回空串。 */
    @Test fun hmacMd5BytesToStringReturnsUpperHex() {
        val actual = EncryptUtils.encryptHmacMD5ToString(dataBytes, keyBytes)
        assertEquals(HMAC_MD5, actual)
        assertEquals("", EncryptUtils.encryptHmacMD5ToString(ByteArray(0), keyBytes))
    }

    /** HMAC-SHA1 字节重载返回 RFC 2202 原始摘要。 */
    @Test fun hmacSha1BytesReturnsRfcDigest() {
        val actual = EncryptUtils.encryptHmacSHA1(dataBytes, keyBytes)
        assertArrayEquals(hex(HMAC_SHA1), actual)
    }

    /** HMAC-SHA1 字符串重载输出大写十六进制。 */
    @Test fun hmacSha1StringReturnsUpperHex() {
        val actual = EncryptUtils.encryptHmacSHA1ToString(dataText, keyText)
        assertEquals(HMAC_SHA1, actual)
    }

    /** HMAC-SHA1 字节转字符串重载输出大写十六进制。 */
    @Test fun hmacSha1BytesToStringReturnsUpperHex() {
        val actual = EncryptUtils.encryptHmacSHA1ToString(dataBytes, keyBytes)
        assertEquals(HMAC_SHA1, actual)
    }

    /** HMAC-SHA224 字节重载返回 RFC 4231 用例 2 原始摘要。 */
    @Test fun hmacSha224BytesReturnsRfcDigest() {
        val actual = EncryptUtils.encryptHmacSHA224(dataBytes, keyBytes)
        assertArrayEquals(hex(HMAC_SHA224), actual)
    }

    /** HMAC-SHA224 字符串重载输出大写十六进制。 */
    @Test fun hmacSha224StringReturnsUpperHex() {
        val actual = EncryptUtils.encryptHmacSHA224ToString(dataText, keyText)
        assertEquals(HMAC_SHA224, actual)
    }

    /** HMAC-SHA224 字节转字符串重载输出大写十六进制。 */
    @Test fun hmacSha224BytesToStringReturnsUpperHex() {
        val actual = EncryptUtils.encryptHmacSHA224ToString(dataBytes, keyBytes)
        assertEquals(HMAC_SHA224, actual)
    }

    /** HMAC-SHA256 字节重载返回 RFC 4231 用例 2 原始摘要。 */
    @Test fun hmacSha256BytesReturnsRfcDigest() {
        val actual = EncryptUtils.encryptHmacSHA256(dataBytes, keyBytes)
        assertArrayEquals(hex(HMAC_SHA256), actual)
    }

    /** HMAC-SHA256 字符串重载输出大写十六进制；空数据返回空串。 */
    @Test fun hmacSha256StringReturnsUpperHex() {
        val actual = EncryptUtils.encryptHmacSHA256ToString(dataText, keyText)
        assertEquals(HMAC_SHA256, actual)
        assertEquals("", EncryptUtils.encryptHmacSHA256ToString("", keyText))
    }

    /** HMAC-SHA256 字节转字符串重载输出大写十六进制。 */
    @Test fun hmacSha256BytesToStringReturnsUpperHex() {
        val actual = EncryptUtils.encryptHmacSHA256ToString(dataBytes, keyBytes)
        assertEquals(HMAC_SHA256, actual)
    }

    /** HMAC-SHA384 字节重载返回 RFC 4231 用例 2 原始摘要。 */
    @Test fun hmacSha384BytesReturnsRfcDigest() {
        val actual = EncryptUtils.encryptHmacSHA384(dataBytes, keyBytes)
        assertArrayEquals(hex(HMAC_SHA384), actual)
    }

    /** HMAC-SHA384 字符串重载输出大写十六进制。 */
    @Test fun hmacSha384StringReturnsUpperHex() {
        val actual = EncryptUtils.encryptHmacSHA384ToString(dataText, keyText)
        assertEquals(HMAC_SHA384, actual)
    }

    /** HMAC-SHA384 字节转字符串重载输出大写十六进制。 */
    @Test fun hmacSha384BytesToStringReturnsUpperHex() {
        val actual = EncryptUtils.encryptHmacSHA384ToString(dataBytes, keyBytes)
        assertEquals(HMAC_SHA384, actual)
    }

    /** HMAC-SHA512 字节重载返回 RFC 4231 用例 2 原始摘要。 */
    @Test fun hmacSha512BytesReturnsRfcDigest() {
        val actual = EncryptUtils.encryptHmacSHA512(dataBytes, keyBytes)
        assertArrayEquals(hex(HMAC_SHA512), actual)
    }

    /** HMAC-SHA512 字符串重载输出大写十六进制。 */
    @Test fun hmacSha512StringReturnsUpperHex() {
        val actual = EncryptUtils.encryptHmacSHA512ToString(dataText, keyText)
        assertEquals(HMAC_SHA512, actual)
    }

    /** HMAC-SHA512 字节转字符串重载输出大写十六进制。 */
    @Test fun hmacSha512BytesToStringReturnsUpperHex() {
        val actual = EncryptUtils.encryptHmacSHA512ToString(dataBytes, keyBytes)
        assertEquals(HMAC_SHA512, actual)
    }

    private companion object {
        const val HMAC_MD5 = "750C783E6AB0B503EAA86E310A5DB738"
        const val HMAC_SHA1 = "EFFCDF6AE5EB2FA2D27416D5F184DF9C259A7C79"
        const val HMAC_SHA224 = "A30E01098BC6DBBF45690F3A7E9E6D0F8BBEA2A39E6148008FD05E44"
        const val HMAC_SHA256 = "5BDCC146BF60754E6A042426089575C75A003F089D2739839DEC58B964EC3843"
        const val HMAC_SHA384 = "AF45D2E376484031617F78D2B58A6B1B9C7EF464F5A01B47E42EC3736322445E8E2240CA5E69E2C78B3239ECFAB21649"
        const val HMAC_SHA512 = "164B7A7BFCF819E2E395FBE73B56E0A387BD64222E831FD610270CD7EA2505549758BF75C05A994A6D034F65F8F0E6FDCAEAB1A34D4A6B4B636E070A38BCE737"
    }
}
