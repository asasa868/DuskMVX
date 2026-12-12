/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12
 * @version 2.3.0
 * @description: 相机用例解绑记账测试
 *
 * 两个 DuskCamera 共存时，任意一个停止或释放都只能解绑自己绑定的用例；
 * 共享的假 Provider 模拟 `ProcessCameraProvider` 的绑定集合。
 */
package com.lzq.dusk.camera.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskUseCaseBindingTest {
    @Test
    fun releasingOneEngineKeepsAnotherEnginesUseCases() {
        val provider = SharedUseCaseProvider()
        val first = DuskUseCaseBinding<String>(provider::unbind)
        val second = DuskUseCaseBinding<String>(provider::unbind)
        provider.bind(listOf("preview-a", "capture-a"))
        first.record(listOf("preview-a", "capture-a"))
        provider.bind(listOf("preview-b", "capture-b"))
        second.record(listOf("preview-b", "capture-b"))

        first.release()

        assertEquals("只允许摘除自己绑定的用例", setOf("preview-b", "capture-b"), provider.bound)
        assertTrue(first.current().isEmpty())
        assertEquals(listOf("preview-b", "capture-b"), second.current())
    }

    @Test
    fun rebindingUnbindsOnlyPreviousOwnUseCases() {
        val provider = SharedUseCaseProvider()
        val engine = DuskUseCaseBinding<String>(provider::unbind)
        provider.bind(listOf("preview-old"))
        engine.record(listOf("preview-old"))

        engine.release()
        provider.bind(listOf("preview-new"))
        engine.record(listOf("preview-new"))

        assertEquals(setOf("preview-new"), provider.bound)
    }

    @Test
    fun releaseWithoutBindingDoesNotTouchProvider() {
        var unbindCalls = 0
        val binding = DuskUseCaseBinding<String> { unbindCalls++ }

        binding.release()
        binding.release()

        assertEquals(0, unbindCalls)
    }

    /** 共享的假相机 Provider：只提供 bind / unbind。 */
    private class SharedUseCaseProvider {
        val bound: MutableSet<String> = linkedSetOf()

        fun bind(useCases: List<String>) {
            bound += useCases
        }

        fun unbind(useCases: List<String>) {
            bound -= useCases.toSet()
        }
    }
}
