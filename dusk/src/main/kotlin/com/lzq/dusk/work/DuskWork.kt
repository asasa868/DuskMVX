/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:48
 * @version 2.1.0
 * @description: 后台能力门面
 *
 * 下载、离线队列、处理器注册与取消全部委托给 [DuskWorkRuntime]；
 * 未安装 `Work` 插件时所有入口抛出 [DuskWorkException]，不会静默降级。
 */
package com.lzq.dusk.work

import androidx.annotation.AnyThread
import androidx.work.BackoffPolicy
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.Operation
import androidx.work.WorkManager
import androidx.work.await
import androidx.work.workDataOf
import com.lzq.dusk.work.download.DuskDownloadRequest
import com.lzq.dusk.work.download.DuskDownloadWorker
import com.lzq.dusk.work.operation.DuskOperationHandler
import com.lzq.dusk.work.operation.DuskOperationRequest
import com.lzq.dusk.work.operation.DuskOperationWorker
import com.lzq.dusk.work.operation.DuskPendingOperation
import com.lzq.dusk.work.runtime.DuskWorkRuntime
import com.lzq.dusk.work.runtime.OPERATION_KEY_TAG_PREFIX
import com.lzq.dusk.work.runtime.OPERATION_UNIQUE_NAME_PREFIX
import com.lzq.dusk.work.runtime.TAG_DOWNLOAD
import com.lzq.dusk.work.runtime.TAG_OPERATION
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first

/** 后台能力门面。 */
@AnyThread
object DuskWork {
    /**
     * 框架默认的 `WorkManager` 配置。
     *
     * 宿主需要自定义 `WorkerFactory`（例如接入依赖注入）时，在自己的 `Application`
     * 实现 `Configuration.Provider` 并返回 `Configuration.Builder(DuskWork.configuration)` 的派生配置；
     * 此时框架的按需初始化会自动让位给宿主提供的配置。
     */
    val configuration: Configuration
        get() = DuskWorkRuntime.configuration()

    /**
     * 入队一次断点续传下载。
     *
     * @param request 下载请求，参数已在构造期校验。
     * @return 本次 `WorkRequest` 的标识，可直接传给 [cancel]。
     * @throws DuskWorkException 插件未安装时抛出。
     */
    fun enqueueDownload(request: DuskDownloadRequest): UUID {
        DuskWorkRuntime.requireOptions()
        val manager = DuskWorkRuntime.workManager()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (request.allowedOverMetered) NetworkType.CONNECTED else NetworkType.UNMETERED,
            )
            .build()
        val work = OneTimeWorkRequestBuilder<DuskDownloadWorker>()
            .setInputData(downloadData(request))
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .addTag(TAG_DOWNLOAD)
            .build()
        manager.enqueue(work)
        return work.id
    }

    /**
     * 入队一次离线写操作。
     *
     * 同一幂等键在完成前只保留一条记录。入队异步提交，返回时可能还未写入队列。
     * 使用 [pendingOperations] 按幂等键查看实际保留的任务，并用快照中的标识取消它。
     *
     * @param request 操作请求，参数已在构造期校验。
     * @return 本次 `WorkRequest` 的标识；若同键任务已存在，返回的是新请求标识而非原有任务标识。
     * @throws DuskWorkException 插件未安装时抛出。
     */
    fun enqueueOperation(request: DuskOperationRequest): UUID {
        val manager = DuskWorkRuntime.workManager()
        return submitOperation(manager, request).first
    }

    /** 等待提交完成后，读取该幂等键当时的持久化记录。可包含已完成任务，后续仍可被并发操作改变。 */
    internal suspend fun enqueueOperationAndQuery(request: DuskOperationRequest): List<DuskPendingOperation> {
        val manager = DuskWorkRuntime.workManager()
        submitOperation(manager, request).second.await()
        return manager.getWorkInfosForUniqueWorkFlow(operationName(request.idempotencyKey)).first()
            .mapNotNull(DuskWorkRuntime::toPendingOperation)
            .sortedBy { it.id.toString() }
    }

    private fun submitOperation(manager: WorkManager, request: DuskOperationRequest): Pair<UUID, Operation> {
        val work = OneTimeWorkRequestBuilder<DuskOperationWorker>()
            .setInputData(
                workDataOf(
                    DuskOperationWorker.INPUT_HANDLER to request.handlerId,
                    DuskOperationWorker.INPUT_PAYLOAD to request.payload,
                ),
            )
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .addTag(TAG_OPERATION)
            .addTag(OPERATION_KEY_TAG_PREFIX + request.idempotencyKey)
            .build()
        val submission = manager.enqueueUniqueWork(
            operationName(request.idempotencyKey),
            ExistingWorkPolicy.KEEP,
            work,
        )
        return work.id to submission
    }

    private fun operationName(key: String): String = OPERATION_UNIQUE_NAME_PREFIX + key

    /**
     * 注册离线操作处理器。
     *
     * @param handlerId 处理器标识，与 [DuskOperationRequest.handlerId] 对应。
     * @param handler 幂等的业务实现。
     * @throws DuskWorkException 插件未安装时抛出。
     */
    fun registerHandler(handlerId: String, handler: DuskOperationHandler) {
        DuskWorkRuntime.registerHandler(handlerId, handler)
    }

    /**
     * 离线队列的实时快照，按 `WorkRequest` 标识排序。
     *
     * 首次访问才会创建 `WorkManager`；查询结果包含已完成与失败记录，
     * 由宿主按 [DuskPendingOperation.state] 自行过滤。
     */
    val pendingOperations: StateFlow<List<DuskPendingOperation>>
        get() = DuskWorkRuntime.pendingOperations()

    /**
     * 取消一条下载或离线操作。
     *
     * 取消是异步的：正在执行的下载会删除半截文件后才真正停止。
     *
     * @throws DuskWorkException 插件未安装时抛出。
     */
    fun cancel(id: UUID) {
        DuskWorkRuntime.requireOptions()
        DuskWorkRuntime.workManager().cancelWorkById(id)
    }

    /**
     * 取消框架自己入队的全部下载与离线操作。
     *
     * 只按框架标签取消，不影响宿主或其他库提交的任务。
     *
     * @throws DuskWorkException 插件未安装时抛出。
     */
    fun cancelAll() {
        DuskWorkRuntime.requireOptions()
        val manager: WorkManager = DuskWorkRuntime.workManager()
        manager.cancelAllWorkByTag(TAG_DOWNLOAD)
        manager.cancelAllWorkByTag(TAG_OPERATION)
    }

    /** 把下载请求编码为 `WorkRequest` 的输入数据。 */
    private fun downloadData(request: DuskDownloadRequest): Data = Data.Builder()
        .putString(DuskDownloadWorker.INPUT_URL, request.url)
        .putString(DuskDownloadWorker.INPUT_TARGET, request.target.toString())
        .putStringArray(
            DuskDownloadWorker.INPUT_HEADERS,
            request.headers
                .map { (name, value) -> name + DuskDownloadWorker.HEADER_SEPARATOR + value }
                .toTypedArray(),
        )
        .putString(DuskDownloadWorker.INPUT_SHA256, request.expectedSha256)
        .putBoolean(DuskDownloadWorker.INPUT_RESUME, request.resume)
        .build()

    /** 退避起始时长：10 秒，由 `WorkManager` 按指数放大。 */
    private const val BACKOFF_SECONDS: Long = 10L
}
