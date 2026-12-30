/**
 * @projectName com.lzq.dusk.debug.observe
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 12:35
 * @version 2.11.0
 * @description 安卓目录描述符后端的设备回归
 *
 * 仅构造合成目录，核对链接拒绝、有界扫描、取消及描述符回收。
 */
package com.lzq.dusk.debug.observe

import android.content.Context
import android.system.Os
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RuntimeFileStatsDeviceTest {
    private fun root(): File {
        val cache = ApplicationProvider.getApplicationContext<Context>().cacheDir
        var physical = cache.toPath().toAbsolutePath().normalize()
        // 应用挂载空间可能把用户目录映射为链接，测试先解析合法物理目录。
        // 生产扫描仍逐级拒绝链接，下面独立构造链接验证拒绝行为。
        repeat(40) {
            var prefix = physical.root
            var resolved = false
            for ((index, segment) in physical.withIndex()) {
                prefix = prefix.resolve(segment)
                if (android.system.OsConstants.S_ISLNK(Os.lstat(prefix.toString()).st_mode)) {
                    val target = java.nio.file.Paths.get(Os.readlink(prefix.toString()))
                    var replacement = if (target.isAbsolute) target else prefix.parent.resolve(target)
                    if (index + 1 < physical.nameCount) replacement = replacement.resolve(physical.subpath(index + 1, physical.nameCount))
                    physical = replacement.normalize()
                    resolved = true
                    break
                }
            }
            if (!resolved) return File(physical.toFile(), "runtime-file-device-${UUID.randomUUID()}").apply { check(mkdirs()) }
        }
        error("合成目录链接层数超限")
    }

    private fun descriptors(): Int = File("/proc/self/fd").list()!!.size

    @Test fun androidDescriptorPrerequisitesAreAvailable() {
        val root = root().toPath().toAbsolutePath().normalize()
        assertTrue("root exists", Files.exists(root, java.nio.file.LinkOption.NOFOLLOW_LINKS))
        assertFalse("root is link", Files.isSymbolicLink(root))
        assertTrue("root directory", Files.isDirectory(root, java.nio.file.LinkOption.NOFOLLOW_LINKS))
        assertTrue("root readable", Files.isReadable(root))
        val base = Os.open("/", 0x200000 or 0x80000 or android.system.OsConstants.O_NOFOLLOW, 0)
        var directory = try { android.os.ParcelFileDescriptor.dup(base) } finally { Os.close(base) }
        try {
            for ((index, segment) in root.withIndex()) {
                val raw = Os.open("/proc/self/fd/${directory.fd}/$segment", 0x200000 or 0x80000 or android.system.OsConstants.O_NOFOLLOW, 0)
                val child = try { android.os.ParcelFileDescriptor.dup(raw) } finally { Os.close(raw) }
                directory.close()
                directory = child
                assertTrue("ancestor directory $index $segment mode=${Os.fstat(directory.fileDescriptor).st_mode}",
                    android.system.OsConstants.S_ISDIR(Os.fstat(directory.fileDescriptor).st_mode))
            }
            assertFalse(
                "新建的空目录可通过描述符枚举，且没有条目",
                Files.newDirectoryStream(File("/proc/self/fd/${directory.fd}").toPath()).use { it.iterator().hasNext() },
            )
        } finally { directory.close() }
    }

    @Test fun defaultAndroidProviderCountsMetadataWithoutChangingFiles() = runBlocking {
        val root = root()
        val controlled = File(root, "dusk-12345678-1234-1234-1234-123456789abc.zip").apply { writeBytes(ByteArray(3)) }
        File(root, "business.zip").writeBytes(ByteArray(7))
        val before = root.walkTopDown().associate { it.relativeTo(root).path to it.lastModified() }
        val result = RuntimeFileStatsSource().scan(root, "fixture") { RuntimeFileStatsSource.diagnosticName.matches(it) }
        assertEquals(LoadState.AVAILABLE, result.state)
        assertEquals(1L, result.count)
        assertEquals(3L, result.bytes)
        assertEquals(before, root.walkTopDown().associate { it.relativeTo(root).path to it.lastModified() })
        assertEquals(3L, controlled.length())
    }

    @Test fun executeOnlyAncestorDoesNotRequireEnumeration() = runBlocking {
        val parent = root()
        val directory = File(parent, "child").apply { check(mkdir()) }
        File(directory, "fixture").writeBytes(ByteArray(4))
        Os.chmod(parent.path, 0b001000000)
        try {
            val result = RuntimeFileStatsSource().scan(directory, "fixture")
            assertEquals(LoadState.AVAILABLE, result.state)
            assertEquals(4L, result.bytes)
        } finally { Os.chmod(parent.path, 0b111000000) }
    }

    @Test fun rootAndAncestorLinksAreRejected() = runBlocking {
        val root = root()
        val outside = File(root, "outside").apply { check(mkdir()) }
        File(outside, "private").writeBytes(ByteArray(900))
        val alias = File(root, "alias")
        Os.symlink(outside.path, alias.path)
        assertEquals(LoadState.ERROR, RuntimeFileStatsSource().scan(alias, "fixture").state)
        val inside = File(outside, "inside").apply { check(mkdir()) }
        File(inside, "private").writeBytes(ByteArray(900))
        val result = RuntimeFileStatsSource().scan(File(alias, "inside"), "fixture")
        assertEquals(LoadState.ERROR, result.state)
        assertNull(result.bytes)
    }

    @Test fun childLinksAndFifoAreNeverOpenedAsContent() = runBlocking {
        val root = root()
        val outside = root()
        File(outside, "private").writeBytes(ByteArray(900))
        File(root, "safe").writeBytes(ByteArray(4))
        Os.symlink(outside.path, File(root, "directory-link").path)
        Os.symlink(File(outside, "private").path, File(root, "file-link").path)
        Os.mkfifo(File(root, "fifo").path, 0b110000000)
        val result = withTimeout(5_000) { RuntimeFileStatsSource().scan(root, "fixture") }
        assertEquals(LoadState.PARTIAL, result.state)
        assertEquals(1L, result.count)
        assertEquals(4L, result.bytes)
    }

    @Test fun renamedRootContinuesThroughPinnedDescriptor() = runBlocking {
        val parent = root()
        val original = File(parent, "original").apply { check(mkdir()) }
        repeat(3) { File(original, "file-$it").writeBytes(ByteArray(2)) }
        val outside = File(parent, "outside").apply { check(mkdir()) }
        File(outside, "private").writeBytes(ByteArray(900))
        var swapped = false
        val result = RuntimeFileStatsSource().scan(original, "fixture") {
            if (!swapped) {
                check(original.renameTo(File(parent, "moved")))
                Os.symlink(outside.path, original.path)
                swapped = true
            }
            true
        }
        assertTrue(swapped)
        assertEquals(LoadState.AVAILABLE, result.state)
        assertEquals(3L, result.count)
        assertEquals(6L, result.bytes)
    }

    @Test fun entryAndDepthLimitsReturnPartialResults() = runBlocking {
        val root = root()
        repeat(8) { File(root, "file-$it").writeBytes(ByteArray(2)) }
        val limited = RuntimeFileStatsSource(maxEntries = 3).scan(root, "fixture")
        assertEquals(LoadState.PARTIAL, limited.state)
        assertEquals(3L, limited.count)
        var child = root
        repeat(6) { child = File(child, "level-$it").apply { check(mkdir()) } }
        File(child, "too-deep").writeBytes(ByteArray(900))
        val depth = RuntimeFileStatsSource().scan(root, "fixture")
        assertEquals(LoadState.PARTIAL, depth.state)
        assertEquals(16L, depth.bytes)
    }

    @Test fun elapsedBudgetAndParentCancellationCloseDescriptors() = runBlocking {
        val root = root()
        repeat(30) { File(root, "file-$it").writeBytes(ByteArray(2)) }
        val elapsed = AtomicLong(0)
        val result = RuntimeFileStatsSource(clock = { elapsed.get() }).scan(root, "fixture") {
            elapsed.set(2_001); true
        }
        assertEquals(LoadState.PARTIAL, result.state)
        assertEquals(1L, result.count)
        val entered = CompletableDeferred<Unit>()
        val release = java.util.concurrent.CountDownLatch(1)
        val before = descriptors()
        val scan = launch(Dispatchers.Default) {
            RuntimeFileStatsSource().scan(root, "fixture") {
                entered.complete(Unit); check(release.await(5, java.util.concurrent.TimeUnit.SECONDS)); true
            }
        }
        withTimeout(5_000) { entered.await() }
        scan.cancel()
        release.countDown()
        scan.cancelAndJoin()
        assertTrue(descriptors() <= before + 1)
    }

    @Test fun normalAndExceptionalRepeatedScansDoNotLeakDescriptors() = runBlocking {
        val root = root()
        File(root, "fixture").writeBytes(ByteArray(2))
        RuntimeFileStatsSource().scan(root, "warmup")
        val before = descriptors()
        repeat(30) {
            assertEquals(LoadState.AVAILABLE, RuntimeFileStatsSource().scan(root, "fixture").state)
            val failure = RuntimeFileStatsSource().scan(root, "fixture") { error("private-path") }
            assertEquals(LoadState.PARTIAL, failure.state)
            assertFalse(failure.toString().contains("private-path"))
        }
        assertTrue(descriptors() <= before + 1)
    }

    @Test fun ordinaryInjectedDirectoryStreamStillFailsClosed() = runBlocking {
        val root = root()
        File(root, "fixture").writeBytes(ByteArray(2))
        var closed = false
        val result = RuntimeFileStatsSource(openDirectory = {
            object : java.nio.file.DirectoryStream<java.nio.file.Path> {
                override fun iterator(): MutableIterator<java.nio.file.Path> = mutableListOf<java.nio.file.Path>().iterator()
                override fun close() { closed = true }
            }
        }).scan(root, "fixture")
        assertEquals(LoadState.UNSUPPORTED, result.state)
        assertNull(result.bytes)
        assertTrue(closed)
    }
}
