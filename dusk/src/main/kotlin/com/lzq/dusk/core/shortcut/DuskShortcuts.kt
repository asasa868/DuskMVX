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
import androidx.annotation.AnyThread
import androidx.annotation.WorkerThread
import com.lzq.dusk.core.i18n.DuskErrorText

@AnyThread
class DuskShortcuts(context: Context) {
    private val app = context.applicationContext
    private val manager = checkNotNull(app.getSystemService(ShortcutManager::class.java))

    val declared: List<ShortcutInfo> get() = manager.manifestShortcuts
    val dynamic: List<ShortcutInfo> get() = manager.dynamicShortcuts

    /** 显式指定本应用页面，防止被其他应用接收。 */
    fun create(id: String, label: String, icon: Int, target: Intent): ShortcutInfo {
        require(id.isNotBlank() && label.isNotBlank() && icon != 0) {
            DuskErrorText.resolveKey(app, "dusk_error_shortcut_fields_required")
        }
        require(target.component?.packageName == app.packageName && !target.action.isNullOrBlank()) {
            DuskErrorText.resolveKey(app, "dusk_error_shortcut_target_required")
        }
        return ShortcutInfo.Builder(app, id).setShortLabel(label).setIcon(Icon.createWithResource(app, icon))
            .setIntent(Intent(target)).build()
    }

    @WorkerThread
    fun add(item: ShortcutInfo): Boolean = manager.addDynamicShortcuts(listOf(item))

    @WorkerThread
    fun update(item: ShortcutInfo): Boolean = manager.updateShortcuts(listOf(item))
    fun remove(id: String) {
        require(id.isNotBlank()) {
            DuskErrorText.resolveKey(app, "dusk_error_shortcut_id_required")
        }
        manager.removeDynamicShortcuts(listOf(id))
    }
}
