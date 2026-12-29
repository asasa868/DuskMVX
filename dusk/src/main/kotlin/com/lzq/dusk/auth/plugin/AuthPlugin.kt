/**
 * @projectName com.lzq.dusk.auth
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:20
 * @version 2.2.0
 * @description: 认证内置插件
 *
 * 默认随 `STARTUP` 阶段懒登记：安装只冻结配置并登记门面，不创建 Credential Manager，
 * 不查询生物识别状态，也不触发任何弹窗或 IO。
 */
package com.lzq.dusk.auth.plugin

import com.lzq.dusk.auth.DuskAuth
import com.lzq.dusk.auth.biometric.DuskBiometric
import com.lzq.dusk.auth.credential.AndroidDuskBiometricGateway
import com.lzq.dusk.auth.credential.AndroidDuskCredentialGateway
import com.lzq.dusk.auth.credential.DuskAuthConfig
import com.lzq.dusk.auth.credential.DuskAuthRuntime
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage

/** 内置认证插件。 */
object AuthPlugin : DuskPlugin<DuskAuthConfig> {
    override val id: String = BuiltInPluginIds.AUTH

    override val stage: InitStage = InitStage.STARTUP

    override val dependencies: Set<String> = setOf(BuiltInPluginIds.CORE)

    override fun createConfig(): DuskAuthConfig = DuskAuthConfig()

    override fun install(context: DuskPluginContext, config: DuskAuthConfig) {
        val options = config.snapshot()
        val container = context.container
        val activityProvider = { container.activityTracker.foregroundActivity }
        val auth = DuskAuth(
            AndroidDuskCredentialGateway(context.application, options, activityProvider),
            options,
        )
        val biometric = DuskBiometric(
            AndroidDuskBiometricGateway(context.application, options, activityProvider),
            options,
        )
        context.onRollback {
            container.di.remove(DuskAuth::class)
            container.di.remove(DuskBiometric::class)
            DuskAuthRuntime.reset()
        }
        DuskAuthRuntime.install(auth, biometric)
        container.di.put(DuskAuth::class, auth)
        container.di.put(DuskBiometric::class, biometric)
    }
}
