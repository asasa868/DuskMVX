package com.example.duskmvx.catalog.completion1290_pureutils

import com.lzq.dawn.util.encrypt.EncryptUtils
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * @projectName DuskMVX
 * @version 1.0.0
 * @description EncryptUtils 剩余公开重载的外部消费者验证。
 *
 * 摘要类重载全部使用固定 ASCII 向量（abc / abc+def），并对空值与未知算法记录失败边界；
 * 每个用例都包含真实调用与可独立失败的语义断言。
 */
class EncryptUtilsRemainingConsumerTest {
    /** 将十六进制向量还原为字节，用于字节重载断言。 */
    private fun hex(text: String): ByteArray =
        ByteArray(text.length / 2) { index ->
            text.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }

    /** 固定 ASCII 输入，避免平台默认字符集影响摘要。 */
    private fun ascii(text: String): ByteArray = text.toByteArray(Charsets.US_ASCII)

    /** MD5 字节单参数重载输出 RFC 1321 向量，并对空输入返回空串。 */
    @Test
    fun md5ToStringByteOverloadMatchesAbcVector() {
        assertEquals("900150983CD24FB0D6963F7D28E17F72", EncryptUtils.encryptMD5ToString(ascii("abc")))
        assertEquals("", EncryptUtils.encryptMD5ToString(null as ByteArray?))
    }

    /** MD5 字符串加盐重载覆盖 data+salt、仅 data、仅 salt 与双空四种组合。 */
    @Test
    fun md5ToStringStringSaltOverloadCoversDataSaltAndNullBoundaries() {
        assertEquals("900150983CD24FB0D6963F7D28E17F72", EncryptUtils.encryptMD5ToString("abc", null))
        assertEquals("900150983CD24FB0D6963F7D28E17F72", EncryptUtils.encryptMD5ToString(null, "abc"))
        assertEquals("E80B5017098950FC58AAD83C8C14978E", EncryptUtils.encryptMD5ToString("abc", "def"))
        assertEquals("", EncryptUtils.encryptMD5ToString(null as String?, null))
    }

    /** MD5 字节加盐重载覆盖 data+salt、仅 data、仅 salt 与双空四种组合。 */
    @Test
    fun md5ToStringByteSaltOverloadCoversDataSaltAndNullBoundaries() {
        assertEquals(
            "900150983CD24FB0D6963F7D28E17F72",
            EncryptUtils.encryptMD5ToString(ascii("abc"), null),
        )
        assertEquals(
            "900150983CD24FB0D6963F7D28E17F72",
            EncryptUtils.encryptMD5ToString(null, ascii("abc")),
        )
        assertEquals(
            "E80B5017098950FC58AAD83C8C14978E",
            EncryptUtils.encryptMD5ToString(ascii("abc"), ascii("def")),
        )
        assertEquals("", EncryptUtils.encryptMD5ToString(null as ByteArray?, null))
    }

    /** SHA1 字节重载输出 FIPS 180-4 向量，并对 null/空字节记录边界。 */
    @Test
    fun sha1ByteOverloadsMatchAbcVector() {
        val expected = hex("A9993E364706816ABA3E25717850C26C9CD0D89D")

        assertArrayEquals(expected, EncryptUtils.encryptSHA1(ascii("abc")))
        assertEquals(
            "A9993E364706816ABA3E25717850C26C9CD0D89D",
            EncryptUtils.encryptSHA1ToString(ascii("abc")),
        )
        assertNull(EncryptUtils.encryptSHA1(null))
        assertEquals("", EncryptUtils.encryptSHA1ToString(null as ByteArray?))
        assertEquals("", EncryptUtils.encryptSHA1ToString(null as String?))
    }

    /** SHA256 字节转字符串重载输出 FIPS 180-4 向量。 */
    @Test
    fun sha256ToStringByteOverloadMatchesAbcVector() {
        assertEquals(
            "BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD",
            EncryptUtils.encryptSHA256ToString(ascii("abc")),
        )
        assertEquals("", EncryptUtils.encryptSHA256ToString(null as ByteArray?))
    }

    /** hashTemplate 对固定算法输出精确摘要，并记录空数据/空算法/未知算法的失败边界。 */
    @Test
    fun hashTemplateProducesExactDigestAndHandlesMissingAlgorithm() {
        assertArrayEquals(
            hex("BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD"),
            EncryptUtils.hashTemplate(ascii("abc"), "SHA-256"),
        )
        assertArrayEquals(
            hex("900150983CD24FB0D6963F7D28E17F72"),
            EncryptUtils.hashTemplate(ascii("abc"), "MD5"),
        )
        assertNull(EncryptUtils.hashTemplate(ByteArray(0), "SHA-256"))
        assertNull(EncryptUtils.hashTemplate(null, "SHA-256"))
        assertNull(EncryptUtils.hashTemplate(ascii("abc"), "NO-SUCH-DIGEST"))
        assertNull(EncryptUtils.hashTemplate(ascii("abc"), null))
    }
}
