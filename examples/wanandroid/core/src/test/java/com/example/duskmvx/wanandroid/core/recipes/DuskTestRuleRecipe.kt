/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 测试基座规则配方
 *
 * JUnit 4 规则与 JUnit 5 扩展各一份，每条用例独立持有 2.0 运行时，结束后释放。
 */
package com.example.duskmvx.wanandroid.core.recipes

import com.lzq.dusk.testing.harness.DuskTestHarness
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.junit.jupiter.api.extension.AfterEachCallback
import org.junit.jupiter.api.extension.BeforeEachCallback
import org.junit.jupiter.api.extension.ExtensionContext
import java.util.concurrent.ConcurrentHashMap

// region snippet:recipe.junit4-rule
/** JUnit 4：每条用例独立基座，结束后释放容器、网络、存储与浮层记录。 */
class DuskTestRule(val harness: DuskTestHarness = DuskTestHarness()) : TestRule {
    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            try {
                base.evaluate()
            } finally {
                harness.close()
            }
        }
    }
}
// endregion

// region snippet:recipe.junit5-extension
/** JUnit 5：按用例唯一标识持有基座，前置重建、后置释放。 */
class DuskTestExtension : BeforeEachCallback, AfterEachCallback {
    private val harnesses = ConcurrentHashMap<String, DuskTestHarness>()

    override fun beforeEach(context: ExtensionContext) {
        harnesses[context.uniqueId] = DuskTestHarness()
    }

    override fun afterEach(context: ExtensionContext) {
        harnesses.remove(context.uniqueId)?.close()
    }
}
// endregion
