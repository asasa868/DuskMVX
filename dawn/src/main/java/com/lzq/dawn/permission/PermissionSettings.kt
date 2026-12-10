/**
 * @projectName com.lzq.dawn.permission
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 11:36
 * @version 1.6.0
 * @description: 应用权限设置详情页跳转辅助工具
 *
 * 复用底层意图工具构造应用详情页意图并安全启动设置页；
 * 不依赖全局应用单例，无法解析或受权限限制时返回假而不崩溃，框架不自动静默跳设置。
 */
package com.lzq.dawn.permission

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import com.lzq.dawn.util.components.intent.IntentUtils

/** 应用详情设置页跳转辅助入口，由宿主按需显式调用。 */
object PermissionSettings {
    /**
     * 构造跳转到当前上下文对应应用详情设置页的意图。
     *
     * @param context 用于读取目标包名及识别上下文类型的宿主上下文。
     * @param newTask 是否附加新任务栈标志；非活动上下文默认开启。
     * @return 指向系统应用详情设置页的意图对象。
     */
    fun createAppDetailsIntent(
        context: Context,
        newTask: Boolean = context !is Activity,
    ): Intent {
        return IntentUtils.getLaunchAppDetailsSettingsIntent(context.packageName, newTask)
    }

    /**
     * 尝试打开当前应用的系统设置详情页。
     *
     * @param context 用于启动设置页的宿主上下文。
     * @return 成功发起跳转时返回真；包名为空、系统无匹配页面或被安全策略拦截时返回假。
     */
    fun openAppDetails(context: Context): Boolean {
        if (context.packageName.isBlank()) return false
        val intent = createAppDetailsIntent(context)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
