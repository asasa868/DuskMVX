/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 10:00
 * @version 2.5.0
 * @description: 可选 UI 制品包根入口
 *
 * 包根只保留本 facade：令牌、主题与组件分别落在 token/theme/component 子包，
 * 宿主通过 `DuskUi` 读取制品版本并据此做诊断与兼容判断。
 */
package com.lzq.dusk.ui

import com.lzq.dusk.core.util.DuskVersion

/** 可选 `dusk-ui` 制品的唯一入口，版本与主库保持同一发布线。 */
object DuskUi {
    /** 当前 UI 制品版本，直接取主库版本入口，避免两处硬编码漂移。 */
    const val VERSION: String = DuskVersion.CURRENT
}
