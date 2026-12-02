package com.example.duskmvx.catalog.final27

import com.lzq.dawn.util.zip.ZipUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T16:43:05+08:00
 * @version 1.0.0
 * @description ZipUtils 压缩、读取条目路径与注释、按关键字解压各公开重载的外部消费者示例。
 *
 * 前置条件：纯 JVM，全部文件位于 JUnit 临时目录；压缩结果用 JDK ZipFile 独立读回核对，
 * 读取类重载的输入归档由 JDK ZipOutputStream 生成（条目 a.txt/b.txt，注释 first/second）。
 */
class ZipFinal27Test {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    /** 在临时目录写入固定文本文件。 */
    private fun source(name: String, text: String): File =
        temporaryFolder.newFile(name).apply { writeText(text, Charsets.UTF_8) }

    /** 用 JDK 生成带条目注释的固定归档，作为读取类重载的输入。 */
    private fun fixtureArchive(): File {
        val archive = File(temporaryFolder.root, "fixture.zip")
        ZipOutputStream(archive.outputStream()).use { output ->
            listOf("a.txt" to "first", "b.txt" to "second").forEach { (name, comment) ->
                output.putNextEntry(ZipEntry(name).apply { this.comment = comment })
                output.write(name.toByteArray(Charsets.UTF_8))
                output.closeEntry()
            }
        }
        return archive
    }

    /** 用 JDK 读回归档的“条目名=注释”列表。 */
    private fun entries(archive: File): List<String> =
        ZipFile(archive).use { zip -> zip.entries().toList().map { it.name + "=" + it.comment } }

    /** 单文件 + 注释压缩：返回 true，条目名为源文件名且带注释。 */
    @Test fun zipSingleFileWithComment() {
        val src = source("alpha.txt", "alpha")
        val zip = File(temporaryFolder.root, "single.zip")
        val actual = ZipUtils.zipFile(src, zip, "single")
        assertTrue(actual)
        assertEquals(listOf("alpha.txt=single"), entries(zip))
    }

    /** 路径重载压缩：返回 true，条目无注释。 */
    @Test fun zipSingleFileByPath() {
        val srcPath: String = source("alpha.txt", "alpha").absolutePath
        val zip = File(temporaryFolder.root, "path.zip")
        val actual = ZipUtils.zipFile(srcPath, zip.absolutePath)
        assertTrue(actual)
        assertEquals(listOf("alpha.txt=null"), entries(zip))
    }

    /** 文件集合 + 注释压缩：两个条目都带同一注释。 */
    @Test fun zipFileCollectionWithComment() {
        val sources: Collection<File> = listOf(source("a.txt", "a"), source("b.txt", "b"))
        val zip = File(temporaryFolder.root, "files.zip")
        val actual = ZipUtils.zipFiles(sources, zip, "pair")
        assertTrue(actual)
        assertEquals(listOf("a.txt=pair", "b.txt=pair"), entries(zip))
    }

    /** 路径集合重载压缩：两个条目无注释。 */
    @Test fun zipPathCollection() {
        val paths: Collection<String?> = listOf(source("a.txt", "a").absolutePath, source("b.txt", "b").absolutePath)
        val zip = File(temporaryFolder.root, "paths.zip")
        val actual = ZipUtils.zipFiles(paths, zip.absolutePath)
        assertTrue(actual)
        assertEquals(listOf("a.txt=null", "b.txt=null"), entries(zip))
    }

    /** 路径集合 + 注释压缩：两个条目都带注释。 */
    @Test fun zipPathCollectionWithComment() {
        val paths: Collection<String?> = listOf(source("a.txt", "a").absolutePath, source("b.txt", "b").absolutePath)
        val zip = File(temporaryFolder.root, "paths-comment.zip")
        val actual = ZipUtils.zipFiles(paths, zip.absolutePath, "batch")
        assertTrue(actual)
        assertEquals(listOf("a.txt=batch", "b.txt=batch"), entries(zip))
    }

    /** File 重载按条目顺序返回注释。 */
    @Test fun commentsFromArchiveFile() {
        val archive: File = fixtureArchive()
        val actual = ZipUtils.getComments(archive)
        assertEquals(listOf("first", "second"), actual)
    }

    /** 路径重载按条目顺序返回注释。 */
    @Test fun commentsFromArchivePath() {
        val path: String = fixtureArchive().absolutePath
        val actual = ZipUtils.getComments(path)
        assertEquals(listOf("first", "second"), actual)
    }

    /** File 重载按条目顺序返回条目路径。 */
    @Test fun filesPathFromArchiveFile() {
        val archive: File = fixtureArchive()
        val actual = ZipUtils.getFilesPath(archive)
        assertEquals(listOf("a.txt", "b.txt"), actual)
    }

    /** 路径重载按条目顺序返回条目路径。 */
    @Test fun filesPathFromArchivePath() {
        val path: String = fixtureArchive().absolutePath
        val actual = ZipUtils.getFilesPath(path)
        assertEquals(listOf("a.txt", "b.txt"), actual)
    }

    /** 按关键字只解压名称包含 b 的条目，并写出原内容。 */
    @Test fun unzipOnlyEntriesMatchingKeyword() {
        val archive: File = fixtureArchive()
        val destination: File = temporaryFolder.newFolder("out")
        val actual = ZipUtils.unzipFileByKeyword(archive, destination, "b")
        assertEquals(listOf("b.txt"), actual!!.map { it.name })
        assertEquals("b.txt", File(destination, "b.txt").readText(Charsets.UTF_8))
        assertEquals(false, File(destination, "a.txt").exists())
    }
}
