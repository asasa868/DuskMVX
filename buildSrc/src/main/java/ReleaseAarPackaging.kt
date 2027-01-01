import java.util.zip.CRC32
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipFile
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel

/**
 * @projectName DuskMVX.buildSrc
 * @author Lzq
 * @date : Created by Lzq on 2026/12/30 22:15
 * @version 2.12.0
 * @description: 主库发布归档只在外层压缩，使相邻类的重复内容可以共用压缩字典。
 */
object ReleaseAarPackaging {
    fun compact(input: ByteArray): ByteArray = ZipFile.builder().setByteArray(input).get().use { aar ->
        ReleaseArtifactContract.classesJar(aar.entries.asSequence()) { error(it) }
        rewrite(aar, store = false) { name, bytes ->
            if (name != "classes.jar") return@rewrite bytes
            // 从中央目录读取权限、时间和注释，避免流式解包丢失元数据。
            ZipFile.builder().setByteArray(bytes).get().use { jar ->
                check(jar.entries.asSequence().any { !it.isDirectory && it.name.endsWith(".class") }) {
                    "发布归档缺少类文件"
                }
                rewrite(jar, store = true) { _, content -> content }
            }
        }
    }

    private fun rewrite(
        source: ZipFile,
        store: Boolean,
        transform: (String, ByteArray) -> ByteArray,
    ): ByteArray {
        val result = SeekableInMemoryByteChannel()
        val names = mutableSetOf<String>()
        ZipArchiveOutputStream(result).use { output ->
            output.setEncoding("UTF-8")
            for (entry in source.entries) {
                check(names.add(entry.name)) { "归档条目重复：${entry.name}" }
                check(!entry.name.startsWith("META-INF/", ignoreCase = true) ||
                    entry.name.substringAfterLast('.').uppercase() !in setOf("SF", "RSA", "DSA", "EC")) {
                    "拒绝重新封装已签名的归档"
                }
                output.setUseLanguageEncodingFlag(entry.generalPurposeBit.usesUTF8ForNames())
                val original = source.getInputStream(entry).use { it.readBytes() }
                check(original.size.toLong() == entry.size && CRC32().apply { update(original) }.value == entry.crc) {
                    "归档条目校验失败：${entry.name}"
                }
                val content = transform(entry.name, original)
                val target = ZipArchiveEntry(entry).apply {
                    if (store) {
                        method = ZipArchiveOutputStream.STORED
                        compressedSize = size
                    } else if (content !== original) {
                        method = ZipArchiveOutputStream.DEFLATED
                        size = content.size.toLong()
                        crc = CRC32().apply { update(content) }.value
                    }
                }
                output.putArchiveEntry(target)
                output.write(content)
                output.closeArchiveEntry()
            }
        }
        return result.array().copyOf(result.size().toInt())
    }
}
