/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27
 * @version 2.11.3
 * @description: 录像状态机
 *
 * [CameraXDuskCameraEngine] 把「一段录像」的生命周期收在这里，自己只负责把 CameraX 的事件翻译成状态迁移。
 *
 * 每段录像开录时签发一张凭据 [RecordingSession.Ticket]，CameraX 的进度与终结回调都带着开录时捕获的凭据回来。
 * 只有凭据仍是当前录像，回调才生效：被 [RecordingSession.abort] 终止的旧录像、重复送达的终结事件，
 * 以及当前录像结束之后才到的回调，都不会改写别的录像，也不会触发收尾。
 *
 * 状态迁移：
 * - 空闲 → 录制中：[RecordingSession.start]。
 * - 录制中 → 空闲：[RecordingSession.finish]（录像终结，结果交给等待方）或 [RecordingSession.abort]（相机 stop，可再次开录）。
 * - 任意状态 → 已释放：`abort(released = true)`。这是终态，此后不能再开录，回调全部丢弃。
 *
 * 录像期间不能重绑用例（会打断正在录制的 VideoCapture），切镜头与更换分析用例的请求先登记在状态机里，
 * 录像结束后由结果决定去向：成功才交给宿主补做，失败则丢弃，避免错误态被二次重绑失败覆盖。
 */
package com.lzq.dusk.camera.capture

import android.content.Context
import com.lzq.dusk.core.i18n.DuskErrorKey
import kotlinx.coroutines.CompletableDeferred

/**
 * 录像句柄。
 *
 * 状态机只依赖「请求停止」与「立即关闭」两个动作；生产实现包装 CameraX 的 `Recording`，
 * 单元测试用替身即可覆盖全部状态迁移。
 */
internal interface RecordingHandle {
    /** 请求正常结束：CameraX 写完文件后回报终结事件。 */
    fun stop()

    /** 立即关闭：不再保证产出可用文件，终结事件仍会送达。 */
    fun close()
}

/** 开录动作：状态机签发凭据后调用它真正开启一段录像。 */
internal fun interface RecordingStarter {
    /**
     * @param ticket 状态机为本段录像签发的凭据，之后的 CameraX 回调都带着它回来。
     * @return 已开启的录像句柄，交给状态机保管。
     * @throws Throwable 开录失败时原样抛出，由状态机回滚后再交给调用方。
     */
    fun start(ticket: RecordingSession.Ticket): RecordingHandle
}

/** 录像状态机：一次只办一段录像，按凭据辨认回调属于哪一段。 */
internal class RecordingSession(
    private val host: Host,
    private val context: Context? = null,
) {

    /**
     * 状态机的出口。一段录像终结、结果已交给等待方之后调用；
     * 等待方已另起新录像，或在恢复期间停止了相机时不再调用。
     */
    interface Host {
        /**
         * @param rebindLens 录像期间是否登记过切镜头请求，且本段录像成功。
         * @param rebindAnalyzer 录像期间是否登记过更换分析用例的请求，且本段录像成功。
         * @param failure 本段录像失败的原因，成功时为空；与抛给等待方的是同一个实例。
         */
        fun onRecordingFinished(rebindLens: Boolean, rebindAnalyzer: Boolean, failure: DuskCameraException?)
    }

    /**
     * 一段录像的完成凭据。
     *
     * 开录时签发一次，之后不再变更：CameraX 回调、结束录像的等待方与状态机凭同一个实例对账。
     */
    class Ticket internal constructor() {
        /** 本段录像的结果：成功时是已保存的录像，失败时是 [DuskCameraException]，被终止时取消。 */
        val result: CompletableDeferred<DuskCapturedVideo> = CompletableDeferred()

        /** 已开启的录像句柄；开录流程抛出异常时为空。 */
        internal var handle: RecordingHandle? = null
    }

    /** 一段录像的终结结果。 */
    sealed interface Result {
        /** 录像已保存。 */
        class Saved(val video: DuskCapturedVideo) : Result

        /** 录像失败。 */
        class Failed(
            val message: String,
            val errorKey: DuskErrorKey? = null,
            val args: Array<out Any?> = emptyArray(),
        ) : Result
    }

    // 当前在办录像的凭据。录制状态可能被非主线程读取（切镜头、更换分析器），与旧实现一样保证可见性。
    @Volatile
    private var current: Ticket? = null
    private var released: Boolean = false

    // 相机 stop 与 release 的累计次数。收尾期间等待方会同步恢复，可能顺手停止相机；比较前后计数即可发现。
    private var terminations: Int = 0
    var pendingLensRebind: Boolean = false
        private set
    var pendingAnalyzerRebind: Boolean = false
        private set

    /** 当前在办录像的凭据；没有录像在进行、或录像已经终结时为空。 */
    val active: Ticket? get() = current

    /** 是否有录像在办，包括已请求停止、尚未收到终结事件的录像。 */
    val isRecording: Boolean get() = current != null

    /** [ticket] 是否仍是当前在办的录像。 */
    fun isCurrent(ticket: Ticket): Boolean = ticket === current

    /**
     * 开始一段新录像。
     *
     * @param launch 真正的开录动作，收到凭据后交回录像句柄。
     * @return 本段录像的凭据。
     * @throws DuskCameraException 状态机已释放，或上一段录像尚未结束；两种情况都不改动在办录像。
     * @throws Throwable [launch] 抛出的异常原样抛出。此时状态机回到开录前的空闲状态，等待方收到取消，调用方可以直接重试。
     */
    fun start(launch: (Ticket) -> RecordingHandle): Ticket {
        if (released) throw DuskCameraException.fromKey(
            DuskCameraError.RECORDING_FAILED,
            DuskErrorKey("dusk_error_camera_has_been_released_cannot_record"),
        )
        if (current != null) throw DuskCameraException.fromKey(
            DuskCameraError.RECORDING_FAILED,
            DuskErrorKey("dusk_error_camera_previous_recording_unfinished"),
        )
        val ticket = Ticket()
        current = ticket
        return try {
            ticket.handle = launch(ticket)
            ticket
        } catch (error: Throwable) {
            // 开录失败：凭据作废，不留可等待的录像。
            if (current === ticket) current = null
            ticket.result.cancel()
            throw error
        }
    }

    /** 登记一次录像期间被延后的切镜头请求，录像结束后由结果决定是否补做。 */
    fun requestLensRebind() {
        pendingLensRebind = true
    }

    /**
     * 登记或取消录像期间被延后的更换分析用例请求，录像结束后由结果决定是否补做。
     *
     * 已绑定的分析用例要等录像结束才能解绑，必须登记；录像中清空分析器而当前没有绑定的分析用例时，
     * 此前的更换请求已无事可做，就此取消。
     *
     * @param requested 是否仍需在录像结束后重绑。
     */
    fun requestAnalyzerRebind(requested: Boolean = true) {
        pendingAnalyzerRebind = requested
    }

    /** 清空尚未生效的重绑请求：用例已整体重绑，录像期间延后的请求随之作废。 */
    fun clearRebindRequests() {
        pendingLensRebind = false
        pendingAnalyzerRebind = false
    }

    /**
     * 处理 [ticket] 所属录像的终结事件。
     *
     * 只处理仍是当前录像的凭据，其余（已终止的旧录像、重复送达的事件）直接忽略。
     * 结果先交给等待方：等待方在交付内同步恢复，期间可能另起新录像或停止相机；此后才按结果收尾。
     *
     * @param ticket 开录时签发的凭据。
     * @param result 本段录像的终结结果。
     */
    fun finish(ticket: Ticket, result: Result) {
        if (ticket !== current) return
        // 录像已经结束：等待方恢复时看到的是「没有录像在办」，可以立即开始下一段或切换镜头。
        current = null
        val terminationsBefore = terminations
        val failure = (result as? Result.Failed)?.let { failed ->
            val errorKey = failed.errorKey
            if (errorKey != null) {
                DuskCameraException.fromKey(
                    DuskCameraError.RECORDING_FAILED,
                    errorKey,
                    *failed.args,
                    context = context,
                )
            } else {
                DuskCameraException(DuskCameraError.RECORDING_FAILED, failed.message)
            }
        }
        if (failure == null) ticket.result.complete((result as Result.Saved).video) else ticket.result.completeExceptionally(failure)
        // 等待方已另起新录像或停止相机：延后的请求留给新录像或随 stop 清空，这里不再收尾，也不回报失败。
        if (current != null || terminations != terminationsBefore) return
        val rebindLens = pendingLensRebind && result is Result.Saved
        val rebindAnalyzer = pendingAnalyzerRebind && result is Result.Saved
        pendingLensRebind = false
        pendingAnalyzerRebind = false
        host.onRecordingFinished(rebindLens, rebindAnalyzer, failure)
    }

    /**
     * 终止在办录像：立即关闭句柄，并让等待方收到取消。
     *
     * 相机 stop 与 release 共用这一步。先作废凭据再关闭句柄：关闭同样会换来一个终结事件，
     * 届时凭据已失效，状态机不会把它当作录像失败回报。
     *
     * @param released 是否同时进入释放终态。相机 stop 之后仍可再次 [start]，release 之后不能再开录。
     */
    fun abort(released: Boolean) {
        val ticket = current
        current = null
        pendingLensRebind = false
        pendingAnalyzerRebind = false
        terminations++
        if (released) this.released = true
        if (ticket == null) return
        val _ = runCatching { ticket.handle?.close() }
        ticket.result.cancel()
    }
}
