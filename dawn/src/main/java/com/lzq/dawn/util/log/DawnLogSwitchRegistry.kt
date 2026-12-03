package com.lzq.dawn.util.log

/**
 * @projectName DuskMVX
 * @description 已准备日志的只读内存视图；单独存放，诊断读取不加载 LogUtils 或 Config。
 */
internal object DawnLogSwitchRegistry {
    @Volatile private var reader: (() -> Boolean)? = null
    fun publish(reader: () -> Boolean) { this.reader = reader }
    fun currentValue(): Boolean? = reader?.invoke()
}
