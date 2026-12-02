package com.example.duskmvx.catalog.bridgeextras

import com.lzq.dawn.DawnBridge
import com.example.duskmvx.catalog.io.IoCatalogTestBase
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.Serializable
import java.util.UUID
import java.util.Base64
import java.util.Locale
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.shadows.ShadowStatFs

/**
 * @projectName DuskMVX 渐进接入
 * @author DuskMVX 示例
 * @date 2026-11-30
 * @version 1.0.0候选消费者示例
 * @description 在每个用例独有的临时目录验证 Bridge 文件、流、序列化与 URI。
 */
class DawnBridgeFileExtrasTest : IoCatalogTestBase() {
    private val ownedRoots = mutableListOf<File>()

    @After
    fun removeOnlyOwnedFixtureRoots() {
        ownedRoots.asReversed().forEach { directory ->
            BridgeOwnedRecycleBin.recycle(directory, File(app.cacheDir, "bridge-extras"))
        }
        ownedRoots.clear()
    }

    @Test
    fun createDirectoryFileAndDeleteOldFileAffectOnlyOwnedPaths() {
        val directory = ownedDirectory("create")
        val nested = File(directory, "nested/created.bin")
        assertTrue(DawnBridge.createOrExistsDir(nested.parentFile))
        assertTrue(nested.parentFile!!.isDirectory)
        assertTrue(DawnBridge.createOrExistsFile(nested))
        assertTrue(nested.isFile)
        nested.writeText("old bytes")

        assertTrue(DawnBridge.createFileByDeleteOldFile(nested))
        assertEquals(0L, nested.length())
        assertTrue(DawnBridge.createOrExistsFile(nested))
    }

    @Test
    fun deleteAllInDirRemovesNestedOwnedFilesButKeepsRootDirectory() {
        val directory = ownedDirectory("delete")
        File(directory, "first.txt").writeText("first")
        File(directory, "nested/second.txt").apply {
            parentFile!!.mkdirs()
            writeText("second")
        }

        assertTrue(DawnBridge.deleteAllInDir(directory))
        assertTrue(directory.isDirectory)
        assertEquals(0, directory.listFiles()!!.size)
    }

    @Test
    fun filePathExistenceAndChannelReadWriteReturnExpectedBytes() {
        val directory = ownedDirectory("channel")
        val target = File(directory, "payload.bin")
        val payload = byteArrayOf(0, 1, 2, -1)

        assertEquals(target, DawnBridge.getFileByPath(target.absolutePath))
        assertNull(DawnBridge.getFileByPath("  \t"))
        assertFalse(DawnBridge.isFileExists(target))
        assertTrue(DawnBridge.writeFileFromBytes(target, payload))
        assertTrue(DawnBridge.isFileExists(target))
        assertArrayEquals(payload, DawnBridge.readFile2Bytes(target))
        assertFalse(DawnBridge.isFileExists(File(directory, "missing.bin")))
    }

    @Test
    fun stringAppendAndInputStreamWritesPersistExactTextAndCloseStream() {
        val directory = ownedDirectory("stream-write")
        val target = File(directory, "content.txt")
        assertTrue(DawnBridge.writeFileFromString(target.absolutePath, "alpha", false))
        assertTrue(DawnBridge.writeFileFromString(target.absolutePath, "+beta", true))
        assertEquals("alpha+beta", target.readText())

        val input = CloseObservingInputStream("gamma".toByteArray())
        assertTrue(DawnBridge.writeFileFromIS(target.absolutePath, input))
        assertEquals("gamma", target.readText())
        assertTrue(input.closed)
    }

    @Test
    fun filesystemSizesArePositiveAndAvailableSpaceDoesNotExceedTotal() {
        val directory = ownedDirectory("statfs")
        ShadowStatFs.registerStats(directory, 4096, 2048, 1024)
        try {
            val total = DawnBridge.getFsTotalSize(directory.absolutePath)
            val available = DawnBridge.getFsAvailableSize(directory.absolutePath)

            assertEquals(16_777_216L, total)
            assertEquals(4_194_304L, available)
            assertTrue(total > 0L)
            assertTrue(available > 0L)
            assertTrue(available <= total)
            assertEquals(0L, DawnBridge.getFsTotalSize(""))
            assertEquals(0L, DawnBridge.getFsAvailableSize(""))
        } finally {
            ShadowStatFs.unregisterStats(directory)
        }
    }

    @Test
    fun streamConversionsPreserveBytesLinesAndCloseInputs() {
        val payload = "one\ntwo\n".toByteArray()
        val bytesInput = CloseObservingInputStream(payload)
        assertArrayEquals(payload, DawnBridge.inputStream2Bytes(bytesInput))
        assertTrue(bytesInput.closed)

        val outputInput = CloseObservingInputStream(byteArrayOf(4, 5, 6))
        val output = DawnBridge.input2OutputStream(outputInput)!!
        assertArrayEquals(byteArrayOf(4, 5, 6), output.toByteArray())
        assertTrue(outputInput.closed)

        val linesInput = CloseObservingInputStream(payload)
        assertEquals(listOf("one", "two"), DawnBridge.inputStream2Lines(linesInput, "UTF-8"))
        assertTrue(linesInput.closed)
        assertNull(DawnBridge.inputStream2Bytes(null))
    }

    @Test
    fun streamLineConversionReturnsNullForReadFailureAndStillClosesInput() {
        val input = FailingInputStream()

        assertNull(DawnBridge.inputStream2Lines(input, "UTF-8"))
        assertTrue(input.closed)
    }

    @Test
    fun serializableConversionsRoundTripValueAndRejectMalformedBytes() {
        val source: Serializable = "owned serializable value"
        val bytes = DawnBridge.serializable2Bytes(source)!!

        assertEquals(source, DawnBridge.bytes2Object(bytes))
        assertNull(DawnBridge.bytes2Object(byteArrayOf(1, 2, 3)))
    }

    private fun ownedDirectory(label: String): File = File(
        app.cacheDir,
        "bridge-extras/$label-${UUID.randomUUID()}"
    ).apply {
        check(mkdirs()) { "创建本用例自有临时目录失败：$this" }
        ownedRoots += this
    }

    private class CloseObservingInputStream(bytes: ByteArray) : ByteArrayInputStream(bytes) {
        var closed = false
            private set

        override fun close() {
            closed = true
            super.close()
        }
    }

    private class FailingInputStream : InputStream() {
        var closed = false
            private set

        override fun read(): Int = throw IOException("固定读取失败")

        override fun close() {
            closed = true
        }
    }
}

/** 仅回收已核对归属的用例路径；失败时报错，不回退为永久删除。 */
internal object BridgeOwnedRecycleBin {
    /** 回收指定文件或目录；作用域本身及作用域外路径一律拒绝。 */
    fun recycle(target: File, scope: File) {
        val owned = target.canonicalFile
        val parent = scope.canonicalFile
        check(owned != parent && owned.toPath().startsWith(parent.toPath())) {
            "拒绝回收不属于当前夹具的路径：$owned"
        }
        if (!owned.exists()) return
        println("回收自有路径：$owned")
        val host = System.getProperty("os.name").lowercase(Locale.ROOT)
        val command = when {
            host.startsWith("windows") -> {
                val script = """
                    ${'$'}ErrorActionPreference = 'Stop'
                    [Console]::OutputEncoding = [Text.Encoding]::UTF8
                    ${'$'}path = [IO.Path]::GetFullPath(${'$'}env:DUSK_BRIDGE_RECYCLE_PATH)
                    Write-Output ${'$'}path
                    Add-Type -AssemblyName Microsoft.VisualBasic
                    if ([IO.Directory]::Exists(${'$'}path)) {
                        [Microsoft.VisualBasic.FileIO.FileSystem]::DeleteDirectory(${'$'}path, 'OnlyErrorDialogs', 'SendToRecycleBin', 'ThrowException')
                    } else {
                        [Microsoft.VisualBasic.FileIO.FileSystem]::DeleteFile(${'$'}path, 'OnlyErrorDialogs', 'SendToRecycleBin', 'ThrowException')
                    }
                    if (Test-Path -LiteralPath ${'$'}path) { throw '自有路径尚未回收' }
                """.trimIndent()
                listOf("powershell.exe", "-NoProfile", "-NonInteractive", "-EncodedCommand",
                    Base64.getEncoder().encodeToString(script.toByteArray(Charsets.UTF_16LE)))
            }
            host.contains("mac") -> listOf("trash", "--", owned.absolutePath)
            else -> listOf("gio", "trash", "--", owned.absolutePath)
        }
        val builder = ProcessBuilder(command).redirectErrorStream(true)
        builder.environment()["DUSK_BRIDGE_RECYCLE_PATH"] = owned.absolutePath
        val process = builder.start()
        try {
            check(process.waitFor(20, TimeUnit.SECONDS)) { "回收自有路径超过截止时间：$owned" }
            val output = process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            check(process.exitValue() == 0) { "系统回收失败：$owned；$output" }
            check(!owned.exists()) { "原路径尚未移出：$owned" }
            println("系统回收完成：$owned")
        } finally {
            if (process.isAlive) {
                process.destroyForcibly()
                check(process.waitFor(5, TimeUnit.SECONDS)) { "回收进程未退出：$owned" }
            }
            process.inputStream.close()
            process.outputStream.close()
            process.errorStream.close()
        }
    }
}
