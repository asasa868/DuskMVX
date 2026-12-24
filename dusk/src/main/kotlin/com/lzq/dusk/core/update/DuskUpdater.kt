/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 18:52
 * @version 2.1.0
 * @description: 应用内更新编排器与安全安装器
 *
 * 把「查询 → 下载 → SHA-256 校验 → 包名与版本核对 → FileProvider 安装」串成一条链，
 * 任一校验失败都会删除下载文件并抛出 [DuskUpdateException]；不自动弹窗，也不绑定分发渠道。
 */
package com.lzq.dusk.core.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.util.DuskClock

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
     * 流程为：写入同目录 `.part` 暂存文件 → 核对大小（[DuskUpdateInfo.sizeBytes] 非空时）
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
        ensureDirectory()
        val finalFile = File(directory, fileNameOf(info))
        val partFile = File(directory, finalFile.name + PART_SUFFIX)
        partFile.delete()

        // 下载器不保证进度严格递增，这里统一平滑，避免宿主进度条回退。
        var highest = -1L
        val monotonic: (Long, Long?) -> Unit = { downloaded, total ->
            if (downloaded > highest) {
                highest = downloaded
                onProgress(downloaded, total)
            }
        }

        try {
            downloader.download(info.apkUrl, partFile, monotonic)
        } catch (cancelled: CancellationException) {
            partFile.delete()
            throw cancelled
        } catch (error: Throwable) {
            partFile.delete()
            throw error.asDownloadFailure()
        }

        info.sizeBytes?.let { expected ->
            val actualSize = partFile.length()
            if (actualSize != expected) {
                partFile.delete()
                throw DuskUpdateException(
                    DuskUpdateError.VERIFICATION_FAILED,
                    "安装包大小不匹配：期望 $expected 字节，实际 $actualSize 字节",
                )
            }
        }

        val actualSha = try {
            withContext(Dispatchers.IO) { checksum(partFile) }
        } catch (cancelled: CancellationException) {
            partFile.delete()
            throw cancelled
        } catch (error: Throwable) {
            partFile.delete()
            throw DuskUpdateException(DuskUpdateError.VERIFICATION_FAILED, "计算安装包 SHA-256 失败", error)
        }
        if (!actualSha.equals(info.sha256.trim(), ignoreCase = true)) {
            partFile.delete()
            throw DuskUpdateException(
                DuskUpdateError.VERIFICATION_FAILED,
                "安装包 SHA-256 不匹配：期望 ${info.sha256}，实际 $actualSha",
            )
        }

        try {
            atomicMove(partFile, finalFile)
        } catch (cancelled: CancellationException) {
            partFile.delete()
            throw cancelled
        } catch (error: Throwable) {
            partFile.delete()
            throw DuskUpdateException(DuskUpdateError.DOWNLOAD_FAILED, "安装包落盘失败：${finalFile.absolutePath}", error)
        }

        synchronized(recordLock) { installRecords[finalFile.absolutePath] = info }
        lastDownload = clock.nowMillis()
        return finalFile
    }

    /**
     * 安装通过 [download] 得到的安装包。
     *
     * 只接受本实例下载并校验过的文件；找不到对应记录时拒绝安装，避免误装任意文件。
     *
     * @param file [download] 返回的安装包。
     * @throws DuskUpdateException 无下载记录、包名不符、版本过低或安装器缺失。
     */
    fun install(file: File) {
        val info = synchronized(recordLock) { installRecords[file.absolutePath] }
            ?: throw DuskUpdateException(
                DuskUpdateError.VERIFICATION_FAILED,
                "未找到安装包对应的更新信息，请先通过 download 获取：${file.absolutePath}",
            )
        install(file, info)
    }

    /**
     * 显式传入更新信息后安装指定文件。
     *
     * 安装前先校验更新信息本身（https、摘要格式、版本号），再重算文件 SHA-256，
     * 最后读取安装包元信息：包名必须等于当前应用包名，`longVersionCode` 不得低于
     * [info] 声明的 `versionCode`；任一不满足都会删除文件并抛出异常。
     *
     * 摘要计算在调用线程同步执行，宿主应避免在主线程调用。
     *
     * @param file 安装包文件，必须位于 FileProvider 可共享目录内。
     * @param info 该安装包对应的更新信息。
     * @throws DuskUpdateException 校验失败、摘要不符、包名不符、版本过低或安装器缺失。
     */
    fun install(file: File, info: DuskUpdateInfo) {
        // 显式传入的信息同样不可信：负版本号、非 https 地址、非法摘要都不得进入安装阶段。
        validateInfo(info)
        verifyFileChecksum(file, info)
        verifyArchive(file, info)
        val uri = try {
            contentUriFor(file)
        } catch (error: IllegalArgumentException) {
            throw DuskUpdateException(
                DuskUpdateError.VERIFICATION_FAILED,
                "安装包不在 FileProvider 可共享目录内：${file.absolutePath}",
                error,
            )
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            appContext.startActivity(intent)
        } catch (error: ActivityNotFoundException) {
            throw DuskUpdateException(DuskUpdateError.INSTALLER_MISSING, "系统没有可处理 APK 安装的应用", error)
        }
    }

    /** 返回最近一次成功调用 [check] 的毫秒时间，从未调用时为空。 */
    fun lastCheckAtMillis(): Long? = lastCheck

    /** 返回最近一次成功调用 [download] 的毫秒时间，从未成功下载时为空。 */
    fun lastDownloadAtMillis(): Long? = lastDownload

    /** 构造安装包的 FileProvider Uri；目录不在共享路径内时抛出 [IllegalArgumentException]。 */
    internal fun contentUriFor(file: File): Uri = uriFactory.create(appContext, authority(), file)

    /** 返回库清单中为本应用生成的 FileProvider authority。 */
    internal fun authority(): String = appContext.packageName + AUTHORITY_SUFFIX

    /** 校验更新信息的合法性，避免把非法地址或摘要带进下载流程。 */
    private fun validateInfo(info: DuskUpdateInfo) {
        if (!info.apkUrl.startsWith(HTTPS_PREFIX, ignoreCase = true)) {
            throw DuskUpdateException(DuskUpdateError.VERIFICATION_FAILED, "更新地址必须使用 https：${info.apkUrl}")
        }
        if (!SHA256_PATTERN.matches(info.sha256.trim())) {
            throw DuskUpdateException(DuskUpdateError.VERIFICATION_FAILED, "sha256 必须是 64 位十六进制字符串：${info.sha256}")
        }
        if (info.versionCode <= 0L) {
            throw DuskUpdateException(DuskUpdateError.VERIFICATION_FAILED, "versionCode 必须大于 0：${info.versionCode}")
        }
        val size = info.sizeBytes
        if (size != null && size < 0L) {
            throw DuskUpdateException(DuskUpdateError.VERIFICATION_FAILED, "sizeBytes 不得为负数：$size")
        }
    }

    /** 重算文件摘要并与更新信息比对，不一致时删除文件并抛出异常。 */
    private fun verifyFileChecksum(file: File, info: DuskUpdateInfo) {
        if (!file.isFile) {
            throw DuskUpdateException(DuskUpdateError.VERIFICATION_FAILED, "安装包不存在：${file.absolutePath}")
        }
        val actual = try {
            checksum(file)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            throw DuskUpdateException(DuskUpdateError.VERIFICATION_FAILED, "计算安装包 SHA-256 失败", error)
        }
        if (!actual.equals(info.sha256.trim(), ignoreCase = true)) {
            file.delete()
            throw DuskUpdateException(
                DuskUpdateError.VERIFICATION_FAILED,
                "安装包 SHA-256 不匹配：期望 ${info.sha256}，实际 $actual",
            )
        }
    }

    /** 校验安装包元信息，不满足时删除文件并抛出明确异常。 */
    private fun verifyArchive(file: File, info: DuskUpdateInfo) {
        if (!file.isFile) {
            throw DuskUpdateException(DuskUpdateError.VERIFICATION_FAILED, "安装包不存在：${file.absolutePath}")
        }
        val archive = try {
            archiveInspector.inspect(file)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            null
        }
        if (archive == null) {
            file.delete()
            throw DuskUpdateException(DuskUpdateError.VERIFICATION_FAILED, "无法解析安装包元信息：${file.name}")
        }
        if (archive.packageName != appContext.packageName) {
            file.delete()
            throw DuskUpdateException(
                DuskUpdateError.PACKAGE_MISMATCH,
                "安装包包名（${archive.packageName}）与本应用（${appContext.packageName}）不一致",
            )
        }
        if (archive.versionCode < info.versionCode) {
            file.delete()
            throw DuskUpdateException(
                DuskUpdateError.VERSION_TOO_LOW,
                "安装包版本号（${archive.versionCode}）低于更新信息（${info.versionCode}）",
            )
        }
    }

    /** 确保暂存目录存在且可写，失败时抛出下载失败。 */
    private fun ensureDirectory() {
        if (directory.isDirectory) return
        if (!directory.mkdirs() && !directory.isDirectory) {
            throw DuskUpdateException(DuskUpdateError.DOWNLOAD_FAILED, "无法创建更新目录：${directory.absolutePath}")
        }
    }

    /** 生成稳定的安装包文件名：版本号 + 摘要前缀，避免同名覆盖不同内容。 */
    private fun fileNameOf(info: DuskUpdateInfo): String =
        "dusk-${info.versionCode}-${info.sha256.trim().lowercase().take(FILE_HASH_PREFIX_LENGTH)}.apk"

    /** 把下载失败统一收敛为 [DuskUpdateException]，保留已明确分类的异常。 */
    private fun Throwable.asDownloadFailure(): Throwable =
        if (this is DuskUpdateException) {
            this
        } else {
            DuskUpdateException(DuskUpdateError.DOWNLOAD_FAILED, "下载安装包失败：${message ?: javaClass.simpleName}", this)
        }

    /** 优先使用原子改名，文件系统不支持时退化为普通替换。 */
    private fun atomicMove(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    companion object {
        /** 安装包 MIME 类型。 */
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

        /** 默认暂存目录名，必须与 `res/xml/dusk_update_paths.xml` 保持一致。 */
        private const val DEFAULT_DIRECTORY_NAME = "dusk-update"

        /** FileProvider authority 后缀，前缀为宿主 applicationId。 */
        private const val AUTHORITY_SUFFIX = ".dusk.update"

        /** 暂存文件后缀。 */
        private const val PART_SUFFIX = ".part"

        /** 只接受 https 下载地址。 */
        private const val HTTPS_PREFIX = "https://"

        /** 文件名中保留的摘要前缀长度。 */
        private const val FILE_HASH_PREFIX_LENGTH = 12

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
