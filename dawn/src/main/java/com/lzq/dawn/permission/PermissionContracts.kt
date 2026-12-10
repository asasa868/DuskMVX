/**
 * @projectName com.lzq.dawn.permission
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 11:36
 * @version 1.6.0
 * @description: 权限请求薄封装的公开状态、结果与回调契约
 *
 * 声明权限发起即时状态、不可变三桶互斥分桶结果及解释理由续行与结果回调接口；
 * 不包含任何界面框架实现，不引入第三方权限库，也不主动合并声明危险权限。
 */
package com.lzq.dawn.permission

import androidx.annotation.MainThread

/** 权限请求发起时的即时调度结果。 */
enum class PermissionLaunchStatus {
    /** 全部目标权限在发起前已具备授权资格，并已同步回传全允许结果。 */
    ALREADY_GRANTED,

    /** 存在需要展示用途说明的未授予权限，已转交理由回调等待继续或取消。 */
    AWAITING_RATIONALE,

    /** 已调起系统权限请求界面，最终结果将通过注册的结果回调异步投递。 */
    LAUNCHED,

    /** 当前请求器已有在途请求，本次重复发起已被安全忽略。 */
    IGNORED_IN_FLIGHT,

    /** 宿主当前未处于前台可用状态或已销毁，拒绝发起权限弹窗。 */
    REJECTED_NOT_FOREGROUND,
}

/**
 * 单次权限请求完成后的不可变分组结果。
 *
 * 已授予、可再询问拒绝与不再提示拒绝三个列表严格互斥，且并集对应本次请求的去重权限集合。
 *
 * @property requested 本次请求去重保序后的权限列表。
 * @property granted 已获得授权的权限列表。
 * @property denied 未获授权且系统允许再次说明理由的权限列表。
 * @property permanentlyDenied 系统回调拒绝后不再展示系统询问框的权限列表。
 */
data class PermissionResult(
    val requested: List<String>,
    val granted: List<String>,
    val denied: List<String>,
    val permanentlyDenied: List<String>,
) {
    /** 本次请求的全部权限是否均已获得授权。 */
    val allGranted: Boolean
        get() = denied.isEmpty() && permanentlyDenied.isEmpty()

    /** 是否存在系统判定不再展示询问框、需引导至应用设置页处理的被拒权限。 */
    val hasPermanentlyDenied: Boolean
        get() = permanentlyDenied.isNotEmpty()
}

/**
 * 解释用途理由的续行控制句柄。
 *
 * 单次有效且随宿主销毁自动失效，重复调用不会产生副作用或重复回调。
 */
interface PermissionRationaleRequest {
    /** 当前未获授权且命中理由提示条件的权限清单不可变副本。 */
    val permissions: List<String>

    /**
     * 宿主展示说明后确认继续发起系统权限请求。
     *
     * 必须从主线程调用；若宿主已退至后台或已销毁则返回后台拒绝状态，若句柄已消费则忽略。
     * @return 继续调起系统请求后的即时状态。
     */
    @MainThread
    fun proceed(): PermissionLaunchStatus

    /**
     * 宿主或用户放弃本次授权；释放请求器在途状态并以拒绝结果收口。
     *
     * 必须从主线程调用；在未经过系统弹窗前取消不会将权限标为永久拒绝。
     */
    @MainThread
    fun cancel()
}

/** 解释理由回调；由宿主向用户说明用途并决定续行或放弃。 */
fun interface PermissionRationaleCallback {
    /**
     * 当存在未授权且需展示理由说明的权限时在主线程回调。
     *
     * @param request 本次理由说明对应的续行或取消句柄。
     */
    fun onRationale(request: PermissionRationaleRequest)
}

/** 权限结果回调；在宿主预注册阶段绑定以保障重建后完整接收投递。 */
fun interface PermissionResultCallback {
    /**
     * 当权限请求立即满足、取消或系统弹窗返回后在主线程回调。
     *
     * @param result 本次请求的不可变三桶分组结果。
     */
    fun onResult(result: PermissionResult)
}
