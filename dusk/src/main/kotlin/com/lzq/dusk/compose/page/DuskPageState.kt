/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 15:00
 * @version 2.5.0
 * @description: 统一页面四态
 *
 * 页面骨架只描述「加载 / 空 / 错误 / 内容」四种互斥形态，不携带任何业务文案与导航约定；
 * 文案、重试动作与状态来源全部由宿主注入，框架只负责切换与渲染。
 */
package com.lzq.dusk.compose.page

/** 统一页面四态。 */
sealed interface DuskPageState {
    /** 正在加载且还没有可展示的数据；首次进入与空列表刷新期间都属于该态。 */
    data object Loading : DuskPageState

    /** 加载完成但没有任何数据。 */
    data object Empty : DuskPageState

    /**
     * 加载失败。
     *
     * @param message 展示文案，为空时由宿主自行决定，组件不内置业务文案。
     * @param retry 重试动作，为空时不渲染重试入口。
     */
    data class Error(val message: String? = null, val retry: (() -> Unit)? = null) : DuskPageState

    /** 已有数据可展示。 */
    data object Content : DuskPageState
}
