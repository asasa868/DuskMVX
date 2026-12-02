package com.example.duskmvx.catalog.architecture

import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.base.state.ViewStateException
import com.lzq.dawn.base.state.doOnEmpty
import com.lzq.dawn.base.state.doOnError
import com.lzq.dawn.base.state.doOnLoading
import com.lzq.dawn.base.state.doOnResult
import com.lzq.dawn.base.state.doOnSuccess
import org.junit.Assert.*
import org.junit.Test

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T11:32:00+08:00
 * @version 0.0.32
 * @description 验证状态分发、错误数据、合成方法和异常因果链。
 */
class StateCatalogTest {
    @Test
    fun eachStateInvokesOnlyItsMatchingCallbackAndReturnsItself() {
        val states = listOf(BaseViewState.Default, BaseViewState.Loading, BaseViewState.Success,
            BaseViewState.Empty, BaseViewState.Result, BaseViewState.Error(401, "拒绝"))
        val received = mutableListOf<String>()

        states.forEach { state ->
            val returned = state.doOnLoading { received += "加载" }
                .doOnSuccess { received += "成功" }
                .doOnEmpty { received += "空" }
                .doOnResult { received += "结果" }
                .doOnError { code, message -> received += "$code:$message" }
            assertSame(state, returned)
        }

        assertEquals(listOf("加载", "成功", "空", "结果", "401:拒绝"), received)
    }

    @Test
    fun errorConstructionCopyDestructuringAndEqualityKeepTheirValues() {
        val default = BaseViewState.Error()
        val original = BaseViewState.Error(403, "无权限")
        val copied = original.copy(msg = "重试")
        val (code, message) = copied

        assertEquals(-1, BaseViewState.Error.DEFAULT)
        assertEquals(-2, BaseViewState.Error.VIEW_STATE)
        assertEquals(BaseViewState.Error.DEFAULT, default.code)
        assertNull(default.msg)
        assertEquals(403, code)
        assertEquals("重试", message)
        assertEquals("重试", copied.msg)
        assertEquals(BaseViewState.Error(403, "重试"), copied)
        assertEquals(BaseViewState.Error(403, "重试").hashCode(), copied.hashCode())
        assertNotEquals(original, copied)
        assertEquals("Error(code=403, msg=重试)", copied.toString())
    }

    @Test
    fun payloadBelongsToTheMutableStateAndMustBeReadDuringConsumption() {
        val state = BaseViewState.Error(400, "参数")
        state.data = listOf(7, 8)

        assertEquals(listOf(7, 8), state.data)
        state.data = null
        assertNull(state.data)
    }

    @Test
    fun viewStateExceptionPreservesNullableMessageAndCause() {
        val cause = IllegalArgumentException("原始原因")
        val exception = ViewStateException("业务错误", cause)

        assertEquals("业务错误", exception.message)
        assertSame(cause, exception.cause)
        assertNull(ViewStateException(null).message)
        assertNull(ViewStateException("独立错误").cause)
    }
}
