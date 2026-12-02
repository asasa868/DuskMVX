package com.example.duskmvx.catalog.architecture

import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.mvi.view.i.BaseMviIntent
import com.lzq.dawn.mvvm.IViewModelResultCallBack
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * @projectName DuskMVXGradualIntegration
 * @author task27
 * @date : Created by task27 on 2026-12-01 00:00:00
 * @version 1.0.0
 * @description: MVI/MVVM 公开接口与基类的直接调用及独立断言
 */
class MviMvvmContractsTest {

    /**
     * BaseMviIntent 的构造器与可变状态属性在直接调用下的固定行为。
     */
    @Test
    fun baseMviIntentExposesMutableViewStateAcrossConstructorAndSetter() {
        val intent = BaseMviIntent(BaseViewState.Loading)
        assertEquals(BaseViewState.Loading, intent.mViewState)

        intent.mViewState = BaseViewState.Success
        assertEquals(BaseViewState.Success, intent.mViewState)

        val fallback = BaseMviIntent()
        assertEquals(BaseViewState.Default, fallback.mViewState)
    }

    /**
     * IViewModelResultCallBack 的成功/失败函数式接口被直接调用时交付固定载荷。
     */
    @Test
    fun resultCallbacksDeliverTheirPayloadDirectly() {
        var success: Any? = null
        val onSuccess = IViewModelResultCallBack.OnSuccess<Int> { success = it }
        onSuccess.onSuccess(7)
        assertEquals(7, success)

        var failure: Any? = null
        val onFailure = IViewModelResultCallBack.OnFailure<String> { failure = it }
        onFailure.onFailure("bad")
        assertEquals("bad", failure)
    }
}
