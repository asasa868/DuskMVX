/**
 * @projectName com.lzq.dusk.auth
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:20
 * @version 2.2.0
 * @description: 可注入的系统交互网关与能力运行时
 *
 * 网关把 Credential Manager 与 BiometricPrompt 隔离在能力包内部，
 * 单测用假实现替换后即可覆盖成功、取消、无凭据、锁定等全部分支，不需要真机或 Robolectric。
 */
package com.lzq.dusk.auth.credential

import androidx.annotation.AnyThread
import com.lzq.dusk.core.plugin.DuskCapabilityResetRegistry
import com.lzq.dusk.auth.DuskAuth
import com.lzq.dusk.auth.biometric.DuskBiometric
import com.lzq.dusk.auth.biometric.DuskBiometricAvailability
import com.lzq.dusk.auth.biometric.DuskBiometricPrompt
import com.lzq.dusk.auth.biometric.DuskBiometricResult
import com.lzq.dusk.auth.model.DuskAuthResult
import com.lzq.dusk.auth.model.DuskSignInRequest

/** 凭据网关：生产实现走 Credential Manager，单测注入假实现。 */
internal interface DuskCredentialGateway {
    /** 请求一次凭据。 */
    suspend fun getCredential(request: DuskSignInRequest): DuskAuthResult

    /** 清除系统侧的凭据会话状态。 */
    suspend fun clearState()
}

/** 生物识别网关：生产实现走 BiometricPrompt，单测注入假实现。 */
internal interface DuskBiometricGateway {
    /** 查询可用性。 */
    fun availability(): DuskBiometricAvailability

    /** 发起一次认证。 */
    suspend fun authenticate(prompt: DuskBiometricPrompt): DuskBiometricResult
}

/** `dusk.auth` 插件的运行时登记表。 */
@AnyThread
object DuskAuthRuntime {
    private val lock = Any()
    private var authInstance: DuskAuth? = null
    private var biometricInstance: DuskBiometric? = null

    /** 插件是否已完成安装。 */
    val isInstalled: Boolean
        get() = synchronized(lock) { authInstance != null }

    /** 安装后的登录门面；插件未安装时返回恒定不可用的实现，调用不会崩溃。 */
    fun auth(): DuskAuth = synchronized(lock) { authInstance } ?: UNAVAILABLE_AUTH

    /** 安装后的生物识别门面；插件未安装时返回恒定不可用的实现。 */
    fun biometric(): DuskBiometric = synchronized(lock) { biometricInstance } ?: UNAVAILABLE_BIOMETRIC

    /** 登记安装结果，仅供插件调用。 */
    internal fun install(auth: DuskAuth, biometric: DuskBiometric) {
        synchronized(lock) {
            authInstance = auth
            biometricInstance = biometric
            DuskCapabilityResetRegistry.register(this, ::reset)
        }
    }

    /** 清空登记表，供插件回滚与测试隔离使用。 */
    fun reset() {
        synchronized(lock) {
            DuskCapabilityResetRegistry.unregister(this)
            authInstance = null
            biometricInstance = null
        }
    }

    private val UNAVAILABLE_OPTIONS = DuskAuthOptions(
        preferImmediatelyAvailableCredentials = false,
        authenticatorMask = 0,
        allowDeviceCredential = false,
        biometricTitle = null,
        biometricNegativeText = null,
    )

    private val UNAVAILABLE_CREDENTIALS = object : DuskCredentialGateway {
        override suspend fun getCredential(request: DuskSignInRequest): DuskAuthResult = DuskAuthResult.Unavailable
        override suspend fun clearState() = Unit
    }

    private val UNAVAILABLE_BIOMETRIC_GATEWAY = object : DuskBiometricGateway {
        override fun availability(): DuskBiometricAvailability = DuskBiometricAvailability.UNSUPPORTED
        override suspend fun authenticate(prompt: DuskBiometricPrompt): DuskBiometricResult = DuskBiometricResult.Unavailable
    }

    private val UNAVAILABLE_AUTH = DuskAuth(UNAVAILABLE_CREDENTIALS, UNAVAILABLE_OPTIONS)
    private val UNAVAILABLE_BIOMETRIC = DuskBiometric(UNAVAILABLE_BIOMETRIC_GATEWAY, UNAVAILABLE_OPTIONS)
}
