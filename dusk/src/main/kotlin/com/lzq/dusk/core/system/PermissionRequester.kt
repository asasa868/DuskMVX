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
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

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
 * @param showRationale 判断某个权限被拒后是否仍应展示申请理由，通常转发到 `Activity.shouldShowRequestPermissionRationale`。
 */
class ActivityResultPermissionRequester(
    private val launcher: ActivityResultLauncher<Array<String>>,
    private val showRationale: (String) -> Boolean,
) : PermissionRequester {
    private var pendingCallback: ((Map<String, PermissionStatus>) -> Unit)? = null
    private var requestedPermissions: List<String> = emptyList()

    override fun request(permissions: List<String>, onResult: (Map<String, PermissionStatus>) -> Unit) {
        requestedPermissions = permissions
        pendingCallback = onResult
        launcher.launch(permissions.toTypedArray())
    }

    /** 把启动器回调的授权结果转发进来，完成一次挂起的请求。 */
    fun onPermissionResult(grants: Map<String, Boolean>) {
        val callback = pendingCallback ?: return
        pendingCallback = null
        callback(PermissionStatusMapper.classify(grants, requestedPermissions, showRationale))
    }
}

/** 把系统授权结果翻译为三态权限状态。 */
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

/** 以挂起方式发起权限请求，便于在协程里顺序编排。 */
suspend fun PermissionRequester.requestAwait(permissions: List<String>): Map<String, PermissionStatus> =
    suspendCancellableCoroutine { continuation ->
        request(permissions) { result ->
            if (continuation.isActive) continuation.resume(result)
        }
    }

/** 权限相关的系统设置入口。 */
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
 * API 37 起访问局域网需要 `ACCESS_LOCAL_NETWORK`；更低版本系统没有该权限概念，
 * 一律视为已授权，宿主无需写版本分支。
 */
object LocalNetworkPermission {
    /** 局域网访问权限名。 */
    const val PERMISSION: String = "android.permission.ACCESS_LOCAL_NETWORK"

    /** 引入该权限的 API 等级。 */
    const val REQUIRED_SDK: Int = 37

    /** 判断当前系统是否需要该权限。 */
    fun isRequired(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = sdkInt >= REQUIRED_SDK

    /** 判断当前是否已获得局域网访问权限，低版本自动放行。 */
    fun isGranted(context: Context, sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        if (!isRequired(sdkInt)) {
            true
        } else {
            ContextCompat.checkSelfPermission(context, PERMISSION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
}
