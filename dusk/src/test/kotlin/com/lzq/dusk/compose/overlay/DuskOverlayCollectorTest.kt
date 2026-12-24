/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 00:24
 * @version 2.0.0
 * @description: 全局反馈订阅与退订测试
 *
 * 验证三类事件都能投递到订阅方，并断言取消任务后订阅计数归零，
 * 证明浮层宿主离开组合后不会留下任何泄漏订阅。
 */
package com.lzq.dusk.compose.overlay

import com.lzq.dusk.core.ui.DuskDialogRequest
import com.lzq.dusk.core.ui.DuskLoadingState
import com.lzq.dusk.core.ui.DuskOverlayController
import com.lzq.dusk.core.ui.DuskSnackbarRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DuskOverlayCollectorTest {
    @Test
    fun deliversSnackbarDialogAndLoadingEvents() = runBlocking {
        val controller = DuskOverlayController()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val snackbars = mutableListOf<DuskSnackbarRequest>()
        val dialogs = mutableListOf<DuskDialogRequest>()
        val loadings = mutableListOf<DuskLoadingState>()
        val job = DuskOverlayCollector(controller).launch(
            scope = scope,
            onSnackbar = { snackbars += it },
            onDialog = { dialogs += it },
            onLoading = { loadings += it },
        )
        try {
            withTimeout(2_000) { controller.snackbarSubscriberCount.first { it > 0 } }
            withTimeout(2_000) { controller.dialogSubscriberCount.first { it > 0 } }

            controller.showSnackbar("保存成功", actionLabel = "撤销")
            controller.showDialog("确认删除？", title = "提示")
            controller.showLoading("加载中")

            waitUntil {
                snackbars.size == 1 && dialogs.size == 1 && loadings.any { it.isLoading }
            }
            assertEquals("保存成功", snackbars.single().message)
            assertEquals("撤销", snackbars.single().actionLabel)
            assertEquals("确认删除？", dialogs.single().message)
            assertEquals("加载中", loadings.last().message)
        } finally {
            job.cancel()
            scope.cancel()
        }
    }

    @Test
    fun cancellingSubscriptionReleasesEveryFlow() = runBlocking {
        val controller = DuskOverlayController()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val job = DuskOverlayCollector(controller).launch(scope)

        withTimeout(2_000) { controller.snackbarSubscriberCount.first { it > 0 } }
        withTimeout(2_000) { controller.dialogSubscriberCount.first { it > 0 } }

        job.cancel()

        withTimeout(2_000) { controller.snackbarSubscriberCount.first { it == 0 } }
        withTimeout(2_000) { controller.dialogSubscriberCount.first { it == 0 } }
        assertEquals(0, controller.snackbarSubscriberCount.value)
        assertEquals(0, controller.dialogSubscriberCount.value)
        scope.cancel()
    }

    @Test
    fun eventsAfterCancellationAreNotDelivered() = runBlocking {
        val controller = DuskOverlayController()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val snackbars = mutableListOf<DuskSnackbarRequest>()
        val job = DuskOverlayCollector(controller).launch(scope, onSnackbar = { snackbars += it })

        withTimeout(2_000) { controller.snackbarSubscriberCount.first { it > 0 } }
        job.cancel()
        withTimeout(2_000) { controller.snackbarSubscriberCount.first { it == 0 } }

        controller.showSnackbar("取消后不应收到")
        delay(100)

        assertTrue(snackbars.isEmpty())
        scope.cancel()
    }

    private suspend fun waitUntil(condition: () -> Boolean) {
        withTimeout(2_000) {
            while (!condition()) delay(10)
        }
    }
}
