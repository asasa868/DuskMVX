/**
 * @projectName com.lzq.dusk.debug.observe
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 14:00
 * @version 2.11.0
 * @description 运行观测契约缺口回归
 *
 * 通过反射先验证新入口及内部模型存在，避免缺失符号阻止红灯测试执行。
 */
package com.lzq.dusk.debug.observe

import com.lzq.dusk.debug.DuskDebug
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeContractGapTest {
    @Test fun panelHasExplicitComposableEntry() {
        val facade = Class.forName("com.lzq.dusk.debug.panel.DuskRuntimePanelKt")
        assertTrue(facade.declaredMethods.any { it.name == "DuskRuntimePanel" })
    }

    @Test fun snapshotHasMonotonicTimestamp() {
        val snapshot = Class.forName("com.lzq.dusk.debug.observe.RuntimeSnapshot")
        assertTrue(snapshot.declaredMethods.any { it.name == "getAsOfElapsedMillis" })
    }

    @Test fun statesDistinguishMissingFromZero() {
        val states = requireNotNull(Class.forName("com.lzq.dusk.debug.observe.LoadState").enumConstants)
            .map { it.toString() }
            .toSet()
        assertTrue(states.containsAll(setOf("AVAILABLE", "DISABLED", "NOT_INSTALLED",
            "NOT_INITIALIZED", "NOT_PROVIDED", "UNSUPPORTED", "LOADING", "ERROR", "PARTIAL")))
    }

    @Test fun roomOrderRegistrationHasFrozenSignature() {
        assertTrue(DuskDebug::class.java.methods.any { it.name == "registerRoomPreviewOrder" &&
            it.parameterTypes.toList() == listOf(String::class.java, String::class.java, String::class.java) })
    }
}
