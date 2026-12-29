/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 18:50
 * @version 2.0.0
 * @description: 默认内置插件线程安全注册表
 *
 * 注册表持有「默认全装」所需的插件实例：内核自身只登记 `Core`、`Logging`、`Crash`，
 * `Network`、`Storage`、`WebView`、`Work`、`Navigation`、`Auth` 由根包在初始化前通过 [register] 追加，
 * 因此内核包永远不会反向导入任何上层能力包。
 */
package com.lzq.dusk.core.plugin

import androidx.annotation.AnyThread
import com.lzq.dusk.core.i18n.DuskErrorText
import java.util.Collections
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import com.lzq.dusk.core.plugin.builtin.CorePlugin
import com.lzq.dusk.core.plugin.builtin.CrashPlugin
import com.lzq.dusk.core.plugin.builtin.LoggingPlugin

/** 暴露稳定顺序的默认插件清单，并允许后续版本追加内置插件。 */
@AnyThread
object DuskDefaultPlugins {
    private val lock = ReentrantLock()
    private val builtIns: List<DuskPlugin<*>> = listOf(CorePlugin, LoggingPlugin, CrashPlugin)
    private var registered: List<DuskPlugin<*>> = builtIns

    /** 返回不可修改且无重复的全部内置插件标识，顺序稳定。 */
    val ids: List<String> = Collections.unmodifiableList(listOf(
        BuiltInPluginIds.CORE,
        BuiltInPluginIds.LOGGING,
        BuiltInPluginIds.CRASH,
        BuiltInPluginIds.NETWORK,
        BuiltInPluginIds.STORAGE,
        BuiltInPluginIds.WEBVIEW,
        BuiltInPluginIds.WORK,
        BuiltInPluginIds.NAVIGATION,
        BuiltInPluginIds.AUTH,
        BuiltInPluginIds.MEDIA,
        BuiltInPluginIds.CAMERA,
        BuiltInPluginIds.TELEMETRY,
        BuiltInPluginIds.PUSH,
        BuiltInPluginIds.DEBUG,
    ))

    /** 返回当前已注册的内置插件实例，顺序稳定且不可修改。 */
    val plugins: List<DuskPlugin<*>>
        get() = lock.withLock { registered }

    /** 判断给定标识是否属于框架默认插件标识集合。 */
    fun contains(id: String): Boolean = id in ids

    /** 按标识查找已注册的内置插件，不存在时返回空值。 */
    fun find(id: String): DuskPlugin<*>? = lock.withLock { registered.firstOrNull { it.id == id } }

    /**
     * 注册一个内置插件。
     *
     * 同一标识重复注册时后者覆盖前者，供后续版本把新能力并入「默认全装」。
     *
     * @throws IllegalArgumentException 插件标识为空或与既有插件重复声明为不同实现时抛出。
     */
    fun register(plugin: DuskPlugin<*>) {
        require(plugin.id.isNotBlank()) {
            DuskErrorText.resolveKey("dusk_error_plugin_builtin_id_required")
        }
        lock.withLock {
            val existing = registered.filterNot { it.id == plugin.id }
            registered = Collections.unmodifiableList(existing + plugin)
        }
    }

    /** 移除指定标识的内置插件，返回是否确实移除了某个插件。 */
    fun unregister(id: String): Boolean = lock.withLock {
        val next = registered.filterNot { it.id == id }
        val changed = next.size != registered.size
        if (changed) registered = Collections.unmodifiableList(next)
        changed
    }

    /** 恢复为 2.0.0 阶段的内置插件集合，供测试隔离使用。 */
    fun reset() {
        lock.withLock { registered = builtIns }
    }
}
