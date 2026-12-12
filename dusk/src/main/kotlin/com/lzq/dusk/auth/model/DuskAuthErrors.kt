/**
 * @projectName com.lzq.dusk.auth
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:20
 * @version 2.2.0
 * @description: 系统异常到公开结果的错误映射
 *
 * 映射刻意基于异常类名而不是 `is` 判断：一来公开契约不必依赖 AndroidX 的异常层级，
 * 二来异常类一旦改名也不会静默变成 UNKNOWN，单元测试可以直接构造同名的假异常覆盖全部规则。
 */
package com.lzq.dusk.auth.model

import com.lzq.dusk.auth.biometric.DuskBiometricAvailability
import com.lzq.dusk.auth.biometric.DuskBiometricResult

/** 生物识别错误码，数值与平台 `BiometricPrompt.BIOMETRIC_ERROR_*` 保持一致。 */
internal object DuskBiometricCodes {
    const val HW_UNAVAILABLE = 1
    const val CANCELED = 5
    const val LOCKOUT = 7
    const val LOCKOUT_PERMANENT = 9
    const val USER_CANCELED = 10
    const val NO_BIOMETRICS = 11
    const val HW_NOT_PRESENT = 12
    const val NEGATIVE_BUTTON = 13
    const val NO_DEVICE_CREDENTIAL = 14
    const val SECURITY_UPDATE_REQUIRED = 15
}

/** 把 Credential Manager 抛出的异常归类为公开结果。 */
internal fun Throwable.toAuthResult(): DuskAuthResult {
    val name = this::class.java.simpleName
    return when {
        name.contains("Cancellation") || name.contains("Canceled") -> DuskAuthResult.Canceled
        name.contains("NoCredential") -> DuskAuthResult.NoCredential
        name.contains("Unsupported") ||
            name.contains("ProviderConfiguration") ||
            name.contains("NoProvider") -> DuskAuthResult.Unavailable
        name.contains("Interrupted") -> DuskAuthResult.Failed(DuskAuthError.INTERRUPTED, this)
        name.contains("SecurityUpdate") -> DuskAuthResult.Failed(DuskAuthError.SECURITY_UPDATE_REQUIRED, this)
        else -> DuskAuthResult.Failed(DuskAuthError.UNKNOWN, this)
    }
}

/** 把生物识别的错误码归类为公开结果。 */
internal fun Int.toBiometricResult(): DuskBiometricResult = when (this) {
    DuskBiometricCodes.USER_CANCELED,
    DuskBiometricCodes.NEGATIVE_BUTTON,
    DuskBiometricCodes.CANCELED,
    -> DuskBiometricResult.Canceled
    DuskBiometricCodes.LOCKOUT,
    DuskBiometricCodes.LOCKOUT_PERMANENT,
    -> DuskBiometricResult.Lockout
    DuskBiometricCodes.HW_UNAVAILABLE,
    DuskBiometricCodes.HW_NOT_PRESENT,
    DuskBiometricCodes.NO_BIOMETRICS,
    DuskBiometricCodes.NO_DEVICE_CREDENTIAL,
    -> DuskBiometricResult.Unavailable
    DuskBiometricCodes.SECURITY_UPDATE_REQUIRED ->
        DuskBiometricResult.Failed(DuskAuthError.SECURITY_UPDATE_REQUIRED, null)
    else -> DuskBiometricResult.Failed(DuskAuthError.UNKNOWN, null)
}

/** 把 AndroidX 的可用性状态码归类为公开枚举，未知取值统一落到 [DuskBiometricAvailability.UNKNOWN]。 */
internal fun Int.toBiometricAvailability(): DuskBiometricAvailability = when (this) {
    0 -> DuskBiometricAvailability.AVAILABLE
    11 -> DuskBiometricAvailability.NONE_ENROLLED
    12 -> DuskBiometricAvailability.NO_HARDWARE
    1 -> DuskBiometricAvailability.HARDWARE_UNAVAILABLE
    15 -> DuskBiometricAvailability.SECURITY_UPDATE_REQUIRED
    -2 -> DuskBiometricAvailability.UNSUPPORTED
    else -> DuskBiometricAvailability.UNKNOWN
}
