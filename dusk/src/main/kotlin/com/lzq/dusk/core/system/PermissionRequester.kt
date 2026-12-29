/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 22:15
 * @version 2.0.0
 * @description: 组合式权限请求契约与结果分类
 *
 * 权限结果统一收敛为三态模型，拒绝与永久拒绝的区分交给宿主提供的
 * 「是否应展示申请理由」判断，避免核心包反向依赖任何兼容库。
 */
package com.lzq.dusk.core.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.result.ActivityResultLauncher
import androidx.annotation.AnyThread
import androidx.annotation.MainThread
import androidx.core.content.ContextCompat
import com.lzq.dusk.core.plugin.builtin.DuskLog
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** 单个权限的最终状态。 */
enum class PermissionStatus {
    /** 已授权。 */
    GRANTED,

    /** 用户本次拒绝，但仍可再次申请。 */
    DENIED,

    /** 用户永久拒绝，只能引导到系统设置页。 */
    PERMANENTLY_DENIED,
}

/**
 * 权限请求契约。
 *
 * 请求是异步的：宿主发起后由系统弹窗决定结果，结果通过 [onResult] 回调，
 * 键为权限名，值为三态结果。
 */
@MainThread
interface PermissionRequester {
    /** 发起一次多权限请求。 */
    fun request(permissions: List<String>, onResult: (Map<String, PermissionStatus>) -> Unit)
}

/**
 * 基于 [ActivityResultLauncher] 的适配实现。
 *
 * 调用方需用 `ActivityResultContracts.RequestMultiplePermissions()` 注册启动器，
 * 并在启动器回调中把授权结果转发给 [onPermissionResult]。
 *
 * 系统同一时刻只展示一个权限弹窗，而启动器回调不携带请求标识，
 * 因此这里把并发请求排队：只有队首请求处于在途状态，结果回来后再发起下一个。
 * 这样每个请求的结果都能对回自己的回调，不会互相覆盖，也不会让先发起的协程永久挂起。
 *
 * 所有方法都必须在主线程调用，与 `ActivityResultLauncher` 的线程约束一致。
 *
 * @param showRationale 判断某个权限被拒后是否仍应展示申请理由，通常转发到 `Activity.shouldShowRequestPermissionRationale`。
 */
@MainThread
class ActivityResultPermissionRequester(
    private val launcher: ActivityResultLauncher<Array<String>>,
    private val showRationale: (String) -> Boolean,
) : PermissionRequester {
    /** 取消处理可能来自其他线程，只允许它移除排队项，启动和在途状态仍由主线程管理。 */
    private val pending = ConcurrentLinkedQueue<PendingRequest>()

    /** 已经调用启动器、正在等待系统结果的请求；同一时刻最多一个。 */
    private var inFlight: PendingRequest? = null

    override fun request(permissions: List<String>, onResult: (Map<String, PermissionStatus>) -> Unit) {
        val request = PendingRequest(permissions, onResult)
        pending.add(request)
        launchNext(caller = request)
    }

    internal fun requestCancellable(
        permissions: List<String>,
        waiter: CancellableContinuation<Map<String, PermissionStatus>>,
    ) {
        val request = PendingRequest(permissions, { waiter.resume(it) }, waiter)
        pending.add(request)
        waiter.invokeOnCancellation { pending.remove(request) }
        launchNext()
    }

    /**
     * 把启动器回调的授权结果转发进来，完成当前在途请求。
     *
     * 没有在途请求时说明这是一次多余的迟到回调，直接忽略。
     */
    fun onPermissionResult(grants: Map<String, Boolean>) {
        val current = inFlight ?: return
        inFlight = null
        var failure: Throwable? = null
        try {
            // 在途请求即使已取消，也要等本次结果到达后才能启动后继请求。
            if (current.waiter?.isActive != false) {
                current.onResult(PermissionStatusMapper.classify(grants, current.permissions, showRationale))
            }
        } catch (error: Throwable) {
            if (current.waiter != null) current.waiter.resumeWithException(error) else failure = error
        }
        // 宿主回调抛异常也必须推进队列，避免后续排队请求永久停滞。
        try {
            launchNext()
        } catch (error: Throwable) {
            if (failure == null) throw error
            failure.addSuppressed(error)
        }
        failure?.let { throw it }
    }

    /** 逐项跳过已取消或启动失败的请求，直到队列为空或有一个请求在途。 */
    private fun launchNext(caller: PendingRequest? = null) {
        while (inFlight == null) {
            val next = pending.poll() ?: return
            if (next.waiter?.isActive == false) continue
            inFlight = next
            try {
                launcher.launch(next.permissions.toTypedArray())
                return
            } catch (error: Throwable) {
                // 同步回调可能已完成当前请求并启动下一项，不能误清后继请求。
                if (inFlight !== next) throw error
                inFlight = null
                when {
                    next.waiter != null -> next.waiter.resumeWithException(error)
                    next === caller -> throw error
                    // 已返回的回调接口没有异常通道，不能把启动错误抛给前一个请求。
                    else -> DuskLog.w("排队的权限请求启动失败", error)
                }
            }
        }
    }

    /** 一次待完成的权限请求。 */
    private class PendingRequest(
        val permissions: List<String>,
        val onResult: (Map<String, PermissionStatus>) -> Unit,
        val waiter: CancellableContinuation<Map<String, PermissionStatus>>? = null,
    )
}

/** 把系统授权结果翻译为三态权限状态。 */
@AnyThread
object PermissionStatusMapper {
    /**
     * 分类一次多权限请求结果。
     *
     * 未出现在 [grants] 中的权限视为拒绝；
     * 拒绝且不再需要展示申请理由时判定为永久拒绝。
     */
    fun classify(
        grants: Map<String, Boolean>,
        requested: List<String>,
        showRationale: (String) -> Boolean,
    ): Map<String, PermissionStatus> = requested.associateWith { permission ->
        when {
            grants[permission] == true -> PermissionStatus.GRANTED
            showRationale(permission) -> PermissionStatus.DENIED
            else -> PermissionStatus.PERMANENTLY_DENIED
        }
    }
}

/** 以挂起方式请求权限。内置请求器支持撤销排队请求，启动失败时向本次调用抛出异常。 */
@MainThread
suspend fun PermissionRequester.requestAwait(permissions: List<String>): Map<String, PermissionStatus> =
    suspendCancellableCoroutine { continuation ->
        if (this is ActivityResultPermissionRequester) {
            requestCancellable(permissions, continuation)
        } else {
            request(permissions) { result ->
                if (continuation.isActive) continuation.resume(result)
            }
        }
    }

/** 权限相关的系统设置入口。 */
@AnyThread
object PermissionSettings {
    /** 构建当前应用的系统设置页 `Intent`。 */
    fun createAppSettingsIntent(context: Context): Intent = createAppSettingsIntent(context, context.packageName)

    /** 构建指定包名的系统设置页 `Intent`。 */
    fun createAppSettingsIntent(context: Context, packageName: String): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}

/**
 * Android 17 局域网访问权限适配。
 *
 * 直接访问局域网时，系统与宿主目标版本均达到 37 才需要运行时申请。
 * 旧目标版本由系统根据联网权限隐式授权。使用系统设备选择器时无需申请广泛访问权限。
 */
@AnyThread
object LocalNetworkPermission {
    /** 局域网访问权限名。 */
    const val PERMISSION: String = "android.permission.ACCESS_LOCAL_NETWORK"

    /** 引入该权限的 API 等级。 */
    const val REQUIRED_SDK: Int = 37

    /** 仅判断系统版本是否达到权限引入门槛。决定是否发起申请请用 [shouldRequest]。 */
    fun isRequired(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = sdkInt >= REQUIRED_SDK

    /** 宿主已在清单声明权限且需要直接访问局域网时，判断是否还需申请。拒绝后由宿主决定重试时机。 */
    fun shouldRequest(context: Context, sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        isRequired(sdkInt) && context.applicationInfo.targetSdkVersion >= REQUIRED_SDK && !isGranted(context, sdkInt)

    /** 查询系统的实际授权结果，包含旧目标版本的隐式授权。低于 37 时无需此权限。 */
    fun isGranted(context: Context, sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        if (!isRequired(sdkInt)) {
            true
        } else {
            ContextCompat.checkSelfPermission(context, PERMISSION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
}
