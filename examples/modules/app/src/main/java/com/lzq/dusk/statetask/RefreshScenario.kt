package com.lzq.dusk.statetask

import androidx.lifecycle.MutableLiveData
import com.lzq.dawn.mvvm.IViewModelResultCallBack
import com.lzq.dawn.mvvm.vm.BaseMvvmViewModel

/** 重复点击直接进入旧回调式流入口，作为迁移前的请求计数对照。 */
internal class RefreshScenarioViewModel(private val repository: ScenarioRepository = ScenarioRepository()) :
    BaseMvvmViewModel<ScenarioRepository>() {
    val content = MutableLiveData<String>()

    override fun createModel() = repository

    fun refresh() {
        launchCallBackFlow(mModel.refresh(), IViewModelResultCallBack.OnSuccess {
            content.value = it
        })
    }
}
