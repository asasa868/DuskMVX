/**
 * @projectName com.lzq.dusk.core.shortcut
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 17:12
 * @version 2.8.0
 * @description: 应用快捷方式
 *
 * 静态入口由清单声明，动态入口仅增改指定标识，保留宿主其他快捷方式。
 */
package com.lzq.dusk.core.shortcut

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon

class DuskShortcuts(context: Context) {
    private val app = context.applicationContext
    private val manager = checkNotNull(app.getSystemService(ShortcutManager::class.java))

    val declared: List<ShortcutInfo> get() = manager.manifestShortcuts
    val dynamic: List<ShortcutInfo> get() = manager.dynamicShortcuts

    /** 显式指定本应用页面，防止被其他应用接收。 */
    fun create(id: String, label: String, icon: Int, target: Intent): ShortcutInfo {
        require(id.isNotBlank() && label.isNotBlank() && icon != 0) { "请指定标识、名称和图标" }
        require(target.component?.packageName == app.packageName && !target.action.isNullOrBlank()) { "请指定本应用页面及动作" }
        return ShortcutInfo.Builder(app, id).setShortLabel(label).setIcon(Icon.createWithResource(app, icon))
            .setIntent(Intent(target)).build()
    }

    fun add(item: ShortcutInfo): Boolean = manager.addDynamicShortcuts(listOf(item))
    fun update(item: ShortcutInfo): Boolean = manager.updateShortcuts(listOf(item))
    fun remove(id: String) {
        require(id.isNotBlank()) { "标识不能为空" }
        manager.removeDynamicShortcuts(listOf(id))
    }
}
