/**
 * @projectName com.lzq.dusk.support
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 23:10
 * @version 2.0.0
 * @description: 测试用插件与上下文替身
 *
 * 只提供测试所需的可控插件实现，不参与生产制品，也不会进入发布 POM。
 */
package com.lzq.dusk.support

import android.app.Application
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage
import com.lzq.dusk.core.plugin.PluginSource
import com.lzq.dusk.core.plugin.ProcessPolicy

/** 测试插件配置。 */
class TestConfig {
    /** 任意标签，用于验证宿主配置确实生效。 */
    var label: String = ""
}

/** 记录安装与回滚顺序的测试插件。 */
class RecordingPlugin(
    override val id: String,
    override val stage: InitStage = InitStage.STARTUP,
    override val dependencies: Set<String> = emptySet(),
    override val processPolicy: ProcessPolicy? = null,
    private val log: MutableList<String>,
    /** 安装失败注入；可在用例中途清空以模拟「修复后重试成功」。 */
    var installFailure: Throwable? = null,
    private val rollbackFailure: Throwable? = null,
) : DuskPlugin<TestConfig> {
    override fun createConfig(): TestConfig = TestConfig()

    override fun install(context: DuskPluginContext, config: TestConfig) {
        log += "install:$id"
        context.onRollback {
            log += "rollback:$id"
            rollbackFailure?.let { throw it }
        }
        installFailure?.let { throw it }
    }
}

/** 手工构造的插件上下文，回滚动作按登记顺序保存在 [rollbacks] 中。 */
class TestPluginContext(
    override val application: Application,
    override val container: DuskContainer,
    override val source: PluginSource = PluginSource.DEFAULT,
    override val isMainProcess: Boolean = true,
) : DuskPluginContext {
    /** 已登记的回滚动作。 */
    val rollbacks: MutableList<() -> Unit> = mutableListOf()

    override fun onRollback(action: () -> Unit) {
        rollbacks += action
    }
}
