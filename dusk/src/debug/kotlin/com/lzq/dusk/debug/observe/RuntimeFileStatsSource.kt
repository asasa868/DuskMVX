/**
 * @projectName com.lzq.dusk.debug.observe
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 10:20
 * @version 2.11.0
 * @description 白名单目录的只读有界统计
 *
 * 不读内容、不生成目录、不跟随符号链接，失败与不存在均不冒充空缓存。
 */
package com.lzq.dusk.debug.observe

import android.os.ParcelFileDescriptor
import android.os.Build
import android.os.SystemClock
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import java.io.Closeable
import java.io.File
import java.nio.file.DirectoryStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream
import java.nio.file.attribute.BasicFileAttributeView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

internal class RuntimeFileStatsSource(
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val timeoutMillis: Long = 2_000,
    private val maxEntries: Int = 4_096,
    private val openDirectory: (Path) -> DirectoryStream<Path> = DEFAULT_OPEN_DIRECTORY,
) {
    suspend fun scan(
        directory: File, category: String, accept: (String) -> Boolean = { true },
    ): RuntimeCacheStat = withContext(Dispatchers.IO) {
        var count = 0L
        var bytes = 0L
        var partial = false
        var visited = 0
        val start = clock()
        val root = directory.toPath().toAbsolutePath().normalize()
        try {
            if (!Files.exists(root, NOFOLLOW_LINKS)) return@withContext RuntimeCacheStat(category, LoadState.NOT_INITIALIZED)
            if (Files.isSymbolicLink(root) || !Files.isDirectory(root, NOFOLLOW_LINKS) || !Files.isReadable(root)) {
                return@withContext RuntimeCacheStat(category, LoadState.ERROR, partial = true)
            }
            withTimeout(timeoutMillis) {
                suspend fun walk(directoryStream: ReadDirectory, depth: Int) {
                    currentCoroutineContext().ensureActive()
                    if (depth > 4) { partial = true; return }
                    for (entry in directoryStream.entries()) {
                        currentCoroutineContext().ensureActive()
                        if (++visited > maxEntries || clock() - start >= timeoutMillis) {
                            partial = true
                            return
                        }
                        try {
                            val relative = entry.fileName
                            val attributes = directoryStream.attributes(relative)
                            when {
                                attributes.isSymbolicLink -> partial = true
                                attributes.isDirectory -> directoryStream.child(relative).use { walk(it, depth + 1) }
                                attributes.isRegularFile && accept(entry.fileName.toString()) -> {
                                    count++
                                    bytes += attributes.size.coerceAtLeast(0)
                                }
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            partial = true
                        }
                        if (visited > maxEntries || clock() - start >= timeoutMillis) {
                            partial = true
                            return
                        }
                    }
                }
                // 每级目录都相对已打开的父目录并禁止跟随链接，避免检查与打开之间被替换。
                var opened: ReadDirectory = if (openDirectory === DEFAULT_OPEN_DIRECTORY) {
                    AndroidDirectory.open(root.root.toString())
                } else {
                    SecureDirectory.open(openDirectory(root.root))
                }
                try {
                    for (segment in root) {
                        currentCoroutineContext().ensureActive()
                        if (clock() - start >= timeoutMillis) { partial = true; return@withTimeout }
                        val child = opened.child(segment)
                        try {
                            opened.close()
                        } catch (error: Exception) {
                            child.close()
                            throw error
                        }
                        opened = child
                    }
                    walk(opened, 0)
                } finally { opened.close() }
            }
            RuntimeCacheStat(category, if (partial) LoadState.PARTIAL else LoadState.AVAILABLE, count, bytes, partial = partial)
        } catch (timeout: kotlinx.coroutines.TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            RuntimeCacheStat(category, LoadState.PARTIAL, count, bytes, partial = true)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: UnsupportedOperationException) {
            RuntimeCacheStat(category, LoadState.UNSUPPORTED, partial = true)
        } catch (error: ErrnoException) {
            RuntimeCacheStat(category, if (error.errno == OsConstants.ENOENT) LoadState.NOT_INITIALIZED else LoadState.ERROR,
                partial = error.errno != OsConstants.ENOENT)
        } catch (_: Exception) {
            RuntimeCacheStat(category, if (count > 0) LoadState.PARTIAL else LoadState.ERROR,
                count.takeIf { it > 0 }, bytes.takeIf { count > 0 }, partial = true)
        }
    }

    companion object {
        private val DEFAULT_OPEN_DIRECTORY: (Path) -> DirectoryStream<Path> = { Files.newDirectoryStream(it) }
        val diagnosticName = Regex("dusk-[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\.zip")
    }
}

private data class ReadAttributes(
    val isSymbolicLink: Boolean,
    val isDirectory: Boolean,
    val isRegularFile: Boolean,
    val size: Long,
)

private interface ReadDirectory : Closeable {
    fun entries(): Iterable<Path>
    fun attributes(name: Path): ReadAttributes
    fun child(name: Path): ReadDirectory
}

/** 注入入口继续使用安全目录流，不把普通目录流降级当作安全访问。 */
private class SecureDirectory(private val stream: SecureDirectoryStream<Path>) : ReadDirectory {
    override fun entries(): Iterable<Path> = stream

    override fun attributes(name: Path): ReadAttributes {
        val attributes = stream.getFileAttributeView(
            name, BasicFileAttributeView::class.java, NOFOLLOW_LINKS,
        ).readAttributes()
        return ReadAttributes(attributes.isSymbolicLink, attributes.isDirectory, attributes.isRegularFile, attributes.size())
    }

    override fun child(name: Path): ReadDirectory = SecureDirectory(stream.newDirectoryStream(name, NOFOLLOW_LINKS))

    override fun close() = stream.close()

    companion object {
        fun open(stream: DirectoryStream<Path>): ReadDirectory {
            if (stream is SecureDirectoryStream<Path>) return SecureDirectory(stream)
            stream.close()
            throw UnsupportedOperationException()
        }
    }
}

/**
 * 用持有的描述符固定父目录，目录被重命名或原路径被替换后仍只访问原目录。
 * 祖先仅需要穿行权限，避免因无列举权限而无法跨过应用数据目录的父层。
 */
private class AndroidDirectory private constructor(
    private val descriptor: ParcelFileDescriptor,
) : ReadDirectory {
    private val anchor = "/proc/self/fd/" + descriptor.fd
    private var stream: DirectoryStream<Path>? = null

    override fun entries(): Iterable<Path> {
        val opened = stream ?: Files.newDirectoryStream(File(anchor).toPath()).also { stream = it }
        return opened
    }

    override fun attributes(name: Path): ReadAttributes {
        val attributes = Os.lstat(relativePath(name))
        return ReadAttributes(
            OsConstants.S_ISLNK(attributes.st_mode),
            OsConstants.S_ISDIR(attributes.st_mode),
            OsConstants.S_ISREG(attributes.st_mode),
            attributes.st_size,
        )
    }

    override fun child(name: Path): ReadDirectory = open(relativePath(name))

    private fun relativePath(name: Path): String {
        val segment = name.toString()
        require(!name.isAbsolute && name.nameCount == 1 && segment.isNotEmpty() && segment != "." &&
            segment != ".." && '/' !in segment && '\u0000' !in segment)
        return anchor + "/" + segment
    }

    override fun close() {
        try {
            stream?.close()
        } finally {
            descriptor.close()
        }
    }

    companion object {
        // 安卓公开常量缺少仅路径句柄标志，使用内核各支持架构一致的数值。
        // 该句柄不打开设备或文件内容，禁止跟随末段链接后再核验目录类型。
        private const val LINUX_O_PATH = 0x200000
        private const val LINUX_O_CLOEXEC = 0x80000

        fun open(path: String): AndroidDirectory {
            val raw = Os.open(path, LINUX_O_PATH or OsConstants.O_NOFOLLOW or LINUX_O_CLOEXEC, 0)
            try {
                val attributes = Os.fstat(raw)
                if (!OsConstants.S_ISDIR(attributes.st_mode)) throw java.nio.file.NotDirectoryException("")
                val descriptor = ParcelFileDescriptor.dup(raw)
                try {
                    // 复制句柄只在本次扫描内持有；旧系统不调用尚未公开的 fcntlInt。
                    if (Build.VERSION.SDK_INT >= 30) {
                        Os.fcntlInt(descriptor.fileDescriptor, OsConstants.F_SETFD, OsConstants.FD_CLOEXEC)
                    }
                    val pinned = try {
                        Os.stat("/proc/self/fd/" + descriptor.fd)
                    } catch (error: ErrnoException) {
                        throw UnsupportedOperationException(error)
                    }
                    if (pinned.st_dev != attributes.st_dev || pinned.st_ino != attributes.st_ino ||
                        !OsConstants.S_ISDIR(pinned.st_mode)) throw UnsupportedOperationException()
                    return AndroidDirectory(descriptor)
                } catch (error: Throwable) {
                    descriptor.close()
                    throw error
                }
            } finally {
                Os.close(raw)
            }
        }
    }
}
