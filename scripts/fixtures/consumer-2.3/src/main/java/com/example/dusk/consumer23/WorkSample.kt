/**
 * @projectName com.example.dusk.consumer23
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:30
 * @version 2.3.0
 * @description: 后台下载与离线队列示例
 *
 * 下载走断点续传与可选 SHA-256 校验，离线操作按幂等键去重并在恢复网络后自动重放；
 * 所有入口都要求 `Work` 插件已安装，未安装时抛出 `DuskWorkException` 而不是静默降级。
 */
package com.example.dusk.consumer23

import android.net.Uri
import com.lzq.dusk.work.DuskWork
import com.lzq.dusk.work.download.DuskDownloadRequest
import com.lzq.dusk.work.operation.DuskOperationHandler
import com.lzq.dusk.work.operation.DuskOperationRequest
import com.lzq.dusk.work.operation.DuskPendingOperation
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** 无参形态：默认允许计费网络、允许续传、完成后不做摘要校验。 */
fun downloadSimple(url: String, target: Uri): UUID = DuskWork.enqueueDownload(
    DuskDownloadRequest(url = url, target = target),
)

/** 有参形态：附加请求头、强制 SHA-256 校验、限定不计费网络并禁用续传。 */
fun downloadWithPolicy(
    url: String,
    target: Uri,
    headers: Map<String, String>,
    sha256: String,
): UUID = DuskWork.enqueueDownload(
    DuskDownloadRequest(
        url = url,
        target = target,
        headers = headers,
        expectedSha256 = sha256,
        allowedOverMetered = false,
        resume = false,
    ),
)

/** 幂等处理器。 */
object FavoriteHandler : DuskOperationHandler {
    const val ID: String = "favorite"

    override suspend fun execute(payload: String): Result<Unit> = runCatching {
        require(payload.isNotBlank()) { "载荷不得为空" }
    }
}

/** 无参形态：幂等键由业务保证唯一。 */
fun enqueueFavorite(articleId: Long, favorite: Boolean): UUID = DuskWork.enqueueOperation(
    DuskOperationRequest(
        idempotencyKey = "favorite:$articleId:$favorite",
        handlerId = FavoriteHandler.ID,
        payload = """{"articleId":$articleId,"favorite":$favorite}""",
    ),
)

/** 有参形态：自定义幂等键与处理器，便于多业务共用一个离线队列。 */
fun enqueueOperation(idempotencyKey: String, handlerId: String, payload: String): UUID =
    DuskWork.enqueueOperation(
        DuskOperationRequest(
            idempotencyKey = idempotencyKey,
            handlerId = handlerId,
            payload = payload,
        ),
    )

/** 观察队列：状态含 `ENQUEUED` / `RUNNING` / `SUCCEEDED` / `FAILED` / `BLOCKED` / `CANCELLED`。 */
fun CoroutineScope.renderPendingOperations(render: (List<DuskPendingOperation>) -> Unit) {
    launch { DuskWork.pendingOperations.collect(render) }
}

/** 取消：下载会先删除半截 `.part` 文件，再真正停止任务。 */
fun cancelWork(id: UUID) {
    DuskWork.cancel(id)
}
