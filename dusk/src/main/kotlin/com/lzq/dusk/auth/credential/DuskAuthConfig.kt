/**
 * @projectName com.lzq.dusk.auth
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:20
 * @version 2.2.0
 * @description: 认证插件配置与冻结选项
 *
 * 宿主可微调的只有偏好开关、允许的认证方式与弹窗文案；安装时冻结为不可变选项，
 * 之后修改配置对象不会再影响已安装的运行时。
 */
package com.lzq.dusk.auth.credential

import androidx.biometric.BiometricManager
import com.lzq.dusk.core.i18n.DuskErrorText

/** 生物识别允许的认证方式。 */
enum class DuskAuthenticator {
    /** 强生物识别（Class 3）。 */
    BIOMETRIC_STRONG,

    /** 弱生物识别（Class 2）。 */
    BIOMETRIC_WEAK,

    /** 设备凭据（PIN/图案/密码）。 */
    DEVICE_CREDENTIAL,
}

/** `dusk.auth` 插件配置。 */
class DuskAuthConfig {
    /** 是否优先使用立即可用的凭据，默认关闭交给系统选择器。 */
    var preferImmediatelyAvailableCredentials: Boolean = false

    /** 允许的生物识别方式，默认弱生物识别以覆盖最广机型。 */
    var allowedAuthenticators: Set<DuskAuthenticator> = setOf(DuskAuthenticator.BIOMETRIC_WEAK)

    private var explicitBiometricTitle: String? = null
    private var explicitBiometricNegativeText: String? = null

    /** 生物识别弹窗标题；未显式设置时按当前语言解析默认文案。 */
    var biometricTitle: String
        get() = explicitBiometricTitle
            ?: DuskErrorText.resolveKey("dusk_text_auth_authentication")
        set(value) {
            explicitBiometricTitle = value
        }

    /** 生物识别弹窗取消按钮文案；未显式设置时按当前语言解析默认文案。 */
    var biometricNegativeText: String
        get() = explicitBiometricNegativeText
            ?: DuskErrorText.resolveKey("dusk_text_action_cancel")
        set(value) {
            explicitBiometricNegativeText = value
        }

    /** 冻结为不可变选项。 */
    internal fun snapshot(): DuskAuthOptions = DuskAuthOptions(
        preferImmediatelyAvailableCredentials = preferImmediatelyAvailableCredentials,
        authenticatorMask = allowedAuthenticators.toAuthenticatorMask(),
        allowDeviceCredential = DuskAuthenticator.DEVICE_CREDENTIAL in allowedAuthenticators,
        biometricTitle = explicitBiometricTitle,
        biometricNegativeText = explicitBiometricNegativeText,
    )
}

/** 安装期冻结的认证选项。 */
internal class DuskAuthOptions(
    val preferImmediatelyAvailableCredentials: Boolean,
    val authenticatorMask: Int,
    val allowDeviceCredential: Boolean,
    biometricTitle: String? = null,
    biometricNegativeText: String? = null,
) {
    private val explicitBiometricTitle = biometricTitle
    private val explicitBiometricNegativeText = biometricNegativeText

    /** 优先使用宿主显式文案，否则在每次读取时按当前语言解析默认标题。 */
    val biometricTitle: String
        get() = explicitBiometricTitle ?: DuskErrorText.resolveKey("dusk_text_auth_authentication")

    /** 优先使用宿主显式文案，否则在每次读取时按当前语言解析默认取消文案。 */
    val biometricNegativeText: String
        get() = explicitBiometricNegativeText ?: DuskErrorText.resolveKey("dusk_text_action_cancel")
}

/** 把公开枚举映射为 AndroidX 的认证位掩码；空集合回退到弱生物识别。 */
internal fun Set<DuskAuthenticator>.toAuthenticatorMask(): Int {
    if (isEmpty()) return BiometricManager.Authenticators.BIOMETRIC_WEAK
    return fold(0) { mask, authenticator ->
        mask or when (authenticator) {
            DuskAuthenticator.BIOMETRIC_STRONG -> BiometricManager.Authenticators.BIOMETRIC_STRONG
            DuskAuthenticator.BIOMETRIC_WEAK -> BiometricManager.Authenticators.BIOMETRIC_WEAK
            DuskAuthenticator.DEVICE_CREDENTIAL -> BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }
    }
}
