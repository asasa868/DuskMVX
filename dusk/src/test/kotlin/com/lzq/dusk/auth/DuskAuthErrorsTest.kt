/**
 * @projectName com.lzq.dusk.auth
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:35
 * @version 2.2.0
 * @description: 错误映射单元测试
 *
 * 覆盖用户取消、无凭据、无提供方、中断、系统安全更新、未知与生物识别锁定等全部分支。
 */
package com.lzq.dusk.auth

import com.lzq.dusk.auth.biometric.DuskBiometricAvailability
import com.lzq.dusk.auth.biometric.DuskBiometricResult
import com.lzq.dusk.auth.credential.DuskAuthenticator
import com.lzq.dusk.auth.credential.toAuthenticatorMask
import com.lzq.dusk.auth.model.DuskAuthError
import com.lzq.dusk.auth.model.DuskAuthResult
import com.lzq.dusk.auth.model.DuskBiometricCodes
import com.lzq.dusk.auth.model.toAuthResult
import com.lzq.dusk.auth.model.toBiometricAvailability
import com.lzq.dusk.auth.model.toBiometricResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskAuthErrorsTest {
    private class GetCredentialCancellationException : Exception()
    private class CreateCredentialCancellationException : Exception()
    private class NoCredentialException : Exception()
    private class GetCredentialUnsupportedException : Exception()
    private class GetCredentialProviderConfigurationException : Exception()
    private class InterruptedException : Exception()
    private class SecurityUpdateRequiredException : Exception()
    private class UnexpectedException : Exception()

    @Test
    fun credentialCancellationMapsToCanceled() {
        assertEquals(DuskAuthResult.Canceled, GetCredentialCancellationException().toAuthResult())
        assertEquals(DuskAuthResult.Canceled, CreateCredentialCancellationException().toAuthResult())
    }

    @Test
    fun noCredentialMapsToNoCredential() {
        assertEquals(DuskAuthResult.NoCredential, NoCredentialException().toAuthResult())
    }

    @Test
    fun missingProviderMapsToUnavailable() {
        assertEquals(DuskAuthResult.Unavailable, GetCredentialUnsupportedException().toAuthResult())
        assertEquals(DuskAuthResult.Unavailable, GetCredentialProviderConfigurationException().toAuthResult())
    }

    @Test
    fun interruptedAndSecurityUpdateKeepTheirReason() {
        val interrupted = InterruptedException().toAuthResult()
        assertTrue(interrupted is DuskAuthResult.Failed)
        assertEquals(DuskAuthError.INTERRUPTED, (interrupted as DuskAuthResult.Failed).reason)

        val security = SecurityUpdateRequiredException().toAuthResult()
        assertTrue(security is DuskAuthResult.Failed)
        assertEquals(DuskAuthError.SECURITY_UPDATE_REQUIRED, (security as DuskAuthResult.Failed).reason)
    }

    @Test
    fun unknownExceptionMapsToUnknownWithCause() {
        val error = UnexpectedException()

        val result = error.toAuthResult()

        assertTrue(result is DuskAuthResult.Failed)
        assertEquals(DuskAuthError.UNKNOWN, (result as DuskAuthResult.Failed).reason)
        assertEquals(error, result.cause)
    }

    @Test
    fun biometricErrorCodesMapToPublicResults() {
        assertEquals(DuskBiometricResult.Canceled, DuskBiometricCodes.USER_CANCELED.toBiometricResult())
        assertEquals(DuskBiometricResult.Canceled, DuskBiometricCodes.NEGATIVE_BUTTON.toBiometricResult())
        assertEquals(DuskBiometricResult.Canceled, DuskBiometricCodes.CANCELED.toBiometricResult())
        assertEquals(DuskBiometricResult.Lockout, DuskBiometricCodes.LOCKOUT.toBiometricResult())
        assertEquals(DuskBiometricResult.Lockout, DuskBiometricCodes.LOCKOUT_PERMANENT.toBiometricResult())
        assertEquals(DuskBiometricResult.Unavailable, DuskBiometricCodes.HW_UNAVAILABLE.toBiometricResult())
        assertEquals(DuskBiometricResult.Unavailable, DuskBiometricCodes.HW_NOT_PRESENT.toBiometricResult())
        assertEquals(DuskBiometricResult.Unavailable, DuskBiometricCodes.NO_BIOMETRICS.toBiometricResult())
        assertEquals(DuskBiometricResult.Unavailable, DuskBiometricCodes.NO_DEVICE_CREDENTIAL.toBiometricResult())
        assertEquals(
            DuskBiometricResult.Failed(DuskAuthError.SECURITY_UPDATE_REQUIRED, null),
            DuskBiometricCodes.SECURITY_UPDATE_REQUIRED.toBiometricResult(),
        )
        val unknown = 99.toBiometricResult()
        assertTrue(unknown is DuskBiometricResult.Failed)
        assertEquals(DuskAuthError.UNKNOWN, (unknown as DuskBiometricResult.Failed).error)
    }

    @Test
    fun biometricStatusCodesMapToAvailability() {
        assertEquals(DuskBiometricAvailability.AVAILABLE, 0.toBiometricAvailability())
        assertEquals(DuskBiometricAvailability.HARDWARE_UNAVAILABLE, 1.toBiometricAvailability())
        assertEquals(DuskBiometricAvailability.NONE_ENROLLED, 11.toBiometricAvailability())
        assertEquals(DuskBiometricAvailability.NO_HARDWARE, 12.toBiometricAvailability())
        assertEquals(DuskBiometricAvailability.SECURITY_UPDATE_REQUIRED, 15.toBiometricAvailability())
        assertEquals(DuskBiometricAvailability.UNSUPPORTED, (-2).toBiometricAvailability())
        assertEquals(DuskBiometricAvailability.UNKNOWN, 42.toBiometricAvailability())
    }

    @Test
    fun authenticatorEnumsMapToBitmask() {
        assertEquals(0x00FF, setOf(DuskAuthenticator.BIOMETRIC_WEAK).toAuthenticatorMask())
        assertEquals(0x000F, setOf(DuskAuthenticator.BIOMETRIC_STRONG).toAuthenticatorMask())
        assertEquals(1 shl 15, setOf(DuskAuthenticator.DEVICE_CREDENTIAL).toAuthenticatorMask())
        assertEquals(0x00FF, emptySet<DuskAuthenticator>().toAuthenticatorMask())
        assertEquals(
            0x000F or (1 shl 15),
            setOf(DuskAuthenticator.BIOMETRIC_STRONG, DuskAuthenticator.DEVICE_CREDENTIAL).toAuthenticatorMask(),
        )
    }
}
