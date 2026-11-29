package com.lzq.dawn.util

import com.lzq.dawn.util.convert.ConvertUtils
import com.lzq.dawn.util.encrypt.EncryptUtils
import com.lzq.dawn.util.file.FileIOUtils
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

/** 验证正常流结束、映射覆盖及加密固定向量，避免以异常输入替代正常语义。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26])
class StreamAndFileRegressionTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun lineConversionAcceptsEofWithAndWithoutTrailingNewline() {
        for (text in listOf("第一行\nsecond", "第一行\nsecond\n")) {
            val input = ByteArrayInputStream(text.toByteArray(Charsets.UTF_8))

            val result = ConvertUtils.inputStream2Lines(input, "UTF-8")

            assertEquals(listOf("第一行", "second"), result)
        }
        assertEquals(emptyList<String>(), ConvertUtils.inputStream2Lines(ByteArrayInputStream(byteArrayOf())))
        assertNull(ConvertUtils.inputStream2Lines(null))
    }

    @Test fun streamReadFailuresReturnNullAndCloseTheOwnedInput() {
        val input = object : InputStream() {
            var closed = false
            override fun read(): Int = throw IOException("受控读取失败")
            override fun close() { closed = true }
        }

        assertNull(ConvertUtils.inputStream2Bytes(input))

        assertTrue(input.closed)
    }

    @Test fun fileLinesPreserveRangesAndAcceptEmptyFiles() {
        val file = temporary.newFile("lines.txt")
        file.writeText("第一行\nsecond\nthird", Charsets.UTF_8)

        assertEquals(listOf("第一行", "second", "third"), FileIOUtils.readFile2List(file))
        assertEquals(listOf("second"), FileIOUtils.readFile2List(file, 2, 2, "UTF-8"))
        assertNull(FileIOUtils.readFile2List(file, 3, 2))
        file.writeBytes(byteArrayOf())
        assertEquals(emptyList<String>(), FileIOUtils.readFile2List(file))
    }

    @Test fun mappedWriteTruncatesOldTailAndAppendPreservesExistingBytes() {
        val file = temporary.newFile("mapped.bin")
        file.writeText("原来的长内容")

        assertTrue(FileIOUtils.writeFileFromBytesByMap(file, byteArrayOf(1, 2), false, true))
        assertArrayEquals(byteArrayOf(1, 2), file.readBytes())
        assertTrue(FileIOUtils.writeFileFromBytesByMap(file, byteArrayOf(3, 4), true, false))
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), file.readBytes())
    }

    @Test fun emptyMappedWritesHonorOverwriteAndAppendAndRejectNullBytes() {
        val file = temporary.newFile("empty.bin")
        file.writeBytes(byteArrayOf(1, 2))

        assertTrue(FileIOUtils.writeFileFromBytesByMap(file, byteArrayOf(), true, true))
        assertArrayEquals(byteArrayOf(1, 2), file.readBytes())
        assertTrue(FileIOUtils.writeFileFromBytesByMap(file, byteArrayOf(), false, true))
        assertEquals(0L, file.length())
        assertFalse(FileIOUtils.writeFileFromBytesByMap(file, null, false, false))
    }

    @Test fun rc4MatchesKnownCiphertextAndRestoresBinaryPlaintext() {
        val plaintext = "Plaintext".toByteArray(Charsets.US_ASCII)
        val key = "Key".toByteArray(Charsets.US_ASCII)
        val expected = byteArrayOf(0xbb.toByte(), 0xf3.toByte(), 0x16, 0xe8.toByte(), 0xd9.toByte(), 0x40, 0xaf.toByte(), 0x0a, 0xd3.toByte())

        assertArrayEquals(expected, EncryptUtils.rc4(plaintext, key))
        assertArrayEquals(plaintext, EncryptUtils.rc4(expected, key))
        val binary = byteArrayOf(0, -1, -128, 1, 127)
        assertArrayEquals(binary, EncryptUtils.rc4(EncryptUtils.rc4(binary, key), key))
        assertNull(EncryptUtils.rc4(null, key))
        assertThrows(IllegalArgumentException::class.java) { EncryptUtils.rc4(plaintext, byteArrayOf()) }
    }
}
