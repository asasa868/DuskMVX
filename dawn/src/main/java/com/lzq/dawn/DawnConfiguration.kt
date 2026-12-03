package com.lzq.dawn

import java.util.Collections
import java.util.EnumSet

/**
 * @projectName DuskMVX
 * @description 已校验并冻结的插件配置；核心必需，日志缺席与安装后关闭是不同配置。
 */
class DawnConfiguration private constructor(
    val core: CoreConfiguration,
    val logging: LoggingConfiguration?,
) {
    val pluginKeys: Set<DawnPluginKey> = Collections.unmodifiableSet(
        EnumSet.of(DawnPluginKey.CORE).apply { if (logging != null) add(DawnPluginKey.LOGGING) },
    )

    override fun equals(other: Any?): Boolean = other is DawnConfiguration && core == other.core && logging == other.logging
    override fun hashCode(): Int = 31 * core.hashCode() + (logging?.hashCode() ?: 0)
    override fun toString(): String = "DawnConfiguration(core=$core, logging=$logging, pluginKeys=$pluginKeys)"

    /** 仅收集两种内置插件的值；整个配置成功冻结后才允许安装。 */
    @DawnDsl
    class Builder {
        private var core = CoreConfiguration()
        private var logging: LoggingConfiguration? = null
        private val explicitKeys = EnumSet.noneOf(DawnPluginKey::class.java)
        private var invalid = false

        /** 收集核心配置；同键重复时在执行配置块前拒绝。 */
        fun install(plugin: Core, configure: CoreConfiguration.Builder.() -> Unit = {}): Builder =
            collect(plugin.key) { core = CoreConfiguration.Builder().apply(configure).freeze() }

        /** 收集可选日志配置；不在此处准备日志或写入开关。 */
        fun install(plugin: Logging, configure: LoggingConfiguration.Builder.() -> Unit = {}): Builder =
            collect(plugin.key) { logging = LoggingConfiguration.Builder().apply(configure).freeze() }

        /** 冻结值与插件集合；失效的构建器不能产出部分配置。 */
        fun build(): DawnConfiguration {
            require(!invalid) { "plugin configuration is invalid" }
            return DawnConfiguration(core, logging)
        }

        private fun collect(key: DawnPluginKey, configure: () -> Unit): Builder {
            require(!invalid) { "plugin configuration is invalid" }
            if (!explicitKeys.add(key)) {
                invalid = true
                throw IllegalArgumentException("duplicate plugin: $key")
            }
            try { configure() } catch (failure: Throwable) { invalid = true; throw failure }
            return this
        }
    }
}

/** 初始化结果只含脱敏类别；重入和失败不冒充已应用。 */
enum class DawnInitializationResult {
    APPLIED, ALREADY_APPLIED, CONFIGURATION_CONFLICT, HOST_CONFLICT,
    IN_PROGRESS, INITIALIZATION_FAILED, ROLLBACK_FAILED,
}

/** 有效初始化的来源，不包含宿主身份。 */
enum class DawnInitializationSource { NONE, AUTOMATIC, LEGACY, EXPLICIT }

/** 仅记录绑定时计算的进程角色，不泄露完整进程名。 */
enum class DawnProcessRole { UNKNOWN, MAIN, SECONDARY }

/**
 * @projectName DuskMVX
 * @description 不可变脱敏快照；实际日志值未知时为空，读取不会准备日志或查询进程。
 */
data class DawnInitializationSnapshot(
    val bound: Boolean,
    val source: DawnInitializationSource,
    val committedConfiguration: DawnConfiguration?,
    val debugEnabled: Boolean,
    val currentLogEnabled: Boolean?,
    val lifecycleRegistered: Boolean?,
    val processRole: DawnProcessRole,
    val lastResult: DawnInitializationResult?,
    val initializationInProgress: Boolean,
    val rollbackFailed: Boolean,
)
