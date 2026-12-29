/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:05
 * @version 2.1.0
 * @description: 应用内更新编排器测试
 *
 * 覆盖 SHA-256 校验、失败清理、进度单调化、下载取消、https 校验、
 * 包名与版本核对、FileProvider 清单配置与系统安装 Intent 构造。
 */
package com.lzq.dusk.core.update

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.testing.fakes.FakeDuskClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** 记录调用参数的假下载器，可控制写入内容与进度序列。 */
private class RecordingDownloader(
    private val body: ByteArray = ByteArray(0),
    private val progress: List<Pair<Long, Long?>> = emptyList(),
    private val afterWrite: (suspend (File) -> Unit)? = null,
) : DuskUpdateDownloader {
    var requestedUrl: String? = null

    override suspend fun download(url: String, target: File, onProgress: (Long, Long?) -> Unit) {
        requestedUrl = url
        target.parentFile?.mkdirs()
        if (body.isNotEmpty()) target.writeBytes(body)
        progress.forEach { (downloaded, total) -> onProgress(downloaded, total) }
        afterWrite?.invoke(target)
    }
}

/** 记录调用参数的假 Uri 工厂，默认返回与 FileProvider 同形的 content Uri。 */
private class RecordingUriFactory : DuskUpdateUriFactory {
    var context: Context? = null
    var authority: String? = null
    var file: File? = null
    var failure: Throwable? = null

    override fun create(context: Context, authority: String, file: File): Uri {
        this.context = context
        this.authority = authority
        this.file = file
        failure?.let { throw it }
        return Uri.parse("content://$authority/dusk_update/${file.name}")
    }
}

@RunWith(RobolectricTestRunner::class)
class DuskUpdaterTest {
    private lateinit var application: Application
    private lateinit var directory: File
    private lateinit var clock: FakeDuskClock

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        directory = File(application.cacheDir, "dusk-update")
        directory.deleteRecursively()
        clock = FakeDuskClock(1_000L)
    }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    @Test
    fun downloadVerifiesShaAndReturnsFinalFile() = runTest {
        val body = "dusk-update-body".toByteArray()
        val updater = updater(downloader = RecordingDownloader(body = body))

        val file = updater.download(info(body))

        assertTrue("下载结果应为存在的文件", file.isFile)
        assertTrue("文件名应以 apk 结尾", file.name.endsWith(".apk"))
        assertEquals("下载内容应与来源一致", body.toList(), file.readBytes().toList())
        assertEquals("不应残留 .part 暂存文件", 0, fileCount { it.name.endsWith(".part") })
        assertEquals("应记录下载时间", 1_000L, updater.lastDownloadAtMillis())
    }

    @Test
    fun downloadRejectsShaMismatchAndCleansUp() = runTest {
        val body = "mismatched".toByteArray()
        val updater = updater(downloader = RecordingDownloader(body = body))

        val error = runCatching { updater.download(info(body).copy(sha256 = "0".repeat(64))) }.exceptionOrNull()

        assertTrue("应抛出更新异常", error is DuskUpdateException)
        assertEquals("摘要不符属于校验失败", DuskUpdateError.VERIFICATION_FAILED, (error as DuskUpdateException).reason)
        assertTrue("校验失败后目录必须清空", isEmptyDirectory())
    }

    @Test
    fun downloadRejectsSizeMismatchAndCleansUp() = runTest {
        val body = "short".toByteArray()
        val updater = updater(downloader = RecordingDownloader(body = body))

        val error = runCatching { updater.download(info(body).copy(sizeBytes = 999L)) }.exceptionOrNull()

        assertTrue("应抛出更新异常", error is DuskUpdateException)
        error as DuskUpdateException
        assertEquals(DuskUpdateError.VERIFICATION_FAILED, error.reason)
        assertEquals(
            "dusk_error_update_apk_size_mismatch_expected_bytes_actual_bytes",
            error.errorKey.value,
        )
        assertEquals(
            DuskErrorText.resolve(
                application,
                DuskErrorKey("dusk_error_update_apk_size_mismatch_expected_bytes_actual_bytes"),
                999L,
                body.size.toLong(),
            ),
            error.message,
        )
        assertTrue(error.message.orEmpty().contains("999"))
        assertTrue(error.message.orEmpty().contains(body.size.toString()))
        assertTrue("大小不符后目录必须清空", isEmptyDirectory())
    }

    @Test
    fun downloadForwardsMonotonicProgressOnly() = runTest {
        val body = "0123456789".toByteArray()
        val emitted = mutableListOf<Pair<Long, Long?>>()
        val downloader = RecordingDownloader(
            body = body,
            progress = listOf(3L to 10L, 1L to 10L, 7L to 10L, 7L to 10L, 10L to 10L),
        )

        updater(downloader = downloader).download(info(body)) { downloaded, total ->
            emitted += downloaded to total
        }

        assertEquals(
            "回退与重复进度必须被丢弃",
            listOf(3L to 10L, 7L to 10L, 10L to 10L),
            emitted,
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun downloadCancellationCleansPartialFile() = runTest {
        val downloader = DuskUpdateDownloader { _, target, onProgress ->
            target.parentFile?.mkdirs()
            target.writeBytes(ByteArray(16))
            onProgress(16, 64)
            awaitCancellation()
        }
        val updater = updater(downloader = downloader)
        val updateInfo = info(ByteArray(64), versionCode = 42L)

        val job = launch { updater.download(updateInfo) }
        runCurrent()
        assertEquals("下载中应存在 .part 暂存文件", 1, fileCount { it.name.endsWith(".part") })

        job.cancelAndJoin()

        assertTrue("取消后必须清空暂存文件", isEmptyDirectory())
        assertNull("取消不应记录下载时间", updater.lastDownloadAtMillis())
    }

    @Test
    fun concurrentUpdatersPublishSameTargetIndependently() = runTest {
        val body = "same-update".toByteArray()
        val update = info(body)
        val firstPart = CompletableDeferred<File>()
        val resume = CompletableDeferred<Unit>()
        val first = updater(downloader = RecordingDownloader(body) { part ->
            firstPart.complete(part)
            resume.await()
        })
        val secondPart = CompletableDeferred<File>()
        val second = updater(downloader = RecordingDownloader(body) { secondPart.complete(it) })

        val pending = async { first.download(update) }
        val part = firstPart.await()
        assertEquals(0, fileCount { it.name.endsWith(".apk") })
        val published = second.download(update)
        assertTrue(part != secondPart.await())
        assertEquals(directory, part.parentFile)
        assertEquals(body.toList(), part.readBytes().toList())
        assertEquals(body.toList(), published.readBytes().toList())
        assertNull(first.lastDownloadAtMillis())
        resume.complete(Unit)

        assertEquals(published, pending.await())
        assertEquals(body.toList(), published.readBytes().toList())
        assertEquals(listOf(published), directory.listFiles()!!.toList())
        assertEquals(1_000L, first.lastDownloadAtMillis())
        assertEquals(1_000L, second.lastDownloadAtMillis())
    }

    @Test
    fun cancellationAndFailuresKeepOtherPartAndPublishedFile() = runTest {
        val body = "verified".toByteArray()
        val update = info(body)
        val published = updater(downloader = RecordingDownloader(body)).download(update)
        val survivorPart = CompletableDeferred<File>()
        val resume = CompletableDeferred<Unit>()
        val survivor = updater(downloader = RecordingDownloader(body) {
            survivorPart.complete(it)
            resume.await()
        })
        val pending = async { survivor.download(update) }
        val part = survivorPart.await()
        val cancelledPart = CompletableDeferred<File>()
        val cancelled = updater(downloader = RecordingDownloader(byteArrayOf(1)) {
            cancelledPart.complete(it)
            awaitCancellation()
        })
        val job = launch { cancelled.download(update) }
        val abandoned = cancelledPart.await()
        assertTrue(abandoned != part && abandoned.isFile && part.isFile)
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertFalse(abandoned.exists())
        assertNull(cancelled.lastDownloadAtMillis())

        val failing = updater(downloader = RecordingDownloader(body) { throw IOException("下载中断") })
        val failed = runCatching { failing.download(update) }.exceptionOrNull()
        assertEquals(DuskUpdateError.DOWNLOAD_FAILED, (failed as DuskUpdateException).reason)
        assertTrue(failed.cause is IOException)
        assertNull(failing.lastDownloadAtMillis())
        val corrupt = updater(downloader = RecordingDownloader(ByteArray(body.size)))
        val mismatch = runCatching { corrupt.download(update) }.exceptionOrNull()
        assertEquals(DuskUpdateError.VERIFICATION_FAILED, (mismatch as DuskUpdateException).reason)
        assertNull(corrupt.lastDownloadAtMillis())
        assertEquals(setOf(part, published), directory.listFiles()!!.toSet())
        assertEquals(body.toList(), part.readBytes().toList())
        assertEquals(body.toList(), published.readBytes().toList())

        resume.complete(Unit)
        assertEquals(published, pending.await())
        assertEquals(listOf(published), directory.listFiles()!!.toList())
    }

    @Test
    fun differentTargetsCanFinishWhileOneDownloadIsPaused() = runTest {
        val body = "parallel".toByteArray()
        val started = CompletableDeferred<Unit>()
        val paused = updater(downloader = RecordingDownloader(body) {
            started.complete(Unit)
            awaitCancellation()
        })
        val job = launch { paused.download(info(body)) }
        started.await()
        val other = updater(downloader = RecordingDownloader(body)).download(info(body, versionCode = 43L))
        assertTrue(job.isActive)
        job.cancelAndJoin()
        assertEquals(body.toList(), other.readBytes().toList())
        assertEquals(listOf(other), directory.listFiles()!!.toList())
    }

    @Test
    fun failedPublishCleansOnlyItsPartAndDoesNotRecordDownload() = runTest {
        val body = "publish".toByteArray()
        val update = info(body)
        val target = File(directory, "dusk-42-${update.sha256.take(12)}.apk")
        assertTrue(target.mkdirs())
        val marker = File(target, "marker").apply { writeText("keep") }
        val updater = updater(downloader = RecordingDownloader(body))

        val failure = runCatching { updater.download(update) }.exceptionOrNull()

        assertEquals(DuskUpdateError.DOWNLOAD_FAILED, (failure as DuskUpdateException).reason)
        assertNull(updater.lastDownloadAtMillis())
        assertEquals("keep", marker.readText())
        assertEquals(listOf(target), directory.listFiles()!!.toList())
    }

    @Test
    fun downloadCleansStaleFrameworkArtifactsAndKeepsHostAndRecentFiles() = runTest {
        directory.mkdirs()
        val stalePart = File(directory, "dusk-download-old.part").apply { writeText("stale-part") }
        val staleApk = File(directory, "dusk-40-0123456789ab.apk").apply { writeText("stale-apk") }
        val hostApk = File(directory, "host.apk").apply { writeText("host-apk") }
        val hostPart = File(directory, "host.part").apply { writeText("host-part") }
        val recentPart = File(directory, "dusk-download-new.part").apply { writeText("recent-part") }
        val recentApk = File(directory, "dusk-41-abcdef012345.apk").apply { writeText("recent-apk") }
        listOf(stalePart, staleApk, hostApk, hostPart).forEach { assertTrue(it.setLastModified(1L)) }

        val body = "fresh-update".toByteArray()
        val published = updater(downloader = RecordingDownloader(body)).download(info(body))

        assertFalse("陈旧框架暂存文件应清理", stalePart.exists())
        assertFalse("过期框架安装包应清理", staleApk.exists())
        assertTrue("宿主 APK 不得删除", hostApk.isFile)
        assertTrue("宿主暂存文件不得删除", hostPart.isFile)
        assertTrue("活跃框架暂存文件不得删除", recentPart.isFile)
        assertTrue("未过期框架安装包不得删除", recentApk.isFile)
        assertTrue("本次下载结果应存在", published.isFile)
    }

    @Test
    fun checkRejectsNonHttpsUrl() = runTest {
        val updater = updater(
            source = DuskUpdateSource {
                DuskUpdateInfo(2L, "2.1.0", "http://example.com/app.apk", "a".repeat(64))
            },
        )

        val error = runCatching { updater.check(1L) }.exceptionOrNull()

        assertTrue("应抛出更新异常", error is DuskUpdateException)
        assertEquals(DuskUpdateError.VERIFICATION_FAILED, (error as DuskUpdateException).reason)
        assertNull("校验失败的查询不得推进最近成功查询时间", updater.lastCheckAtMillis())
    }

    @Test
    fun checkRejectsInvalidSha() = runTest {
        val updater = updater(
            source = DuskUpdateSource {
                DuskUpdateInfo(2L, "2.1.0", "https://example.com/app.apk", "not-a-sha")
            },
        )

        val error = runCatching { updater.check(1L) }.exceptionOrNull()

        assertTrue("应抛出更新异常", error is DuskUpdateException)
        assertEquals(DuskUpdateError.VERIFICATION_FAILED, (error as DuskUpdateException).reason)
        assertNull("校验失败的查询不得推进最近成功查询时间", updater.lastCheckAtMillis())
    }

    @Test
    fun checkReturnsNullWhenSourceHasNoUpdate() = runTest {
        assertNull("来源返回空表示无更新", updater().check(1L))
    }

    @Test
    fun checkDropsVersionNotNewerThanCurrent() = runTest {
        val updater = updater(
            source = DuskUpdateSource {
                DuskUpdateInfo(3L, "2.1.0", "https://example.com/app.apk", "a".repeat(64))
            },
        )

        assertNull("同版本不应视为更新", updater.check(3L))
        assertNull("旧版本不应视为更新", updater.check(4L))
        assertNotNull("更高版本应返回更新", updater.check(2L))
    }

    @Test
    fun manifestDeclaresUpdateFileProviderWithCachePath() {
        val authority = "${application.packageName}.dusk.update"

        val provider = application.packageManager.resolveContentProvider(authority, PackageManager.GET_META_DATA)

        assertNotNull("库清单必须合并出更新 FileProvider", provider)
        assertFalse("更新 Provider 不得导出", provider!!.exported)
        assertTrue("更新 Provider 必须允许临时授予 Uri 权限", provider.grantUriPermissions)
        val resourceId = provider.metaData?.getInt("android.support.FILE_PROVIDER_PATHS") ?: 0
        assertTrue("Provider 必须声明 paths meta-data", resourceId != 0)

        val parser = application.resources.getXml(resourceId)
        val roots = mutableListOf<Pair<String?, String?>>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "cache-path") {
                roots += parser.getAttributeValue(null, "name") to parser.getAttributeValue(null, "path")
            }
            event = parser.next()
        }

        assertEquals("只应声明一个更新缓存根", listOf("dusk_update" to "dusk-update/"), roots)
    }

    @Test
    fun contentUriUsesUpdateAuthorityAndInstallerFile() {
        val uriFactory = RecordingUriFactory()
        val file = writeApk("uri.apk")

        val uri = updater(uriFactory = uriFactory).contentUriFor(file)

        assertEquals("必须以 applicationId 为前缀构造 authority", "${application.packageName}.dusk.update", uriFactory.authority)
        assertEquals("必须传入安装包自身", file, uriFactory.file)
        assertEquals("content", uri.scheme)
        assertEquals("${application.packageName}.dusk.update", uri.authority)
    }

    @Test
    fun installLaunchesSystemInstallerIntent() {
        val uriFactory = RecordingUriFactory()
        val file = writeApk("install.apk")

        updater(
            inspector = DuskArchiveInspector { DuskArchiveInfo(application.packageName, 42L) },
            uriFactory = uriFactory,
        ).install(file, infoFor(file, versionCode = 42L))

        val intent = shadowOf(application).nextStartedActivity
        assertNotNull("必须发起安装 Intent", intent)
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("application/vnd.android.package-archive", intent.type)
        assertTrue("必须授予读 Uri 权限", intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertTrue("必须使用新任务栈", intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertEquals(
            "content://${application.packageName}.dusk.update/dusk_update/install.apk",
            intent.data.toString(),
        )
    }

    @Test
    fun installUsesRecordedInfoAfterDownload() = runTest {
        val body = "apk-bytes".toByteArray()
        val updater = updater(
            downloader = RecordingDownloader(body = body),
            inspector = DuskArchiveInspector { DuskArchiveInfo(application.packageName, 42L) },
        )

        val file = updater.download(info(body, versionCode = 42L))
        updater.install(file)

        assertNotNull("下载记录应可直接用于安装", shadowOf(application).nextStartedActivity)
    }

    @Test
    fun installOnIoRechecksDownloadedFileAndArchiveOffCallerThread() = runTest {
        val caller = Thread.currentThread()
        val checks = mutableListOf<Pair<File, Thread>>()
        var inspectionThread: Thread? = null
        val body = "verified-apk".toByteArray()
        val updater = updater(
            downloader = RecordingDownloader(body),
            checksum = { file ->
                checks += file to Thread.currentThread()
                computeSha256Hex(file)
            },
            inspector = DuskArchiveInspector {
                inspectionThread = Thread.currentThread()
                DuskArchiveInfo(application.packageName, 42L)
            },
        )
        val apk = updater.download(info(body))

        withContext(Dispatchers.IO) { updater.install(apk) }

        assertEquals(2, checks.size)
        assertTrue(checks.first().first.name.endsWith(".part"))
        assertEquals(apk, checks.last().first)
        assertTrue(checks.all { it.second !== caller })
        assertEquals(checks.last().second, inspectionThread)
        assertNotNull(shadowOf(application).nextStartedActivity)
    }

    @Test
    fun installOnIoPropagatesChecksumCancellationWithoutLaunchingInstaller() = runTest {
        val body = "cancel-install".toByteArray()
        val updater = updater(
            downloader = RecordingDownloader(body),
            checksum = { file ->
                if (file.name.endsWith(".apk")) throw CancellationException("取消安装校验")
                computeSha256Hex(file)
            },
        )
        val apk = updater.download(info(body))

        val error = runCatching { withContext(Dispatchers.IO) { updater.install(apk) } }.exceptionOrNull()

        assertTrue(error is CancellationException)
        assertTrue(apk.isFile)
        assertNull(shadowOf(application).nextStartedActivity)
    }

    @Test
    fun installOnIoRejectsChangedDownloadBeforeLaunchingInstaller() = runTest {
        val body = "initial".toByteArray()
        val updater = updater(downloader = RecordingDownloader(body))
        val apk = updater.download(info(body))
        apk.writeText("changed")

        val error = runCatching { withContext(Dispatchers.IO) { updater.install(apk) } }.exceptionOrNull()

        assertEquals(DuskUpdateError.VERIFICATION_FAILED, (error as DuskUpdateException).reason)
        assertFalse(apk.exists())
        assertNull(shadowOf(application).nextStartedActivity)
    }

    @Test
    fun installRecordedFrameworkFileCleansUpOnArchivePackageAndVersionFailures() = runTest {
        val body = "framework-apk".toByteArray()
        val cases = listOf(
            "非法归档" to (DuskArchiveInspector { null } to DuskUpdateError.VERIFICATION_FAILED),
            "包名不符" to (
                DuskArchiveInspector { DuskArchiveInfo("com.other.app", 42L) } to
                    DuskUpdateError.PACKAGE_MISMATCH
                ),
            "版本过低" to (
                DuskArchiveInspector { DuskArchiveInfo(application.packageName, 41L) } to
                    DuskUpdateError.VERSION_TOO_LOW
                ),
        )

        cases.forEach { (label, pair) ->
            val (inspector, expected) = pair
            val updater = updater(
                downloader = RecordingDownloader(body),
                inspector = inspector,
            )
            val apk = updater.download(info(body))

            val error = runCatching { updater.install(apk) }.exceptionOrNull()

            assertTrue("$label 应抛出更新异常", error is DuskUpdateException)
            assertEquals(label, expected, (error as DuskUpdateException).reason)
            assertFalse("$label 时应清理框架下载文件", apk.exists())
            assertNull("$label 时不得发起安装", shadowOf(application).nextStartedActivity)
        }
    }

    @Test
    fun installRejectsFileOutsideProviderRoots() {
        val uriFactory = RecordingUriFactory().apply { failure = IllegalArgumentException("不在共享目录") }
        val file = writeApk("outside.apk")

        val error = runCatching {
            updater(
                inspector = DuskArchiveInspector { DuskArchiveInfo(application.packageName, 42L) },
                uriFactory = uriFactory,
            ).install(file, infoFor(file, versionCode = 42L))
        }.exceptionOrNull()

        assertTrue("应抛出更新异常", error is DuskUpdateException)
        assertEquals(DuskUpdateError.VERIFICATION_FAILED, (error as DuskUpdateException).reason)
        assertTrue("Uri 构造失败不应删除已校验文件", file.exists())
    }

    @Test
    fun installRejectsInvalidInfoBeforeTouchingFile() {
        val cases = listOf(
            "负版本号" to { info: DuskUpdateInfo -> info.copy(versionCode = -1L) },
            "非 https 地址" to { info: DuskUpdateInfo -> info.copy(apkUrl = "http://example.com/app.apk") },
            "非法摘要" to { info: DuskUpdateInfo -> info.copy(sha256 = "not-a-sha") },
        )

        cases.forEach { (label, mutate) ->
            val file = writeApk("invalid-info-${label.hashCode()}.apk")
            val error = runCatching {
                updater(inspector = DuskArchiveInspector { DuskArchiveInfo(application.packageName, 42L) })
                    .install(file, mutate(infoFor(file)))
            }.exceptionOrNull()

            assertTrue("$label 必须被拒绝", error is DuskUpdateException)
            assertEquals(label, DuskUpdateError.VERIFICATION_FAILED, (error as DuskUpdateException).reason)
            assertTrue("$label 属于信息本身非法，不应删除宿主文件", file.exists())
        }
    }

    @Test
    fun installRejectsHostFileChecksumMismatchAndKeepsOriginal() {
        val file = writeApk("dusk-42-0123456789ab.apk")
        val original = file.readBytes()
        val info = infoFor(file).copy(sha256 = "0".repeat(64))

        val error = runCatching {
            updater(inspector = DuskArchiveInspector { DuskArchiveInfo(application.packageName, 42L) })
                .install(file, info)
        }.exceptionOrNull()

        assertTrue("摘要不符必须被拒绝", error is DuskUpdateException)
        assertEquals(DuskUpdateError.VERIFICATION_FAILED, (error as DuskUpdateException).reason)
        assertTrue("宿主文件摘要不符也必须保留", file.exists())
        assertTrue("宿主文件原内容必须保留", file.readBytes().contentEquals(original))
        assertNull("摘要不符不得发起安装", shadowOf(application).nextStartedActivity)
    }

    @Test
    fun installRejectsHostInvalidArchiveAndKeepsOriginal() {
        val file = writeApk("invalid-archive.apk")
        val original = file.readBytes()

        val error = runCatching {
            updater(inspector = DuskArchiveInspector { null }).install(file, infoFor(file))
        }.exceptionOrNull()

        assertTrue("非法归档必须被拒绝", error is DuskUpdateException)
        assertEquals(DuskUpdateError.VERIFICATION_FAILED, (error as DuskUpdateException).reason)
        assertTrue("宿主非法归档文件必须保留", file.exists())
        assertTrue("宿主文件原内容必须保留", file.readBytes().contentEquals(original))
        assertNull("非法归档不得发起安装", shadowOf(application).nextStartedActivity)
    }

    @Test
    fun installRejectsMissingHostFileWithoutCreatingIt() {
        val file = File(directory, "missing-host.apk")
        val info = DuskUpdateInfo(
            versionCode = 42L,
            versionName = "2.1.0",
            apkUrl = "https://example.com/app.apk",
            sha256 = "a".repeat(64),
            sizeBytes = null,
        )

        val error = runCatching { updater().install(file, info) }.exceptionOrNull()

        assertTrue("不存在的宿主文件必须被拒绝", error is DuskUpdateException)
        assertEquals(DuskUpdateError.VERIFICATION_FAILED, (error as DuskUpdateException).reason)
        assertFalse("拒绝不存在文件时不得创建文件", file.exists())
        assertNull("不存在文件不得发起安装", shadowOf(application).nextStartedActivity)
    }

    @Test
    fun installWithoutDownloadRecordKeepsFile() {
        val file = writeApk("orphan.apk")

        val error = runCatching { updater().install(file) }.exceptionOrNull()

        assertTrue("应抛出更新异常", error is DuskUpdateException)
        assertEquals(DuskUpdateError.VERIFICATION_FAILED, (error as DuskUpdateException).reason)
        assertTrue("无下载记录时不应删除宿主文件", file.exists())
    }

    @Test
    fun installRejectsHostPackageMismatchAndKeepsOriginal() {
        val file = writeApk("mismatch.apk")
        val original = file.readBytes()
        val updater = updater(inspector = DuskArchiveInspector { DuskArchiveInfo("com.other.app", 42L) })

        val error = runCatching { updater.install(file, infoFor(file)) }.exceptionOrNull()

        assertTrue("应抛出更新异常", error is DuskUpdateException)
        error as DuskUpdateException
        assertEquals(DuskUpdateError.PACKAGE_MISMATCH, error.reason)
        assertEquals("dusk_error_update_apk_package_does_not_match_application", error.errorKey.value)
        assertEquals(
            DuskErrorText.resolve(
                application,
                DuskErrorKey("dusk_error_update_apk_package_does_not_match_application"),
                "com.other.app",
                application.packageName,
            ),
            error.message,
        )
        assertTrue("宿主包名不符文件必须保留", file.exists())
        assertTrue("宿主文件原内容必须保留", file.readBytes().contentEquals(original))
    }

    @Test
    fun installRejectsHostLowerVersionAndKeepsOriginal() {
        val file = writeApk("old-version.apk")
        val original = file.readBytes()
        val updater = updater(inspector = DuskArchiveInspector { DuskArchiveInfo(application.packageName, 41L) })

        val error = runCatching { updater.install(file, infoFor(file, versionCode = 42L)) }.exceptionOrNull()

        assertTrue("应抛出更新异常", error is DuskUpdateException)
        assertEquals(DuskUpdateError.VERSION_TOO_LOW, (error as DuskUpdateException).reason)
        assertTrue("宿主版本过低文件必须保留", file.exists())
        assertTrue("宿主文件原内容必须保留", file.readBytes().contentEquals(original))
    }

    @Test
    fun installThrowsWhenNoInstallerAvailable() {
        val file = writeApk("no-installer.apk")
        shadowOf(application).checkActivities(true)
        val updater = updater(inspector = DuskArchiveInspector { DuskArchiveInfo(application.packageName, 42L) })

        val error = runCatching { updater.install(file, infoFor(file, versionCode = 42L)) }.exceptionOrNull()

        assertTrue("应抛出更新异常", error is DuskUpdateException)
        assertEquals(DuskUpdateError.INSTALLER_MISSING, (error as DuskUpdateException).reason)
        assertTrue("安装器缺失时不应删除已校验文件", file.exists())
    }

    private fun updater(
        source: DuskUpdateSource = DuskUpdateSource { null },
        downloader: DuskUpdateDownloader = RecordingDownloader(),
        inspector: DuskArchiveInspector = DuskArchiveInspector { null },
        uriFactory: DuskUpdateUriFactory = RecordingUriFactory(),
        checksum: (File) -> String = ::computeSha256Hex,
    ): DuskUpdater = DuskUpdater(
        context = application,
        source = source,
        downloader = downloader,
        directory = directory,
        clock = clock,
        archiveInspector = inspector,
        checksum = checksum,
        uriFactory = uriFactory,
    )

    private fun info(
        body: ByteArray,
        versionCode: Long = 42L,
        url: String = "https://example.com/app.apk",
    ): DuskUpdateInfo = DuskUpdateInfo(
        versionCode = versionCode,
        versionName = "2.1.0",
        apkUrl = url,
        sha256 = sha256(body),
        sizeBytes = body.size.toLong(),
    )

    private fun infoFor(file: File, versionCode: Long = 42L): DuskUpdateInfo = DuskUpdateInfo(
        versionCode = versionCode,
        versionName = "2.1.0",
        apkUrl = "https://example.com/app.apk",
        sha256 = sha256(file.readBytes()),
        sizeBytes = file.length(),
    )

    private fun writeApk(name: String): File {
        directory.mkdirs()
        return File(directory, name).apply { writeBytes("apk-placeholder".toByteArray()) }
    }

    private fun fileCount(predicate: (File) -> Boolean): Int = directory.listFiles()?.count(predicate) ?: 0

    private fun isEmptyDirectory(): Boolean = directory.listFiles().isNullOrEmpty()

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
