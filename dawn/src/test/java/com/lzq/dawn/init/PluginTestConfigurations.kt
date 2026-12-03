package com.lzq.dawn.init

import com.lzq.dawn.*

/** 明确安装日志的测试配置，不能与核心-only 的默认配置混同。 */
internal fun cfg(debugEnabled: Boolean = false, logEnabled: Boolean = false): DawnConfiguration =
    DawnConfiguration.Builder().install(Core) { debug = debugEnabled }
        .install(Logging) { enabled = logEnabled }.build()

internal fun coreOnly(debug: Boolean = false): DawnConfiguration =
    DawnConfiguration.Builder().install(Core) { this.debug = debug }.build()
