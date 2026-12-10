/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 14:11
 * @version 1.7.0
 * @description: 分页加载器与权限覆盖示例
 *
 * 覆盖分页加载器、权限请求器与权限设置跳转的公开成员。
 */
package com.example.duskmvx.wanandroid.usage.snippets

import android.content.Context
import android.content.Intent
import com.example.duskmvx.wanandroid.usage.UsageDatabase
import com.lzq.dawn.page.IndexedPageLoader
import com.lzq.dawn.page.PageLoader
import com.lzq.dawn.page.PageResult
import com.lzq.dawn.permission.PermissionRationaleCallback
import com.lzq.dawn.permission.PermissionRationaleRequest
import com.lzq.dawn.permission.PermissionRequester
import com.lzq.dawn.permission.PermissionResult
import com.lzq.dawn.permission.PermissionResultCallback
import com.lzq.dawn.permission.PermissionSettings
import com.lzq.dawn.room.DawnRoom

/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 15:40
 * @version 1.7.0
 * @description: 1.6 分页加载器、权限结果与设置入口的补充片段
 *
 * 分页控制器接受页码或游标两种加载器；权限结果按请求、授予、拒绝与永久拒绝四桶读取；
 * 永久拒绝时通过设置入口引导用户；数据库预热用于首屏前建立单库连接。
 */

// region snippet:coverage.page-loaders
/** 页码与游标加载器都是函数式接口，返回条目与下页键。 */
fun pageLoadersSurface(): List<PageResult<String, Int>> {
    val cursorLoader = PageLoader<String, Int> { key -> PageResult(listOf("游标" + (key ?: 0)), (key ?: 0) + 1) }
    val indexedLoader = IndexedPageLoader<String> { page -> PageResult(listOf("第" + page + "页"), page + 1) }
    val cursorLoad: suspend (Int?) -> PageResult<String, Int> = { key -> cursorLoader.load(key) }
    val indexedLoad: suspend (Int) -> PageResult<String, Int> = { page -> indexedLoader.load(page) }
    check(cursorLoad.hashCode() != indexedLoad.hashCode())
    return listOf(PageResult(listOf("示例"), null, endReached = true))
}
// endregion snippet:coverage.page-loaders

// region snippet:coverage.permission
/** 权限结果四桶与两个回调的最小实现；请求结果由页面按状态展示。 */
fun permissionSurface(requester: PermissionRequester): String {
    val inFlight = requester.isInFlight
    val status = requester.request(android.Manifest.permission.CAMERA)
    val sample = PermissionResult(
        requested = listOf(android.Manifest.permission.CAMERA),
        granted = emptyList(),
        denied = listOf(android.Manifest.permission.CAMERA),
        permanentlyDenied = emptyList(),
    )
    check(sample.requested.size == 1 && sample.granted.isEmpty() && sample.denied.size == 1)
    check(sample.permanentlyDenied.isEmpty() && !sample.allGranted && !sample.hasPermanentlyDenied)
    val rationale = object : PermissionRationaleCallback {
        override fun onRationale(request: PermissionRationaleRequest) = Unit
    }
    val callback = object : PermissionResultCallback {
        override fun onResult(result: PermissionResult) = Unit
    }
    check(rationale is PermissionRationaleCallback && callback is PermissionResultCallback)
    return status.name + "，在途=" + inFlight
}

/** 永久拒绝后跳转应用详情；从非 Activity 上下文打开时使用新任务。 */
fun permissionSettingsIntent(context: Context, newTask: Boolean): Intent =
    PermissionSettings.createAppDetailsIntent(context, newTask)
// endregion snippet:coverage.permission

// region snippet:coverage.room-prewarm
/** 在首屏前预热单库实例；多名称注册时改用带名称的获取入口。 */
fun roomPrewarmSurface() {
    DawnRoom.prewarm<UsageDatabase>()
}
// endregion snippet:coverage.room-prewarm
