package com.example.duskmvx.catalog.algorithm

import com.lzq.dawn.util.encrypt.EncryptUtils
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.charset.StandardCharsets
import java.security.KeyPairGenerator
import java.util.Base64
import javax.crypto.Cipher

/**
 * 以固定向量核对发布版对称加密 API；RSA 用独立 JCE 调用交叉验证编码重载。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SymmetricAndRsaAlgorithmApiTest {
    @Test
    fun desMatchesKnownEcbVectorAndEncodingOverloads() {
        val key = hexToBytes("133457799BBCDFF1")
        val plaintext = hexToBytes("0123456789ABCDEF")
        val expectedCiphertext = hexToBytes("85E813540F0AB405")
        val transformation = "DES/ECB/NoPadding"

        assertArrayEquals(expectedCiphertext, EncryptUtils.encryptDES(plaintext, key, transformation, null))
        assertArrayEquals(plaintext, EncryptUtils.decryptDES(expectedCiphertext, key, transformation, null) ?: throw AssertionError("解密返回 null"))
        assertEquals("85E813540F0AB405", EncryptUtils.encryptDES2HexString(plaintext, key, transformation, null))
        assertArrayEquals(plaintext, EncryptUtils.decryptHexStringDES("85E813540F0AB405", key, transformation, null) ?: throw AssertionError("解密返回 null"))

        val base64Ciphertext = EncryptUtils.encryptDES2Base64(plaintext, key, transformation, null)
        assertEquals(Base64.getEncoder().encodeToString(expectedCiphertext), String(base64Ciphertext, StandardCharsets.US_ASCII))
        assertArrayEquals(plaintext, EncryptUtils.decryptBase64DES(base64Ciphertext, key, transformation, null) ?: throw AssertionError("解密返回 null"))
    }

    @Test
    fun tripleDesMatchesNistEcbExampleAndEncodingOverloads() {
        val key = hexToBytes("0123456789ABCDEF23456789ABCDEF01456789ABCDEF0123")
        val plaintext = hexToBytes("54686520717566636B2062726F776E20666F78206A756D70")
        val expectedCiphertext = hexToBytes("A826FD8CE53B855FCCE21C8112256FE668D5C05DD9B6B900")
        val expectedHex = "A826FD8CE53B855FCCE21C8112256FE668D5C05DD9B6B900"
        val transformation = "DESede/ECB/NoPadding"

        assertArrayEquals(expectedCiphertext, EncryptUtils.encrypt3DES(plaintext, key, transformation, null))
        assertArrayEquals(plaintext, EncryptUtils.decrypt3DES(expectedCiphertext, key, transformation, null) ?: throw AssertionError("解密返回 null"))
        assertEquals(expectedHex, EncryptUtils.encrypt3DES2HexString(plaintext, key, transformation, null))
        assertArrayEquals(plaintext, EncryptUtils.decryptHexString3DES(expectedHex, key, transformation, null) ?: throw AssertionError("解密返回 null"))

        val base64Ciphertext = EncryptUtils.encrypt3DES2Base64(plaintext, key, transformation, null)
        assertEquals(Base64.getEncoder().encodeToString(expectedCiphertext), String(base64Ciphertext, StandardCharsets.US_ASCII))
        assertArrayEquals(plaintext, EncryptUtils.decryptBase64_3DES(base64Ciphertext, key, transformation, null) ?: throw AssertionError("解密返回 null"))
    }

    @Test
    fun aesMatchesNistCbcVectorWithExplicitKeyIvAndNoPadding() {
        val key = hexToBytes("2B7E151628AED2A6ABF7158809CF4F3C")
        val iv = hexToBytes("000102030405060708090A0B0C0D0E0F")
        val plaintext = hexToBytes("6BC1BEE22E409F96E93D7E117393172A")
        val expectedCiphertext = hexToBytes("7649ABAC8119B246CEE98E9B12E9197D")
        val expectedHex = "7649ABAC8119B246CEE98E9B12E9197D"
        val transformation = "AES/CBC/NoPadding"

        assertArrayEquals(expectedCiphertext, EncryptUtils.encryptAES(plaintext, key, transformation, iv))
        assertArrayEquals(plaintext, EncryptUtils.decryptAES(expectedCiphertext, key, transformation, iv) ?: throw AssertionError("解密返回 null"))
        assertEquals(expectedHex, EncryptUtils.encryptAES2HexString(plaintext, key, transformation, iv))
        assertArrayEquals(plaintext, EncryptUtils.decryptHexStringAES(expectedHex, key, transformation, iv) ?: throw AssertionError("解密返回 null"))

        val base64Ciphertext = EncryptUtils.encryptAES2Base64(plaintext, key, transformation, iv)
        assertEquals(Base64.getEncoder().encodeToString(expectedCiphertext), String(base64Ciphertext, StandardCharsets.US_ASCII))
        assertArrayEquals(plaintext, EncryptUtils.decryptBase64AES(base64Ciphertext, key, transformation, iv) ?: throw AssertionError("解密返回 null"))
    }

    @Test
    fun rc4MatchesClassicVectorAndApplyingItTwiceRestoresPlaintext() {
        val key = "Key".toByteArray(StandardCharsets.US_ASCII)
        val plaintext = "Plaintext".toByteArray(StandardCharsets.US_ASCII)
        val expectedCiphertext = hexToBytes("BBF316E8D940AF0AD3")

        assertArrayEquals(expectedCiphertext, EncryptUtils.rc4(plaintext, key))
        assertArrayEquals(plaintext, EncryptUtils.rc4(expectedCiphertext, key))
    }

    @Test
    fun rsaPublicApiRoundTripsThroughRawHexAndBase64Forms() {
        val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(1024) }.generateKeyPair()
        val publicKey = keyPair.public.encoded
        val privateKey = keyPair.private.encoded
        val keySize = 1024
        val transformation = "RSA/ECB/PKCS1Padding"
        val plaintext = "DuskMVX RSA example".toByteArray(StandardCharsets.UTF_8)

        val ciphertext = EncryptUtils.encryptRSA(plaintext, publicKey, keySize, transformation)
        assertNotNull(ciphertext)
        assertArrayEquals(plaintext, EncryptUtils.decryptRSA(ciphertext, privateKey, keySize, transformation))
        val independentDecryptor = Cipher.getInstance(transformation).apply {
            init(Cipher.DECRYPT_MODE, keyPair.private)
        }
        assertArrayEquals(plaintext, independentDecryptor.doFinal(ciphertext))
        val independentCiphertext = Cipher.getInstance(transformation).apply {
            init(Cipher.ENCRYPT_MODE, keyPair.public)
        }.doFinal(plaintext)
        assertArrayEquals(plaintext, EncryptUtils.decryptRSA(independentCiphertext, privateKey, keySize, transformation))

        val base64Ciphertext = EncryptUtils.encryptRSA2Base64(plaintext, publicKey, keySize, transformation)
        assertArrayEquals(plaintext, independentDecryptor.doFinal(Base64.getDecoder().decode(base64Ciphertext)))
        assertArrayEquals(plaintext, EncryptUtils.decryptBase64RSA(base64Ciphertext, privateKey, keySize, transformation))
        val independentBase64 = Base64.getEncoder().encode(independentCiphertext)
        assertArrayEquals(plaintext, EncryptUtils.decryptBase64RSA(independentBase64, privateKey, keySize, transformation))

        val hexCiphertext = EncryptUtils.encryptRSA2HexString(plaintext, publicKey, keySize, transformation)
        assertArrayEquals(plaintext, independentDecryptor.doFinal(hexToBytes(hexCiphertext)))
        assertArrayEquals(plaintext, EncryptUtils.decryptHexStringRSA(hexCiphertext, privateKey, keySize, transformation))
        val independentHex = independentCiphertext.joinToString("") { "%02X".format(it) }
        assertArrayEquals(plaintext, EncryptUtils.decryptHexStringRSA(independentHex, privateKey, keySize, transformation))
    }

    private fun hexToBytes(hex: String): ByteArray = ByteArray(hex.length / 2) { index ->
        hex.substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }
}
