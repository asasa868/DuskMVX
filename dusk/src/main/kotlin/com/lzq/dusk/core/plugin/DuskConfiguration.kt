/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 20:30
 * @version 2.0.0
 * @description: 双槽合并的初始化配置
 *
 * 引擎严格区分「内置默认槽」与「宿主显式槽」：默认全装，宿主 `install` 优先覆盖同 id 的默认配置，
 * `replace` 整件接管内置实现，`disable` 精准摘除；冻结期统一完成宿主误写校验、
 * 依赖存在性校验与 Kahn 拓扑排序，任何歧义都在启动前暴露。
 */
package com.lzq.dusk.core.plugin

import androidx.annotation.AnyThread
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText

/** 冻结后的插件条目，配置已在冻结期完成实例化与宿主微调。 */
internal class DuskPluginEntry(
    val plugin: DuskPlugin<*>,
    val config: Any,
    val source: PluginSource,
    val stage: InitStage,
    private val installer: (DuskPluginContext) -> Unit,
) {
    /** 使用冻结时捕获的具体配置类型安装插件，避免运行期不安全的泛型转换。 */
    fun install(context: DuskPluginContext) = installer(context)
}

private fun <C : Any> createPluginEntry(
    plugin: DuskPlugin<C>,
    configure: (C.() -> Unit)?,
    source: PluginSource,
): DuskPluginEntry {
    val config = plugin.createConfig()
    configure?.invoke(config)
    return DuskPluginEntry(plugin, config, source, plugin.stage) { context ->
        plugin.install(context, config)
    }
}

/**
 * 冻结后的初始化配置。
 *
 * 条目顺序满足全局依赖和阶段约束；构造后各字段与列表均为只读快照，可跨线程读取。
 * 运行时先校验当前进程的安装清单，再按阶段顺序执行。
 */
@AnyThread
class DuskConfiguration private constructor(
    /** 是否默认安装全部内置插件。 */
    val autoInstallDefaults: Boolean,
    internal val entries: List<DuskPluginEntry>,
    internal val disabledIds: List<String>,
) {
    /** 返回按拓扑顺序排列的插件标识。 */
    fun pluginIds(): List<String> = entries.map { it.plugin.id }

    /** 返回指定插件的注册来源，不存在时返回空值。 */
    fun sourceOf(pluginId: String): PluginSource? = entries.firstOrNull { it.plugin.id == pluginId }?.source

    /** 返回指定插件的初始化阶段，不存在时返回空值。 */
    fun stageOf(pluginId: String): InitStage? = entries.firstOrNull { it.plugin.id == pluginId }?.stage

    /**
     * 构建器：收集宿主 DSL 调用，在 [build] 中一次性完成校验与合并。
     *
     * 构建器不是线程安全对象，只能在单一线程串行修改；[build] 返回独立的不可变快照，
     * 构建后继续修改构建器不会影响已返回的配置。
     */
    class Builder {
        /**
         * 是否默认安装全部内置插件，设为 `false` 时进入完全手动模式。
         *
         * 手动模式下默认插件槽不入列，但 [replace] 仍按目标标识安装替代实现；
         * [disable] 没有可禁用的默认条目，不会写入禁用快照。
         */
        var autoInstallDefaults: Boolean = true

        private val operations = mutableListOf<Operation>()
        private var validator = Validator(initializing = false)

        /** 初始化期间只保留资源键和诊断参数，宿主留存的构建器随后恢复独立解析。 */
        internal fun buildForInitialization(block: Builder.() -> Unit): DuskConfiguration {
            val previous = validator
            validator = Validator(initializing = true)
            return try {
                apply(block).build()
            } finally {
                validator = previous
            }
        }

        /** 注册或覆盖一个插件；与内置插件同 id 时宿主配置完全覆盖默认配置。 */
        fun <C : Any> install(plugin: DuskPlugin<C>, configure: C.() -> Unit = {}) {
            operations += Operation.Install(plugin, configure)
        }

        /** 用自定义实现整件接管内置插件，要求两者 id 一致。 */
        fun <C : Any> replace(
            target: DuskPlugin<*>,
            replacement: DuskPlugin<C>,
            configure: C.() -> Unit = {},
        ) {
            replace(target.id, replacement, configure)
        }

        /** 按标识整件接管内置插件，要求替代实现沿用同一个 id。 */
        fun <C : Any> replace(
            targetId: String,
            replacement: DuskPlugin<C>,
            configure: C.() -> Unit = {},
        ) {
            require(replacement.id == targetId) {
                validator.message(
                    "dusk_error_plugin_replace_id_mismatch",
                    targetId,
                    replacement.id,
                )
            }
            operations += Operation.Replace(targetId, replacement, configure)
        }

        /** 摘除一个不需要的内置插件。 */
        fun disable(plugin: DuskPlugin<*>) {
            disable(plugin.id)
        }

        /** 按标识摘除一个不需要的内置插件。 */
        fun disable(pluginId: String) {
            require(pluginId.isNotBlank()) {
                validator.message("dusk_error_plugin_disable_id_required")
            }
            operations += Operation.Disable(pluginId)
        }

        /**
         * 冻结配置。
         *
         * @throws IllegalArgumentException 宿主自身重复安装、安装与禁用冲突、依赖缺失或存在环依赖时抛出。
         */
        fun build(): DuskConfiguration = validator.freeze(autoInstallDefaults, operations)
    }

    private sealed interface Operation {
        class Install<C : Any>(val plugin: DuskPlugin<C>, val configure: C.() -> Unit) : Operation {
            fun toEntry(source: PluginSource): DuskPluginEntry = createPluginEntry(plugin, configure, source)
        }
        class Replace<C : Any>(
            val targetId: String,
            val plugin: DuskPlugin<C>,
            val configure: C.() -> Unit,
        ) : Operation {
            fun toEntry(source: PluginSource): DuskPluginEntry = createPluginEntry(plugin, configure, source)
        }
        class Disable(val pluginId: String) : Operation
    }

    private class Validator(private val initializing: Boolean) {
        fun message(key: String, vararg args: Any?): String = if (initializing) {
            DuskErrorText.fallbackMessage(DuskErrorKey(key), args)
        } else {
            DuskErrorText.resolveKey(key, *args)
        }

        fun freeze(
            autoInstallDefaults: Boolean,
            operations: List<Operation>,
        ): DuskConfiguration = validate(operations).let { plan ->
            val merged = merge(autoInstallDefaults, plan)
            val ordered = topologicalOrder(merged)
            DuskConfiguration(
                autoInstallDefaults = autoInstallDefaults,
                entries = ordered.toList(),
                disabledIds = if (autoInstallDefaults) plan.disabledIds.toList() else emptyList(),
            )
        }

        /** 宿主 DSL 自身冲突校验结果。 */
        class HostPlan(
            val installs: LinkedHashMap<String, Operation.Install<*>>,
            val replaces: LinkedHashMap<String, Operation.Replace<*>>,
            val disabledIds: LinkedHashSet<String>,
        )

        fun validate(operations: List<Operation>): HostPlan {
            val installs = LinkedHashMap<String, Operation.Install<*>>()
            val replaces = LinkedHashMap<String, Operation.Replace<*>>()
            val disabled = LinkedHashSet<String>()
            operations.forEach { operation ->
                when (operation) {
                    is Operation.Install<*> -> {
                        val id = operation.plugin.id
                        require(id.isNotBlank()) {
                            message(
                                "dusk_error_plugin_install_id_required",
                                operation.plugin.javaClass.name,
                            )
                        }
                        require(!installs.containsKey(id)) {
                            message("dusk_error_plugin_duplicate_install", id)
                        }
                        require(!replaces.containsKey(id)) {
                            message("dusk_error_plugin_install_replace_conflict", id)
                        }
                        require(!disabled.contains(id)) {
                            message("dusk_error_plugin_install_disable_conflict", id)
                        }
                        installs[id] = operation
                    }

                    is Operation.Replace<*> -> {
                        require(!replaces.containsKey(operation.targetId)) {
                            message(
                                "dusk_error_plugin_duplicate_replace",
                                operation.targetId,
                            )
                        }
                        require(!installs.containsKey(operation.targetId)) {
                            message(
                                "dusk_error_plugin_install_replace_conflict",
                                operation.targetId,
                            )
                        }
                        require(!disabled.contains(operation.targetId)) {
                            message(
                                "dusk_error_plugin_replace_disable_conflict",
                                operation.targetId,
                            )
                        }
                        replaces[operation.targetId] = operation
                    }

                    is Operation.Disable -> {
                        require(!installs.containsKey(operation.pluginId)) {
                            message(
                                "dusk_error_plugin_install_disable_conflict",
                                operation.pluginId,
                            )
                        }
                        require(!replaces.containsKey(operation.pluginId)) {
                            message(
                                "dusk_error_plugin_replace_disable_conflict",
                                operation.pluginId,
                            )
                        }
                        disabled += operation.pluginId
                    }
                }
            }
            val defaultIds = DuskDefaultPlugins.plugins.map { it.id }.toSet()
            replaces.keys.forEach { targetId ->
                require(targetId in defaultIds) {
                    message("dusk_error_plugin_replace_not_default", targetId)
                }
            }
            return HostPlan(installs, replaces, disabled)
        }

        fun merge(autoInstallDefaults: Boolean, plan: HostPlan): List<DuskPluginEntry> {
            val merged = mutableListOf<DuskPluginEntry>()
            val consumedInstalls = mutableSetOf<String>()
            val consumedReplaces = mutableSetOf<String>()
            val defaults = if (autoInstallDefaults) DuskDefaultPlugins.plugins else emptyList()
            defaults.forEach { plugin ->
                val id = plugin.id
                when {
                    plan.disabledIds.contains(id) -> Unit
                    plan.replaces.containsKey(id) -> {
                        val operation = plan.replaces.getValue(id)
                        consumedReplaces += id
                        merged += operation.toEntry(PluginSource.HOST_OVERRIDE)
                    }

                    plan.installs.containsKey(id) -> {
                        val operation = plan.installs.getValue(id)
                        merged += operation.toEntry(PluginSource.HOST_OVERRIDE)
                        consumedInstalls += id
                    }

                    else -> merged += createPluginEntry(plugin, null, PluginSource.DEFAULT)
                }
            }
            // 手动模式没有默认槽可消费 replace，替代实现仍需按目标标识独立安装，避免静默丢失。
            plan.replaces.forEach { (id, operation) ->
                if (!consumedReplaces.contains(id)) {
                    merged += operation.toEntry(PluginSource.HOST_OVERRIDE)
                }
            }
            plan.installs.forEach { (id, operation) ->
                if (!consumedInstalls.contains(id)) {
                    merged += operation.toEntry(PluginSource.HOST_CUSTOM)
                }
            }
            return merged
        }

        fun topologicalOrder(entries: List<DuskPluginEntry>): List<DuskPluginEntry> {
            val byId = entries.associateBy { it.plugin.id }
            entries.forEach { entry ->
                entry.plugin.dependencies.forEach { dependency ->
                    require(dependency != entry.plugin.id) {
                        message("dusk_error_plugin_self_dependency", entry.plugin.id)
                    }
                    val target = byId[dependency] ?: throw IllegalArgumentException(
                        message(
                            "dusk_error_plugin_dependency_unregistered",
                            entry.plugin.id,
                            dependency,
                        ),
                    )
                    require(!(entry.stage == InitStage.STARTUP && target.stage == InitStage.DEFERRED)) {
                        message(
                            "dusk_error_plugin_startup_depends_on_deferred",
                            entry.plugin.id,
                            dependency,
                        )
                    }
                }
            }
            val indegree = LinkedHashMap<String, Int>()
            val dependents = LinkedHashMap<String, MutableList<String>>()
            entries.forEach { indegree[it.plugin.id] = 0 }
            entries.forEach { entry ->
                entry.plugin.dependencies.forEach { dependency ->
                    indegree[entry.plugin.id] = indegree.getValue(entry.plugin.id) + 1
                    dependents.getOrPut(dependency) { mutableListOf() } += entry.plugin.id
                }
            }
            val queue = ArrayDeque(entries.map { it.plugin.id }.filter { indegree.getValue(it) == 0 })
            val ordered = mutableListOf<DuskPluginEntry>()
            while (queue.isNotEmpty()) {
                val id = queue.removeFirst()
                ordered += byId.getValue(id)
                dependents[id]?.forEach { next ->
                    val remaining = indegree.getValue(next) - 1
                    indegree[next] = remaining
                    if (remaining == 0) queue.addLast(next)
                }
            }
            if (ordered.size != entries.size) {
                val remaining = entries.map { it.plugin.id }.filter { (indegree[it] ?: 0) > 0 }
                throw IllegalArgumentException(
                    message(
                        "dusk_error_plugin_dependency_cycle",
                        describeCycle(remaining, byId),
                    ),
                )
            }
            return ordered
        }

        fun describeCycle(remaining: List<String>, byId: Map<String, DuskPluginEntry>): String {
            val start = remaining.firstOrNull() ?: return ""
            val path = mutableListOf<String>()
            val visited = mutableMapOf<String, Int>()
            var current = start
            while (true) {
                val seenAt = visited[current]
                if (seenAt != null) return (path.subList(seenAt, path.size) + current).joinToString(" -> ")
                visited[current] = path.size
                path += current
                current = byId.getValue(current).plugin.dependencies.firstOrNull { it in remaining } ?: return path.joinToString(" -> ")
            }
        }
    }
}
