/**
 * @projectName com.lzq.dusk.core.system
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 17:10
 * @version 2.12.0
 * @description: 当前进程识别与进程名文件安全编码
 */
package com.lzq.dusk.core.system

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Process
import com.lzq.dusk.core.plugin.builtin.DuskLog
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/** 进程名来源，未知结果会显式标记为主进程回退。 */
internal enum class DuskProcessNameSource {
    HOST_PROVIDER,
    APPLICATION_API_28,
    RUNNING_APP_PROCESSES,
    PROC_CMDLINE,
    FALLBACK_MAIN,
}

/** 当前进程判定结果；[processName] 始终为可用的有效值。 */
internal data class DuskProcessIdentity(
    val processName: String,
    val packageName: String,
    val isMainProcess: Boolean,
    val source: DuskProcessNameSource,
) {
    /** 非主进程的稳定隔离段；主进程或未知回退返回空。 */
    val isolationKey: String?
        get() = if (isMainProcess) null else DuskProcessDetector.sanitizeProcessName(processName)
}

/**
 * Android 进程名检测与文件系统安全编码。
 *
 * API 28+ 优先读取 `Application.getProcessName()`；低版本与接口失败时先按
 * `Process.myPid()` 匹配 `ActivityManager.runningAppProcesses`，再读取
 * `/proc/self/cmdline`。所有来源都不可用时回退主进程，避免破坏既有宿主路径。
 */
internal object DuskProcessDetector {
    private const val TAG_LOG = "DuskProcessDetector"
    private const val MAX_PREFIX_LENGTH = 48
    private const val HASH_LENGTH = 16
    private const val FALLBACK_PREFIX = "process"
    private val HEX_DIGITS = "0123456789abcdef".toCharArray()
    private val fallbackLogged = AtomicBoolean(false)

    /**
     * 识别当前进程。
     *
     * @param context 宿主上下文，用于读取包名、主进程名和系统进程列表。
     * @param processNameProvider 宿主显式注入的进程名读取方式，仅用于覆盖平台检测。
     */
    fun resolve(
        context: Context,
        processNameProvider: ((Application) -> String)? = null,
    ): DuskProcessIdentity = resolve(
        context = context,
        processNameProvider = processNameProvider,
        applicationProcessName = ::readApplicationProcessName,
        runningAppProcessName = { readRunningAppProcessName(context) },
        cmdlineProcessName = ::readProcessNameFromCmdline,
    )

    /** 可注入来源的解析入口，供单元测试覆盖低版本与失败分支。 */
    internal fun resolve(
        context: Context,
        processNameProvider: ((Application) -> String)?,
        applicationProcessName: () -> String?,
        runningAppProcessName: () -> String?,
        cmdlineProcessName: () -> String?,
    ): DuskProcessIdentity {
        val packageName = context.packageName
        val configuredMainProcess = context.applicationInfo.processName?.takeIf { it.isNotBlank() }
        val application = (context.applicationContext as? Application) ?: (context as? Application)

        if (processNameProvider != null && application != null) {
            val provided = runCatching { processNameProvider(application) }.getOrNull()?.normalized()
            if (provided != null) {
                return identity(
                    processName = provided,
                    packageName = packageName,
                    configuredMainProcess = configuredMainProcess,
                    source = DuskProcessNameSource.HOST_PROVIDER,
                )
            }
        }

        val applicationName = runCatching(applicationProcessName).getOrNull()?.normalized()
        if (applicationName != null) {
            return identity(
                processName = applicationName,
                packageName = packageName,
                configuredMainProcess = configuredMainProcess,
                source = DuskProcessNameSource.APPLICATION_API_28,
            )
        }

        val runningName = runCatching(runningAppProcessName).getOrNull()?.normalized()
        if (runningName != null) {
            return identity(
                processName = runningName,
                packageName = packageName,
                configuredMainProcess = configuredMainProcess,
                source = DuskProcessNameSource.RUNNING_APP_PROCESSES,
            )
        }

        val cmdlineName = runCatching(cmdlineProcessName).getOrNull()?.normalized()
        if (cmdlineName != null &&
            (isOwnProcessName(packageName, cmdlineName) || cmdlineName == configuredMainProcess)
        ) {
            return identity(
                processName = cmdlineName,
                packageName = packageName,
                configuredMainProcess = configuredMainProcess,
                source = DuskProcessNameSource.PROC_CMDLINE,
            )
        }

        logFallbackOnce()
        return DuskProcessIdentity(
            processName = packageName,
            packageName = packageName,
            isMainProcess = true,
            source = DuskProcessNameSource.FALLBACK_MAIN,
        )
    }

    /** 判断候选进程名是否为本应用主进程名。 */
    internal fun isMainProcessName(
        packageName: String,
        configuredMainProcess: String?,
        candidate: String,
    ): Boolean = candidate == packageName || candidate == configuredMainProcess

    /** 判断 `/proc` 候选是否属于本应用，过滤 JVM 测试宿主等外部进程。 */
    internal fun isOwnProcessName(packageName: String, candidate: String): Boolean =
        candidate == packageName || candidate.startsWith("$packageName:")

    /** 通过 `/proc/self/cmdline` 读取进程名，失败时返回空值。 */
    internal fun readProcessNameFromCmdline(): String? = runCatching {
        File("/proc/self/cmdline").readText().substringBefore('\u0000').trim().ifBlank { null }
    }.getOrNull()

    /**
     * 把任意进程名编码成稳定且可安全用作目录/前缀的片段。
     *
     * 只保留小写 ASCII 字母、数字、下划线和连字符；非法字符统一替换为下划线，
     * 再追加原始进程名的 SHA-256 前 16 位十六进制，避免截断或替换后发生碰撞。
     */
    fun sanitizeProcessName(processName: String): String {
        val prefix = buildString {
            processName.forEach { char ->
                append(
                    when {
                        char in 'a'..'z' || char in '0'..'9' || char == '_' || char == '-' -> char
                        char in 'A'..'Z' -> char.lowercaseChar()
                        else -> '_'
                    },
                )
            }
        }.trim('_').take(MAX_PREFIX_LENGTH).ifEmpty { FALLBACK_PREFIX }
        return "$prefix-${digestPrefix(processName)}"
    }

    /** 非主进程在 `filesDir/dusk` 下使用的稳定目录名。 */
    fun sanitizedProcessDirectoryName(processName: String): String = "process-${sanitizeProcessName(processName)}"

    private fun identity(
        processName: String,
        packageName: String,
        configuredMainProcess: String?,
        source: DuskProcessNameSource,
    ): DuskProcessIdentity = DuskProcessIdentity(
        processName = processName,
        packageName = packageName,
        isMainProcess = isMainProcessName(packageName, configuredMainProcess, processName),
        source = source,
    )

    private fun readApplicationProcessName(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return runCatching { Application.getProcessName() }.getOrNull()?.normalized()
    }

    private fun readRunningAppProcessName(context: Context): String? = runCatching {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return@runCatching null
        val pid = Process.myPid()
        manager.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName?.normalized()
    }.getOrNull()

    private fun String.normalized(): String? = trim().ifBlank { null }

    private fun digestPrefix(processName: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(processName.toByteArray(Charsets.UTF_8))
        return buildString(HASH_LENGTH) {
            repeat(HASH_LENGTH) { index ->
                val value = digest[index / 2].toInt() and 0xFF
                val nibble = if (index % 2 == 0) value ushr 4 else value and 0x0F
                append(HEX_DIGITS[nibble])
            }
        }
    }

    private fun logFallbackOnce() {
        if (!DuskLog.isEnabled) return
        if (fallbackLogged.compareAndSet(false, true)) {
            DuskLog.w(TAG_LOG, "无法识别当前进程名，按主进程处理")
        }
    }
}
