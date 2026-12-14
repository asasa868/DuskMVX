/**
 * @projectName com.lzq.dusk.core.plugin.builtin
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:42
 * @version 2.6.0
 * @description: 上次崩溃的单次恢复凭据
 *
 * 只持久化异常类型与时间，不保存消息、线程名、堆栈或业务参数。
 */
package com.lzq.dusk.core.plugin.builtin

import android.util.AtomicFile
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow

internal class CrashRecovery(directory: File) {
    private val marker = AtomicFile(File(directory, "dusk-crash-recovery"))
    private val recorded = AtomicBoolean()
    val pending = MutableStateFlow<String?>(null)

    /** 启动时先消费磁盘凭据，配置重建只读取进程内状态。 */
    fun restore() {
        pending.value = runCatching {
            val value = marker.openRead().bufferedReader().use { it.readLine() }
            marker.delete()
            value?.takeIf { it.matches(Regex("[0-9]+:[^:]{1,256}")) }
        }.getOrNull()
    }

    /** 恢复界面本身崩溃时避免反复回到同一界面。 */
    fun record(error: Throwable) {
        if (pending.value != null || !recorded.compareAndSet(false, true)) return
        val stream = marker.startWrite()
        try {
            stream.write("${System.currentTimeMillis()}:${error.javaClass.name.take(256)}".toByteArray())
            marker.finishWrite(stream)
        } catch (failure: Throwable) {
            marker.failWrite(stream)
            throw failure
        }
    }

    fun finish(value: String, report: ((Map<String, String>) -> Unit)?) {
        if (!pending.compareAndSet(value, null)) return
        report?.invoke(mapOf("atMillis" to value.substringBefore(':'), "exceptionType" to value.substringAfter(':')))
    }
}
