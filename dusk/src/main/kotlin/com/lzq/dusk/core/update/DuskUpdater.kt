/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 18:52
 * @version 2.1.0
 * @description: 应用内更新编排器与安全安装器
 *
 * 把「查询 → 下载 → SHA-256 校验 → 包名与版本核对 → FileProvider 安装」串成一条链，
 * 校验失败只清理框架下载的文件，显式传入的宿主文件始终保持原样；
 * 不自动弹窗，也不绑定分发渠道。
 */
package com.lzq.dusk.core.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.annotation.AnyThread
import androidx.annotation.WorkerThread
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.util.DuskClock
import com.lzq.dusk.core.util.writeDownloadFile

/** 安装包内的应用元信息，用于安装前核对包名与版本号。 */
internal data class DuskArchiveInfo(val packageName: String, val versionCode: Long)

/** 安装包元信息读取边界，单测注入假实现，避免依赖真实 APK 文件。 */
internal fun interface DuskArchiveInspector {
    /** 读取安装包元信息，无法解析时返回空值。 */
    fun inspect(file: File): DuskArchiveInfo?
}

/** FileProvider Uri 构造边界，单测注入替身，生产环境默认走 `FileProvider`。 */
internal fun interface DuskUpdateUriFactory {
    /** 把 [file] 转换为 [authority] 对应的 `content://` Uri。 */
    fun create(context: Context, authority: String, file: File): Uri
}

/** 生产实现：通过 FileProvider 生成安装包的 `content://` Uri。 */
internal object FileProviderUpdateUriFactory : DuskUpdateUriFactory {
    override fun create(context: Context, authority: String, file: File): Uri =
        FileProvider.getUriForFile(context, authority, file)
}

/** 基于 [PackageManager] 的安装包元信息读取实现。 */
internal class AndroidDuskArchiveInspector(
    private val packageManager: PackageManager,
) : DuskArchiveInspector {
    override fun inspect(file: File): DuskArchiveInfo? {
        val archive = packageManager.getPackageArchiveInfo(file.absolutePath, 0) ?: return null
        return DuskArchiveInfo(archive.packageName, PackageInfoCompat.getLongVersionCode(archive))
    }
}

/**
 * 应用内更新编排器。
 *
 * 只做三件事：查询（透传 [DuskUpdateSource]）、下载校验（大小 + SHA-256 + 原子落盘）、
 * 安全安装（FileProvider + 系统安装器）。
 *
 * 安装包默认暂存在 `cacheDir/dusk-update`，与库清单中 FileProvider 的
 * `res/xml/dusk_update_paths.xml` 声明保持一致；宿主自定义目录时必须落在其中。
 * 只有本实例下载并记录的规范化路径视为框架自有文件；显式传入的宿主文件在
 * 摘要、归档、包名或版本校验失败时不会被删除。
 *
 * 宿主需要在自身清单声明 `REQUEST_INSTALL_PACKAGES` 并引导用户开启「安装未知来源应用」；
 * `core` 库清单刻意不声明该权限，避免向所有消费端强加安装能力。
 *
 * @param context 任意上下文，内部只保留应用上下文，不持有页面。
 * @param source 更新来源。
 * @param downloader 下载实现；框架默认实现见 `network` 包的 `DuskOkHttpUpdateDownloader`，
 * 根包便捷入口为 `DuskUpdate.updater(source)`。
 * @param directory 安装包暂存目录，默认 `cacheDir/dusk-update`。
 * @param clock 时间读取实现，用于记录最近一次查询与下载时间。
 */
class DuskUpdater internal constructor(
    context: Context,
    private val source: DuskUpdateSource,
    private val downloader: DuskUpdateDownloader,
    private val directory: File,
    private val clock: DuskClock,
    private val archiveInspector: DuskArchiveInspector,
    private val checksum: (File) -> String,
    private val uriFactory: DuskUpdateUriFactory,
) {
    private val appContext: Context = context.applicationContext ?: context
    private val recordLock = Any()
    private val installRecords = HashMap<String, DuskUpdateInfo>()
    private val canonicalDirectory: File = canonicalFileOrNull(directory) ?: directory.absoluteFile

    @Volatile
    private var lastCheck: Long? = null

    @Volatile
    private var lastDownload: Long? = null

    /**
     * 创建使用指定下载器、默认暂存目录与容器时钟的更新编排器。
     *
     * @param context 任意上下文，内部转为应用上下文。
     * @param source 更新来源。
     * @param downloader 下载实现，必填；框架默认实现为 `network` 包的 `DuskOkHttpUpdateDownloader`。
     * @param directory 安装包暂存目录，默认 [defaultDirectory]。
     * @param clock 时间读取实现，默认取当前容器配置。
     */
    constructor(
        context: Context,
        source: DuskUpdateSource,
        downloader: DuskUpdateDownloader,
        directory: File = defaultDirectory(context),
        clock: DuskClock = DuskContainer.current().clock,
    ) : this(
        context = context,
        source = source,
        downloader = downloader,
        directory = directory,
        clock = clock,
        archiveInspector = AndroidDuskArchiveInspector(context.packageManager),
        checksum = ::computeSha256Hex,
        uriFactory = FileProviderUpdateUriFactory,
    )

    /**
     * 查询相对 [currentVersionCode] 的可用更新。
     *
     * 返回前会做基本合法性校验：下载地址必须为 https、`sha256` 必须为 64 位十六进制、
     * `versionCode` 必须大于 0；低于或等于当前版本的返回值按「无更新」处理。
     *
     * @param currentVersionCode 宿主当前版本号。
     * @return 可用更新；无更新或来源返回旧版本时为空值。
     * @throws DuskUpdateException 来源返回的信息不合法（原因 [DuskUpdateError.VERIFICATION_FAILED]）。
     */
    suspend fun check(currentVersionCode: Long): DuskUpdateInfo? {
        val info = source.check(currentVersionCode)
        if (info == null) {
            lastCheck = clock.nowMillis()
            return null
        }
        // 校验失败时 check 抛出异常，不得推进「最近一次成功查询」时间。
        validateInfo(info)
        lastCheck = clock.nowMillis()
        return info.takeIf { it.versionCode > currentVersionCode }
    }

    /**
     * 下载并校验安装包。
     *
     * 流程为：写入同目录独占的 `.part` 暂存文件 → 核对大小（[DuskUpdateInfo.sizeBytes] 非空时）
     * → 计算 SHA-256 → 原子改名为正式安装包。任一步失败都会删除暂存文件并抛出异常，
     * 成功后再调用 [install] 即可触发安装，无需再次传入更新信息。
     *
     * @param info 更新信息。
     * @param onProgress 进度回调，已做单调化处理：重复与回退的进度不会下发。
     * @return 校验通过的安装包文件。
     * @throws DuskUpdateException 下载失败、大小不符或 SHA-256 不匹配。
     * @throws CancellationException 协程取消，暂存文件已清理。
     */
    suspend fun download(
        info: DuskUpdateInfo,
        onProgress: (downloaded: Long, total: Long?) -> Unit = { _, _ -> },
    ): File {
        validateInfo(info)
        val finalFile = File(directory, fileNameOf(info))
        cleanupStaleArtifacts(exclude = finalFile)

        // 下载器不保证进度严格递增，这里统一平滑，避免宿主进度条回退。
        var highest = -1L
        val monotonic: (Long, Long?) -> Unit = { downloaded, total ->
            if (downloaded > highest) {
                highest = downloaded
                onProgress(downloaded, total)
            }
        }

        try {
            writeDownloadFile(finalFile) { part ->
                downloader.download(info.apkUrl, part, monotonic)
                withContext(Dispatchers.IO) {
                    info.sizeBytes?.let { expected ->
                        val actual = part.length()
                        if (actual != expected) {
                            throw DuskUpdateException.fromKey(
                                DuskUpdateError.VERIFICATION_FAILED,
                                DuskErrorKey("dusk_error_update_apk_size_mismatch_expected_bytes_actual_bytes"),
                                expected,
                                actual,
                                context = appContext,
                            )
                        }
                    }
                    verifyFileChecksum(part, info)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            throw error.asDownloadFailure()
        }

        val recordKey = canonicalFileOrNull(finalFile)?.absolutePath ?: finalFile.absolutePath
        synchronized(recordLock) { installRecords[recordKey] = info }
        lastDownload = clock.nowMillis()
        return finalFile
    }

    /**
     * 安装通过 [download] 得到的安装包。
     *
     * 只接受本实例下载并校验过的文件；找不到对应记录时拒绝安装，避免误装任意文件。
     * 安装前会在调用线程同步重算整包摘要并读取包名和版本，请在后台线程调用。
     *
     * @param file [download] 返回的安装包。
     * @throws DuskUpdateException 无下载记录、包名不符、版本过低或安装器缺失。
     */
    @WorkerThread
    fun install(file: File) {
        val recordKey = canonicalFileOrNull(file)?.absolutePath
        val info = synchronized(recordLock) { recordKey?.let(installRecords::get) }
            ?: throw DuskUpdateException.fromKey(
                DuskUpdateError.VERIFICATION_FAILED,
                DuskErrorKey("dusk_error_update_no_update_record_found_apk_obtain_through"),
                file.absolutePath,
                context = appContext,
            )
        installInternal(file, info, deleteOnFailure = isFrameworkOwned(file))
    }

    /**
     * 显式传入更新信息后安装指定文件。
     *
     * 安装前先校验更新信息本身（https、摘要格式、版本号），再重算文件 SHA-256，
     * 最后读取安装包元信息：包名必须等于当前应用包名，`longVersionCode` 不得低于
     * [info] 声明的 `versionCode`；任一不满足都会抛出异常，但不会删除调用方传入的文件。
     * 需要框架自动清理失败下载包时，请先调用 [download] 再使用 [install]。
     *
     * 安装前会在调用线程同步重算整包摘要并读取包名和版本，请在后台线程调用。
     *
     * @param file 安装包文件，必须位于 FileProvider 可共享目录内。
     * @param info 该安装包对应的更新信息。
     * @throws DuskUpdateException 校验失败、摘要不符、包名不符、版本过低或安装器缺失。
     */
    @WorkerThread
    fun install(file: File, info: DuskUpdateInfo) {
        installInternal(file, info, deleteOnFailure = false)
    }

    private fun installInternal(file: File, info: DuskUpdateInfo, deleteOnFailure: Boolean) {
        // 显式传入的信息同样不可信：负版本号、非 https 地址、非法摘要都不得进入安装阶段。
        try {
            validateInfo(info)
            verifyFileChecksum(file, info)
            verifyArchive(file, info)
        } catch (error: DuskUpdateException) {
            if (deleteOnFailure) file.delete()
            throw error
        }
        val uri = try {
            contentUriFor(file)
        } catch (error: IllegalArgumentException) {
            throw DuskUpdateException.fromKey(
                DuskUpdateError.VERIFICATION_FAILED,
                DuskErrorKey("dusk_error_update_apk_outside_fileprovider_shared_directories"),
                file.absolutePath,
                cause = error,
                context = appContext,
            )
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            appContext.startActivity(intent)
        } catch (error: ActivityNotFoundException) {
            throw DuskUpdateException.fromKey(
                DuskUpdateError.INSTALLER_MISSING,
                DuskErrorKey("dusk_error_update_no_application_available_install_apks"),
                cause = error,
                context = appContext,
            )
        }
    }

    /** 返回最近一次成功调用 [check] 的毫秒时间，从未调用时为空。 */
    @AnyThread
    fun lastCheckAtMillis(): Long? = lastCheck

    /** 返回最近一次成功调用 [download] 的毫秒时间，从未成功下载时为空。 */
    @AnyThread
    fun lastDownloadAtMillis(): Long? = lastDownload

    /** 构造安装包的 FileProvider Uri；目录不在共享路径内时抛出 [IllegalArgumentException]。 */
    internal fun contentUriFor(file: File): Uri = uriFactory.create(appContext, authority(), file)

    /** 返回库清单中为本应用生成的 FileProvider authority。 */
    internal fun authority(): String = appContext.packageName + AUTHORITY_SUFFIX

    /** 校验更新信息的合法性，避免把非法地址或摘要带进下载流程。 */
    private fun validateInfo(info: DuskUpdateInfo) {
        if (!info.apkUrl.startsWith(HTTPS_PREFIX, ignoreCase = true)) {
            throw DuskUpdateException.fromKey(
                DuskUpdateError.VERIFICATION_FAILED,
                DuskErrorKey("dusk_error_update_url_must_use_https"),
                info.apkUrl,
                context = appContext,
            )
        }
        if (!SHA256_PATTERN.matches(info.sha256.trim())) {
            throw DuskUpdateException.fromKey(
                DuskUpdateError.VERIFICATION_FAILED,
                DuskErrorKey("dusk_error_update_sha256_must_64_character_hexadecimal_string"),
                info.sha256,
                context = appContext,
            )
        }
        if (info.versionCode <= 0L) {
            throw DuskUpdateException.fromKey(
                DuskUpdateError.VERIFICATION_FAILED,
                DuskErrorKey("dusk_error_update_versioncode_must_greater_than_0"),
                info.versionCode,
                context = appContext,
            )
        }
        val size = info.sizeBytes
        if (size != null && size < 0L) {
            throw DuskUpdateException.fromKey(
                DuskUpdateError.VERIFICATION_FAILED,
                DuskErrorKey("dusk_error_update_sizebytes_must_not_negative"),
                size,
                context = appContext,
            )
        }
    }

    /** 重算安装包摘要；失败时只抛异常，文件清理由安装入口按归属决定。 */
    private fun verifyFileChecksum(file: File, info: DuskUpdateInfo) {
        if (!file.isFile) {
            throw DuskUpdateException.fromKey(
                DuskUpdateError.VERIFICATION_FAILED,
                DuskErrorKey("dusk_error_update_apk_does_not_exist"),
                file.absolutePath,
                context = appContext,
            )
        }
        val actual = try {
            checksum(file)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            throw DuskUpdateException.fromKey(
                DuskUpdateError.VERIFICATION_FAILED,
                DuskErrorKey("dusk_error_update_failed_compute_apk_sha_256"),
                cause = error,
                context = appContext,
            )
        }
        if (!actual.equals(info.sha256.trim(), ignoreCase = true)) {
            throw DuskUpdateException.fromKey(
                DuskUpdateError.VERIFICATION_FAILED,
                DuskErrorKey("dusk_error_update_apk_sha_256_mismatch_expected_actual"),
                info.sha256,
                actual,
                context = appContext,
            )
        }
    }

    /** 校验安装包元信息；失败时只抛异常，文件清理由安装入口按归属决定。 */
    private fun verifyArchive(file: File, info: DuskUpdateInfo) {
        if (!file.isFile) {
            throw DuskUpdateException.fromKey(
                DuskUpdateError.VERIFICATION_FAILED,
                DuskErrorKey("dusk_error_update_apk_does_not_exist"),
                file.absolutePath,
                context = appContext,
            )
        }
        val archive = try {
            archiveInspector.inspect(file)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            null
        }
        if (archive == null) {
            throw DuskUpdateException.fromKey(
                DuskUpdateError.VERIFICATION_FAILED,
                DuskErrorKey("dusk_error_update_cannot_parse_apk_metadata"),
                file.name,
                context = appContext,
            )
        }
        if (archive.packageName != appContext.packageName) {
            throw DuskUpdateException.fromKey(
                DuskUpdateError.PACKAGE_MISMATCH,
                DuskErrorKey("dusk_error_update_apk_package_does_not_match_application"),
                archive.packageName,
                appContext.packageName,
                context = appContext,
            )
        }
        if (archive.versionCode < info.versionCode) {
            throw DuskUpdateException.fromKey(
                DuskUpdateError.VERSION_TOO_LOW,
                DuskErrorKey("dusk_error_update_apk_version_code_lower_than_update_information"),
                archive.versionCode,
                info.versionCode,
                context = appContext,
            )
        }
    }

    /** 生成稳定的安装包文件名：版本号 + 摘要前缀，避免同名覆盖不同内容。 */
    private fun fileNameOf(info: DuskUpdateInfo): String =
        "dusk-${info.versionCode}-${info.sha256.trim().lowercase().take(FILE_HASH_PREFIX_LENGTH)}.apk"

    /** 只有位于本实例暂存目录且由 download 记录的规范化路径才算框架自有文件。 */
    private fun isFrameworkOwned(file: File): Boolean {
        val canonical = canonicalFileOrNull(file) ?: return false
        if (canonical == canonicalDirectory || !canonical.toPath().startsWith(canonicalDirectory.toPath())) {
            return false
        }
        val key = canonical.absolutePath
        return synchronized(recordLock) { key in installRecords }
    }

    /**
     * 清理上次中断遗留的框架 `.part` 与超过保留期的历史安装包。
     *
     * 宿主文件、仍在下载的暂存文件以及本实例已登记的安装包不得删除。
     */
    private fun cleanupStaleArtifacts(exclude: File) {
        val files = directory.listFiles() ?: return
        val now = System.currentTimeMillis()
        val excludeKey = canonicalFileOrNull(exclude)?.absolutePath ?: exclude.absolutePath
        val retained = synchronized(recordLock) { installRecords.keys.toSet() } + excludeKey
        files.forEach { file ->
            if (!file.isFile) return@forEach
            val key = canonicalFileOrNull(file)?.absolutePath ?: return@forEach
            if (key in retained) return@forEach
            val age = now - file.lastModified()
            val stale = when {
                FRAMEWORK_PART_PATTERN.matches(file.name) -> age > STALE_PART_RETENTION_MILLIS
                FRAMEWORK_APK_PATTERN.matches(file.name) -> age > STALE_APK_RETENTION_MILLIS
                else -> false
            }
            if (stale) file.delete()
        }
    }

    /** 把下载失败统一收敛为 [DuskUpdateException]，保留已明确分类的异常。 */
    private fun Throwable.asDownloadFailure(): Throwable =
        if (this is DuskUpdateException) {
            this
        } else {
            DuskUpdateException.fromKey(
                DuskUpdateError.DOWNLOAD_FAILED,
                DuskErrorKey("dusk_error_update_failed_download_apk"),
                message ?: javaClass.simpleName,
                cause = this,
                context = appContext,
            )
        }

    companion object {
        /** 安装包 MIME 类型。 */
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

        /** 默认暂存目录名，必须与 `res/xml/dusk_update_paths.xml` 保持一致。 */
        private const val DEFAULT_DIRECTORY_NAME = "dusk-update"

        /** FileProvider authority 后缀，前缀为宿主 applicationId。 */
        private const val AUTHORITY_SUFFIX = ".dusk.update"

        /** 只接受 https 下载地址。 */
        private const val HTTPS_PREFIX = "https://"

        /** 文件名中保留的摘要前缀长度。 */
        private const val FILE_HASH_PREFIX_LENGTH = 12

        /** 进程中断遗留的框架暂存文件保留 24 小时，避免误删并发中的下载。 */
        private const val STALE_PART_RETENTION_MILLIS: Long = 24L * 60L * 60L * 1000L

        /** 历史框架安装包保留 7 天，避免暂存目录随版本无限累积。 */
        private const val STALE_APK_RETENTION_MILLIS: Long = 7L * 24L * 60L * 60L * 1000L

        private val FRAMEWORK_PART_PATTERN = Regex("^dusk-download-.+\\.part$")
        private val FRAMEWORK_APK_PATTERN = Regex("^dusk-\\d+-[0-9a-f]{12}\\.apk$")

        /** SHA-256 十六进制摘要格式。 */
        private val SHA256_PATTERN = Regex("^[0-9a-fA-F]{64}$")

        /**
         * 返回默认暂存目录：`context.cacheDir/dusk-update`。
         *
         * 该目录与库清单中的 FileProvider `cache-path` 一一对应。
         */
        fun defaultDirectory(context: Context): File = File(context.cacheDir, DEFAULT_DIRECTORY_NAME)
    }
}

/** 规范化路径；无法解析时返回空值，调用方不得据此判断文件归属。 */
private fun canonicalFileOrNull(file: File): File? = try {
    file.canonicalFile
} catch (_: IOException) {
    null
} catch (_: SecurityException) {
    null
}

/** 计算文件完整内容的 SHA-256 十六进制摘要。 */
internal fun computeSha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(CHECKSUM_BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    val bytes = digest.digest()
    val digits = "0123456789abcdef"
    val hex = CharArray(bytes.size * 2)
    bytes.forEachIndexed { index, byte ->
        val value = byte.toInt() and 0xFF
        hex[index * 2] = digits[value ushr 4]
        hex[index * 2 + 1] = digits[value and 0x0F]
    }
    return String(hex)
}

/** 摘要计算缓冲区大小：8 KiB。 */
private const val CHECKSUM_BUFFER_SIZE = 8 * 1024
