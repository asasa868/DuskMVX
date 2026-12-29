/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 18:45
 * @version 2.0.0
 * @description: 插件声明、安装上下文与显式安装契约
 *
 * 插件是框架唯一的装配扩展点：引擎负责双槽合并、依赖排序与事务回滚，
 * 插件自身只描述标识、阶段、依赖、进程策略与安装动作，不做任何自动发现。
 */
package com.lzq.dusk.core.plugin

import android.app.Application
import androidx.annotation.AnyThread
import com.lzq.dusk.core.di.DuskContainer

/**
 * 声明配置类型、前置依赖与安装入口；此接口不执行自动发现。
 *
 * @param C 该插件独占的配置类型，由 [createConfig] 创建并交给宿主微调。
 */
@AnyThread
interface DuskPlugin<C : Any> {
    /** 返回宿主范围内唯一且稳定的插件标识。 */
    val id: String

    /** 默认在启动阶段安装，隐私敏感插件应显式选择延迟阶段。 */
    val stage: InitStage get() = InitStage.STARTUP

    /** 返回必须在当前进程先完成安装的插件标识。依赖被进程策略跳过时，当前进程初始化失败。 */
    val dependencies: Set<String> get() = emptySet()

    /**
     * 声明该插件自己的进程策略。
     *
     * 返回 `null` 表示继承 `Core` 插件的进程策略，这是绝大多数插件应保持的默认行为。
     */
    val processPolicy: ProcessPolicy? get() = null

    /** 创建该插件独占的默认配置。 */
    fun createConfig(): C

    /** 使用已确定的配置安装插件，失败时向调用方抛出异常。 */
    fun install(context: DuskPluginContext, config: C)
}

/**
 * 提供安装期的只读上下文。
 *
 * 插件只能通过该上下文接触宿主与容器，禁止从核心契约反向耦合上层能力包。
 */
@AnyThread
interface DuskPluginContext {
    /** 当前安装动作所属的宿主应用实例。 */
    val application: Application

    /** 当前初始化流程使用的运行时容器，插件可在此登记调度器、时钟等基础设施。 */
    val container: DuskContainer

    /** 当前安装动作的注册来源。 */
    val source: PluginSource

    /** 当前进程是否为主进程，供插件在 [ProcessPolicy.ALL] 下做差异化装配。 */
    val isMainProcess: Boolean

    /**
     * 登记一条回滚动作。
     *
     * 动作按登记顺序的逆序执行；单条回滚抛出的异常会被收集为 suppressed，
     * 不会阻断其余回滚动作。
     */
    fun onRollback(action: () -> Unit)
}
