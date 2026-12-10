/**
 * @projectName com.lzq.dawn.permission
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 11:36
 * @version 1.6.0
 * @description: 基于系统结果契约预注册的权限请求器与宿主注册扩展
 *
 * 统一委托标准多权限系统契约处理单权限与多权限请求，内建去重分桶、理由回调、永久拒绝判定、
 * 在途防重、前台状态守卫及销毁清理；对局域网权限直接委托既有局域网权限工具做系统版本判断，
 * 主构造器私有化，仅通过预注册扩展创建并要求注册时绑定结果回调。
 */
package com.lzq.dawn.permission

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.MainThread
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.lzq.dawn.util.network.LocalNetworkPermission
import java.util.Collections

/**
 * 基于系统多权限结果契约预注册的权限请求句柄。
 *
 * 所有状态读写与发起调用均要求在主线程执行；
 * 仅在宿主至少处于启动态时允许弹出系统请求，宿主销毁时自动失效挂起理由并释放锁。
 */
class PermissionRequester private constructor(
    private val lifecycleOwner: LifecycleOwner,
    private val isHostForeground: () -> Boolean,
    private val activityProvider: () -> Activity?,
    private val contextProvider: () -> Context,
    private val onRationale: PermissionRationaleCallback?,
    private val onResult: PermissionResultCallback,
) {
    private var launcher: ActivityResultLauncher<Array<String>>? = null
    private var inFlight = false
    private var destroyed = false
    private var pendingRequest: PendingRequest? = null
    private var activeRationale: RationaleHandle? = null

    /** 当前是否正在等待理由说明确认或系统权限请求返回。 */
    val isInFlight: Boolean
        get() = inFlight

    init {
        lifecycleOwner.lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_DESTROY) {
                    onHostDestroyed()
                }
            },
        )
        if (lifecycleOwner.lifecycle.currentState == Lifecycle.State.DESTROYED) {
            onHostDestroyed()
        }
    }

    /**
     * 请求单个运行时权限。
     *
     * @param permission 待请求的权限名称，不能为空白字符串。
     * @return 请求发起时的即时状态。
     * @throws IllegalArgumentException 权限名称为空白时抛出。
     * @throws IllegalStateException 非主线程调用时抛出。
     */
    @MainThread
    fun request(permission: String): PermissionLaunchStatus {
        return request(listOf(permission))
    }

    /**
     * 请求一组运行时权限；自动按首次出现顺序去重并仅向系统申请未授予部分。
     *
     * @param permissions 待请求的权限集合，不能为空且不能包含空白字符串。
     * @return 请求发起时的即时状态。
     * @throws IllegalArgumentException 集合为空或任一权限为空白时抛出。
     * @throws IllegalStateException 非主线程调用时抛出。
     */
    @MainThread
    fun request(permissions: Collection<String>): PermissionLaunchStatus {
        requireMainThread()
        val requested = normalizePermissions(permissions)
        if (inFlight) {
            return PermissionLaunchStatus.IGNORED_IN_FLIGHT
        }
        if (destroyed || !isHostForeground()) {
            return PermissionLaunchStatus.REJECTED_NOT_FOREGROUND
        }
        val activity = activityProvider() ?: return PermissionLaunchStatus.REJECTED_NOT_FOREGROUND
        val missing = requested.filterNot { isPermissionGranted(activity, it) }
        if (missing.isEmpty()) {
            val grantedAll = PermissionResult(
                requested = requested,
                granted = requested,
                denied = emptyList(),
                permanentlyDenied = emptyList(),
            )
            onResult.onResult(grantedAll)
            return PermissionLaunchStatus.ALREADY_GRANTED
        }
        val rationalePermissions = missing.filter {
            ActivityCompat.shouldShowRequestPermissionRationale(activity, it)
        }
        if (onRationale != null && rationalePermissions.isNotEmpty()) {
            val handle = RationaleHandle(
                requester = this,
                permissions = immutableList(rationalePermissions),
            )
            inFlight = true
            pendingRequest = PendingRequest(requested = requested, missing = missing)
            activeRationale = handle
            try {
                onRationale.onRationale(handle)
            } catch (error: Throwable) {
                if (activeRationale === handle) {
                    clearInFlight()
                }
                throw error
            }
            return PermissionLaunchStatus.AWAITING_RATIONALE
        }
        return launchSystemPermissions(requested = requested, missing = missing)
    }

    internal fun bindLauncher(targetLauncher: ActivityResultLauncher<Array<String>>) {
        launcher = targetLauncher
    }

    internal fun onSystemResult(grants: Map<String, Boolean>) {
        val pending = pendingRequest
        val wasDestroyed = destroyed
        clearInFlight()
        if (wasDestroyed) return

        val requested = pending?.requested ?: immutableList(grants.keys.toList())
        val missingSet = pending?.missing?.toSet() ?: grants.keys
        val activity = activityProvider()
        val grantedList = ArrayList<String>()
        val deniedList = ArrayList<String>()
        val permanentlyDeniedList = ArrayList<String>()

        if (activity == null) {
            val context = contextProvider()
            for (permission in requested) {
                val allowed = (permission !in missingSet || grants[permission] == true) &&
                    isPermissionGranted(context, permission)
                if (allowed) {
                    grantedList += permission
                } else {
                    deniedList += permission
                }
            }
        } else {
            for (permission in requested) {
                val allowed = (permission !in missingSet || grants[permission] != false) &&
                    isPermissionGranted(activity, permission)
                when {
                    allowed -> grantedList += permission
                    ActivityCompat.shouldShowRequestPermissionRationale(activity, permission) ->
                        deniedList += permission
                    else -> permanentlyDeniedList += permission
                }
            }
        }

        onResult.onResult(
            PermissionResult(
                requested = requested,
                granted = immutableList(grantedList),
                denied = immutableList(deniedList),
                permanentlyDenied = immutableList(permanentlyDeniedList),
            ),
        )
    }

    private fun launchSystemPermissions(
        requested: List<String>,
        missing: List<String>,
    ): PermissionLaunchStatus {
        val targetLauncher = checkNotNull(launcher) { "权限启动器尚未注册" }
        inFlight = true
        pendingRequest = PendingRequest(requested = requested, missing = missing)
        activeRationale = null
        return try {
            targetLauncher.launch(missing.toTypedArray())
            PermissionLaunchStatus.LAUNCHED
        } catch (error: Throwable) {
            clearInFlight()
            throw error
        }
    }

    private fun proceedFromRationale(handle: RationaleHandle): PermissionLaunchStatus {
        requireMainThread()
        if (handle.isConsumed || activeRationale !== handle) {
            return if (destroyed || !isHostForeground()) {
                PermissionLaunchStatus.REJECTED_NOT_FOREGROUND
            } else {
                PermissionLaunchStatus.IGNORED_IN_FLIGHT
            }
        }
        if (destroyed || !isHostForeground()) {
            handle.invalidate()
            clearInFlight()
            return PermissionLaunchStatus.REJECTED_NOT_FOREGROUND
        }
        val pending = pendingRequest
        if (pending == null) {
            handle.invalidate()
            clearInFlight()
            return PermissionLaunchStatus.REJECTED_NOT_FOREGROUND
        }
        handle.invalidate()
        activeRationale = null
        val activity = activityProvider()
        if (activity == null) {
            clearInFlight()
            return PermissionLaunchStatus.REJECTED_NOT_FOREGROUND
        }
        val stillMissing = pending.requested.filterNot { isPermissionGranted(activity, it) }
        if (stillMissing.isEmpty()) {
            clearInFlight()
            onResult.onResult(
                PermissionResult(
                    requested = pending.requested,
                    granted = pending.requested,
                    denied = emptyList(),
                    permanentlyDenied = emptyList(),
                ),
            )
            return PermissionLaunchStatus.ALREADY_GRANTED
        }
        return launchSystemPermissions(requested = pending.requested, missing = stillMissing)
    }

    private fun cancelFromRationale(handle: RationaleHandle) {
        requireMainThread()
        if (handle.isConsumed || destroyed || activeRationale !== handle) {
            handle.invalidate()
            return
        }
        val pending = pendingRequest
        handle.invalidate()
        clearInFlight()
        if (pending == null) return

        val context = activityProvider() ?: contextProvider()
        val grantedList = ArrayList<String>()
        val deniedList = ArrayList<String>()
        for (permission in pending.requested) {
            if (isPermissionGranted(context, permission)) {
                grantedList += permission
            } else {
                deniedList += permission
            }
        }
        onResult.onResult(
            PermissionResult(
                requested = pending.requested,
                granted = immutableList(grantedList),
                denied = immutableList(deniedList),
                permanentlyDenied = emptyList(),
            ),
        )
    }

    private fun onHostDestroyed() {
        destroyed = true
        activeRationale?.invalidate()
        clearInFlight()
    }

    private fun clearInFlight() {
        inFlight = false
        pendingRequest = null
        activeRationale = null
    }

    private class PendingRequest(
        val requested: List<String>,
        val missing: List<String>,
    )

    private class RationaleHandle(
        private val requester: PermissionRequester,
        override val permissions: List<String>,
    ) : PermissionRationaleRequest {
        var isConsumed = false
            private set

        fun invalidate() {
            isConsumed = true
        }

        override fun proceed(): PermissionLaunchStatus {
            return requester.proceedFromRationale(this)
        }

        override fun cancel() {
            requester.cancelFromRationale(this)
        }
    }

    internal companion object {
        internal fun create(
            lifecycleOwner: LifecycleOwner,
            isHostForeground: () -> Boolean,
            activityProvider: () -> Activity?,
            contextProvider: () -> Context,
            onRationale: PermissionRationaleCallback?,
            onResult: PermissionResultCallback,
        ): PermissionRequester {
            return PermissionRequester(
                lifecycleOwner = lifecycleOwner,
                isHostForeground = isHostForeground,
                activityProvider = activityProvider,
                contextProvider = contextProvider,
                onRationale = onRationale,
                onResult = onResult,
            )
        }
    }
}

/**
 * 在活动到达启动态之前预注册权限请求器。
 *
 * 必须在主线程且活动处于启动前生命周期内调用，否则系统结果注册机制会抛出状态异常。
 * @param onRationale 可选用途说明回调；为空时遇到需解释权限也直接发起系统请求。
 * @param onResult 权限结果回调，绑定到当前活动注册期。
 * @return 可在交互事件中重复调用的权限请求句柄。
 * @throws IllegalStateException 非主线程调用或在活动启动后调用时抛出。
 */
@MainThread
fun ComponentActivity.registerPermissionRequester(
    onRationale: PermissionRationaleCallback? = null,
    onResult: PermissionResultCallback,
): PermissionRequester {
    requireMainThread()
    lateinit var requester: PermissionRequester
    val launcher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
        activityResultRegistry,
    ) { grants ->
        requester.onSystemResult(grants)
    }
    requester = PermissionRequester.create(
        lifecycleOwner = this,
        isHostForeground = {
            lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                !isFinishing &&
                !isDestroyed
        },
        activityProvider = { this },
        contextProvider = { this },
        onRationale = onRationale,
        onResult = onResult,
    )
    requester.bindLauncher(launcher)
    return requester
}

/**
 * 在片段到达启动态之前预注册权限请求器。
 *
 * 必须在主线程且片段创建阶段调用，否则系统结果注册机制会抛出状态异常。
 * @param onRationale 可选用途说明回调；为空时遇到需解释权限也直接发起系统请求。
 * @param onResult 权限结果回调，绑定到当前片段注册期。
 * @return 可在交互事件中重复调用的权限请求句柄。
 * @throws IllegalStateException 非主线程调用或在片段启动后调用时抛出。
 */
@MainThread
fun Fragment.registerPermissionRequester(
    onRationale: PermissionRationaleCallback? = null,
    onResult: PermissionResultCallback,
): PermissionRequester {
    requireMainThread()
    lateinit var requester: PermissionRequester
    val launcher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        requester.onSystemResult(grants)
    }
    requester = PermissionRequester.create(
        lifecycleOwner = this,
        isHostForeground = {
            val hostActivity = activity
            isAdded &&
                lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                hostActivity != null &&
                hostActivity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                !hostActivity.isFinishing &&
                !hostActivity.isDestroyed
        },
        activityProvider = { activity },
        contextProvider = { requireContext() },
        onRationale = onRationale,
        onResult = onResult,
    )
    requester.bindLauncher(launcher)
    return requester
}

private fun isPermissionGranted(context: Context, permission: String): Boolean {
    if (permission == LocalNetworkPermission.PERMISSION) {
        return LocalNetworkPermission.isGranted(context)
    }
    return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

private fun normalizePermissions(permissions: Collection<String>): List<String> {
    require(permissions.isNotEmpty()) { "权限列表不能为空" }
    val orderedUnique = ArrayList<String>(permissions.size)
    val seen = LinkedHashSet<String>(permissions.size)
    for (permission in permissions) {
        require(permission.isNotBlank()) { "权限名称不能为空白" }
        if (seen.add(permission)) {
            orderedUnique += permission
        }
    }
    return immutableList(orderedUnique)
}

private fun immutableList(items: List<String>): List<String> {
    if (items.isEmpty()) return emptyList()
    return Collections.unmodifiableList(ArrayList(items))
}

private fun requireMainThread() {
    check(Looper.myLooper() != null && Looper.myLooper() == Looper.getMainLooper()) {
        "权限请求器的此操作必须在主线程调用"
    }
}
