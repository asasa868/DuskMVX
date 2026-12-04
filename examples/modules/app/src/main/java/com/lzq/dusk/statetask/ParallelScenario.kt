package com.lzq.dusk.statetask

import androidx.lifecycle.MutableLiveData
import com.lzq.dawn.mvvm.IViewModelResultCallBack
import com.lzq.dawn.mvvm.vm.BaseMvvmViewModel

internal data class RegionSnapshot(val data: String? = null, val error: String? = null)

internal data class ParallelSnapshot(
    val left: RegionSnapshot = RegionSnapshot(),
    val right: RegionSnapshot = RegionSnapshot(),
)

/** 区域数据和错误由业务自行保存，总加载状态仍读取旧观察入口。 */
internal class ParallelScenarioViewModel(private val repository: ScenarioRepository = ScenarioRepository()) :
    BaseMvvmViewModel<ScenarioRepository>() {
    val content = MutableLiveData(ParallelSnapshot())

    override fun createModel() = repository

    fun load(failRight: Boolean = false) {
        loadRegion("left", "left")
        loadRegion("right", if (failRight) "right-error" else "right")
    }

    fun cancelLeftAtSource() {
        mModel.cancelRegion("left")
    }

    private fun loadRegion(region: String, requestKey: String) {
        launchCallBackFlow(
            mModel.region(requestKey),
            IViewModelResultCallBack.OnSuccess { update(region, RegionSnapshot(data = it)) },
            IViewModelResultCallBack.OnFailure { update(region, RegionSnapshot(error = it.message)) },
        )
    }

    private fun update(region: String, value: RegionSnapshot) {
        val previous = checkNotNull(content.value)
        content.value = if (region == "left") previous.copy(left = value) else previous.copy(right = value)
    }
}
