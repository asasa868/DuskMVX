/**
 * @projectName com.lzq.dusk.debug.observe
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 10:45
 * @version 2.11.0
 * @description 分区加载取消与隐私回归
 *
 * 使用可控数据源验证重复刷新、局部失败及未知数值，不连接真实网络。
 */
package com.lzq.dusk.debug.observe

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.debug.plugin.DebugConfig
import com.lzq.dusk.debug.plugin.DebugRuntime
import java.io.File
import java.util.UUID
import java.nio.file.Path
import java.nio.file.Files
import java.nio.file.DirectoryStream
import java.nio.file.SecureDirectoryStream
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.attribute.BasicFileAttributeView
import java.lang.reflect.Proxy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class RuntimeSnapshotLoaderTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()

    @Before fun enable() {
        DebugRuntime.install(DuskContainer.current().apply { isDebug = true }, DebugConfig())
    }

    @After fun reset() { DebugRuntime.reset(); DuskContainer.reset() }

    @Test fun unknownValuesRemainUnknownAndAllValuesAreMasked() {
        val stat = RuntimeCacheStat("image", LoadState.NOT_PROVIDED)
        assertNull(stat.count)
        assertNull(stat.bytes)
        assertEquals("••••", runtimeValue("ordinary-email@example.test", false))
        assertEquals("••••", runtimeValue(null, false))
        assertEquals(256, runtimeValue("x".repeat(1_000), true).length)
    }

    @Test fun changedSnapshotPublishesAndIdenticalSnapshotKeepsIdentity() = runTest {
        var bytes = 4L
        val loader = RuntimeSnapshotLoader(app, RuntimeDataSources(cache = {
            listOf(RuntimeCacheStat("fixture", LoadState.AVAILABLE, 1, bytes))
        }))
        assertTrue(loader.refresh(RuntimeSection.CACHE))
        val first = loader.state.value
        assertTrue(loader.refresh(RuntimeSection.CACHE))
        assertSame(first, loader.state.value)
        bytes = 8L
        loader.refresh(RuntimeSection.CACHE)
        assertEquals(8L, loader.state.value.cache.data!!.single().bytes)
    }

    @Test fun sectionFailurePreservesOtherSuccessAndDropsExceptionMessage() = runTest {
        val loader = RuntimeSnapshotLoader(app, RuntimeDataSources(
            cache = { listOf(RuntimeCacheStat("fixture", LoadState.AVAILABLE, 1, 4)) },
            localData = { error("SELECT password FROM /private/secret") },
        ))
        loader.refresh(RuntimeSection.CACHE)
        val successfulCache = loader.state.value.cache
        assertFalse(loader.refresh(RuntimeSection.LOCAL_DATA))
        assertEquals(successfulCache, loader.state.value.cache)
        assertEquals(LoadState.ERROR, loader.state.value.localData.state)
        assertFalse(loader.state.value.toString().contains("password"))
    }

    @Test fun duplicateRefreshDoesNotStartAnotherRead() = runTest {
        val release = CompletableDeferred<Unit>()
        var calls = 0
        val loader = RuntimeSnapshotLoader(app, RuntimeDataSources(cache = {
            calls++; release.await(); emptyList()
        }))
        val first = launch { loader.refresh(RuntimeSection.CACHE) }
        runCurrent()
        assertFalse(loader.refresh(RuntimeSection.CACHE))
        assertEquals(1, calls)
        release.complete(Unit)
        first.join()
    }

    @Test fun timeoutIsErrorInsteadOfSuccessfulEmptyPartition() = runTest {
        val loader = RuntimeSnapshotLoader(app, RuntimeDataSources(cache = { awaitCancellation() }))
        assertFalse(loader.refresh(RuntimeSection.CACHE))
        assertEquals("TIMEOUT", loader.state.value.cache.failure?.classification)
        assertNull(loader.state.value.cache.data)
    }

    @Test fun leavingCancelsReadAndClearDiscardsSensitiveData() = runTest {
        var finished = false
        val loader = RuntimeSnapshotLoader(app, RuntimeDataSources(cache = {
            try { awaitCancellation() } finally { finished = true }
        }))
        val read = launch { loader.refresh(RuntimeSection.CACHE) }
        runCurrent()
        loader.clear()
        read.cancelAndJoin()
        assertTrue(finished)
        assertEquals(RuntimeSnapshot(), loader.state.value)
    }

    @Test fun disabledDebugDoesNotCallProvider() = runTest {
        DebugRuntime.reset()
        var called = false
        val loader = RuntimeSnapshotLoader(app, RuntimeDataSources(cache = { called = true; emptyList() }))
        assertFalse(loader.refresh(RuntimeSection.CACHE))
        assertFalse(called)
    }

    @Test fun fileStatisticsOnlyCountControlledNamesAndDoNotMutateFiles() = runBlocking {
        val directory = File(app.cacheDir, "runtime-stat-${UUID.randomUUID()}").apply { mkdirs() }
        val controlled = File(directory, "dusk-12345678-1234-1234-1234-123456789abc.zip").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        File(directory, "dusk-invalid.zip").writeText("private")
        File(directory, "business.zip").writeText("business")
        val modified = controlled.lastModified()
        val fileCount = directory.list()!!.size
        val stat = RuntimeFileStatsSource(openDirectory = ::controlledDirectory).scan(directory, "diagnostics") { RuntimeFileStatsSource.diagnosticName.matches(it) }
        assertEquals(LoadState.AVAILABLE, stat.state)
        assertEquals(1L, stat.count)
        assertEquals(3L, stat.bytes)
        assertEquals(modified, controlled.lastModified())
        assertEquals(fileCount, directory.list()!!.size)
    }

    @Test fun missingDirectoryIsNotInitializedAndEntryFailureIsPartial() = runBlocking {
        val missing = File(app.cacheDir, "runtime-missing-${UUID.randomUUID()}")
        val unknown = RuntimeFileStatsSource().scan(missing, "missing")
        assertEquals(LoadState.NOT_INITIALIZED, unknown.state)
        assertNull(unknown.bytes)
        val directory = File(app.cacheDir, "runtime-partial-${UUID.randomUUID()}").apply { mkdirs() }
        File(directory, "synthetic").writeText("x")
        val partial = RuntimeFileStatsSource(openDirectory = ::controlledDirectory).scan(directory, "partial") { throw java.nio.file.NoSuchFileException("private") }
        assertEquals(LoadState.PARTIAL, partial.state)
        assertTrue(partial.partial)
        assertFalse(partial.toString().contains("private"))
    }

    // 用具体接口固定路径类型，让代理转换可以在运行时检查。
    private interface PathDirectoryStream : SecureDirectoryStream<Path>

    private fun controlledDirectory(root: Path): DirectoryStream<Path> {
        var opened: DirectoryStream<Path>? = null
        return Proxy.newProxyInstance(javaClass.classLoader, arrayOf(PathDirectoryStream::class.java)) { _, method, arguments ->
            when (method.name) {
                "iterator" -> Files.newDirectoryStream(root).also { opened = it }.iterator()
                "close" -> { opened?.close(); Unit }
                "newDirectoryStream" -> {
                    val path = root.resolve(arguments!![0] as Path)
                    check(!Files.isSymbolicLink(path))
                    controlledDirectory(path)
                }
                "getFileAttributeView" -> Files.getFileAttributeView(
                    root.resolve(arguments!![0] as Path), BasicFileAttributeView::class.java, NOFOLLOW_LINKS,
                )
                else -> throw AssertionError("统计不允许写入操作")
            }
        } as PathDirectoryStream
    }
}
