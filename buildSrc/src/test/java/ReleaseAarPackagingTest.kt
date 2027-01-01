import java.io.ByteArrayOutputStream
import java.io.IOException
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipFile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * @projectName DuskMVX.buildSrc
 * @author Lzq
 * @date : Created by Lzq on 2026/12/30 22:29
 * @version 2.12.0
 * @description: 验证主库归档内容、元数据和异常输入处理。
 */
class ReleaseAarPackagingTest {
    private val empty = byteArrayOf()
    private val code = "example/A.class" to byteArrayOf(0, 1, -1)
    private val jar = archive("example/" to empty, code, "META-INF/资源" to empty)
    private val classes = "classes.jar" to jar

    @Test
    fun preservesMembersAndMetadataAndProducesStableBytes() {
        val input = archive("R.txt" to empty, classes, "libs/classes.jar" to jar)
        val result = ReleaseAarPackaging.compact(input)
        assertArrayEquals(result, ReleaseAarPackaging.compact(input))
        assertArrayEquals(result, ReleaseAarPackaging.compact(result))
        compare(input, result, inner = false)
    }

    @Test
    fun rejectsMissingOrDuplicateMembersAtEitherLevel() {
        for (input in listOf(
            archive("libs/classes.jar" to jar), archive(classes, classes),
            archive(classes, "R.txt" to empty, "R.txt" to empty),
            archive("classes.jar" to archive(code, code)),
            archive("classes.jar" to archive("example/" to empty)),
        )) {
            assertThrows(IllegalStateException::class.java) { ReleaseAarPackaging.compact(input) }
        }
    }

    @Test
    fun rejectsSignedAndTruncatedArchives() {
        for (input in listOf(archive(classes, "META-INF/KEY.SF" to empty),
            archive("classes.jar" to archive(code, "META-INF/KEY.RSA" to empty)))) {
            assertThrows(IllegalStateException::class.java) { ReleaseAarPackaging.compact(input) }
        }
        for (input in listOf(jar.copyOf(5), archive("classes.jar" to jar.copyOf(5)))) {
            assertThrows(IOException::class.java) { ReleaseAarPackaging.compact(input) }
        }
    }

    private fun compare(original: ByteArray, result: ByteArray, inner: Boolean) {
        ZipFile.builder().setByteArray(original).get().use { before ->
            ZipFile.builder().setByteArray(result).get().use { after ->
                assertEquals(before.entries.toList().map { it.name }, after.entries.toList().map { it.name })
                for (old in before.entries) {
                    val current = after.getEntry(old.name)
                    assertEquals(old.time, current.time)
                    assertEquals(old.comment, current.comment)
                    assertEquals(old.externalAttributes, current.externalAttributes)
                    assertArrayEquals(old.extra, current.extra)
                    assertEquals(if (inner) ZipArchiveOutputStream.STORED else old.method, current.method)
                    val expected = before.getInputStream(old).use { it.readBytes() }
                    val actual = after.getInputStream(current).use { it.readBytes() }
                    if (!inner && old.name == "classes.jar") compare(expected, actual, inner = true)
                    else assertArrayEquals(expected, actual)
                }
            }
        }
    }

    private fun archive(vararg entries: Pair<String, ByteArray>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipArchiveOutputStream(bytes).use { output ->
            for ((name, content) in entries) {
                output.putArchiveEntry(ZipArchiveEntry(name).apply {
                    time = 1_700_000_000_000L
                    comment = "测试"
                    unixMode = if (isDirectory) 0x41ed else 0x81a4
                })
                output.write(content)
                output.closeArchiveEntry()
            }
        }
        return bytes.toByteArray()
    }
}
