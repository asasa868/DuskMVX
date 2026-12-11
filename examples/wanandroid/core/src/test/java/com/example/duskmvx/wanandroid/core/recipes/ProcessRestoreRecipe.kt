/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 进程死亡恢复配方
 *
 * 页面状态用编译期序列化写入 `SavedStateHandle`，重建后由同一个模型直接恢复。
 */
package com.example.duskmvx.wanandroid.core.recipes

import androidx.lifecycle.SavedStateHandle
import com.lzq.dusk.core.state.DuskViewModel
import kotlinx.serialization.Serializable

// region snippet:recipe.process-restore
/** 需要跨进程死亡保留的最小状态。 */
@Serializable
data class EditorState(val draft: String = "", val page: Int = 0)

/** 每次编辑后写快照；超过框架字节上限时 `saveState` 返回 false，界面可提示草稿过长。 */
class EditorModel(handle: SavedStateHandle) : DuskViewModel<EditorState, String>(
    initialState = EditorState(),
    savedStateHandle = handle,
    stateSerializer = EditorState.serializer(),
) {
    /** 更新草稿并立即落盘。 */
    fun edit(text: String): Boolean {
        updateState { it.copy(draft = text) }
        return saveState()
    }
}
// endregion
