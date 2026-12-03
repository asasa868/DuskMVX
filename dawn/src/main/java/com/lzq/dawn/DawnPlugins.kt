package com.lzq.dawn

/** 限制嵌套配置只能隐式访问最近的配置接收者。 */
@DslMarker
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
annotation class DawnDsl

/** 已支持的有限插件键；不是可由调用方任意扩展的注册表。 */
enum class DawnPluginKey { CORE, LOGGING }

/** 核心插件始终存在，显式安装用于配置调试标志。 */
object Core { internal val key = DawnPluginKey.CORE }

/** 可选日志插件；引用标记本身不加载 LogUtils 或读取路径。 */
object Logging { internal val key = DawnPluginKey.LOGGING }

/** 核心的不可变配置；不从调试标志推导日志策略。 */
data class CoreConfiguration(val debug: Boolean = false) {
    @DawnDsl
    class Builder {
        var debug: Boolean = false
        internal fun freeze(): CoreConfiguration = CoreConfiguration(debug)
    }
}

/** 日志的不可变配置；只有安装插件时才应用到实际总开关。 */
data class LoggingConfiguration(val enabled: Boolean = false) {
    @DawnDsl
    class Builder {
        var enabled: Boolean = false
        internal fun freeze(): LoggingConfiguration = LoggingConfiguration(enabled)
    }
}
