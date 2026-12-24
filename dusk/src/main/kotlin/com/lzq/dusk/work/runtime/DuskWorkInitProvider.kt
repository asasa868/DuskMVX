/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 11:20
 * @version 2.11.0
 * @description: 系统任务进程的 WorkManager 初始化 Provider
 *
 * 库清单移除了 `WorkManagerInitializer`，但系统 `JobScheduler` 在进程重建后拉起
 * `SystemJobService` 的时机早于业务代码。该 Provider 在进程启动最早期检查是否存在
 * 已持久化的 WorkManager 状态，仅在必要时完成初始化，保证冷启动零实例约束不退化。
 */
package com.lzq.dusk.work.runtime

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import com.lzq.dusk.core.plugin.builtin.CorePlugin

/**
 * 进程级 WorkManager 初始化入口。
 *
 * 只执行只读检查与必要的初始化，不对外暴露任何数据；宿主清单若移除本 Provider，
 * 仍可在 `WorkPlugin.install` 时按同一规则完成初始化。
 */
internal class DuskWorkInitProvider : ContentProvider() {
    override fun onCreate(): Boolean {
        val appContext = context?.applicationContext ?: return true
        // 插件默认只在主进程装配，系统任务服务也只运行在主进程。
        val mainProcess = (appContext as? Application)?.let { application ->
            runCatching { CorePlugin.resolveProcessName(application, null) == application.packageName }
                .getOrDefault(true)
        } ?: true
        DuskWorkRuntime.initializeForSystemProcess(appContext, mainProcess)
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}
