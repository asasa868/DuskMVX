/**
 * @projectName com.lzq.dusk.testing
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 02:54
 * @version 2.0.0
 * @description: 可控权限请求测试替身
 *
 * 默认同步返回结果，也可关闭自动完成以模拟系统弹窗挂起；
 * 记录每次请求的权限清单，便于断言调用次数与顺序。
 */
package com.lzq.dusk.testing.fakes

import androidx.annotation.MainThread
import com.lzq.dusk.core.system.PermissionRequester
import com.lzq.dusk.core.system.PermissionStatus

/**
 * 权限请求替身。
 *
 * @param defaultStatus 未显式配置时的默认状态。
 * @param autoComplete 是否在请求时立即回调结果。
 */
@MainThread
class FakePermissionRequester(
    private val defaultStatus: PermissionStatus = PermissionStatus.GRANTED,
    private val autoComplete: Boolean = true,
) : PermissionRequester {
    private val statuses = mutableMapOf<String, PermissionStatus>()
    private val requests = mutableListOf<List<String>>()
    private var pending: PendingRequest? = null

    /** 已发起的请求清单。 */
    val requestedPermissions: List<List<String>>
        get() = synchronized(requests) { requests.toList() }

    override fun request(permissions: List<String>, onResult: (Map<String, PermissionStatus>) -> Unit) {
        synchronized(requests) { requests += permissions }
        val result = permissions.associateWith { statuses[it] ?: defaultStatus }
        if (autoComplete) {
            onResult(result)
        } else {
            pending = PendingRequest(permissions, onResult)
        }
    }

    /** 设置某个权限的返回状态。 */
    fun setStatus(permission: String, status: PermissionStatus) {
        statuses[permission] = status
    }

    /** 完成当前挂起的请求；没有挂起请求时返回 `false`。 */
    fun completePending(): Boolean {
        val request = pending ?: return false
        pending = null
        request.onResult(request.permissions.associateWith { statuses[it] ?: defaultStatus })
        return true
    }

    private class PendingRequest(
        val permissions: List<String>,
        val onResult: (Map<String, PermissionStatus>) -> Unit,
    )
}
