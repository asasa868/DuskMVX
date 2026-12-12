/**
 * @projectName com.lzq.dusk.auth
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:35
 * @version 2.2.0
 * @description: 生物识别门面单元测试
 *
 * 验证可用性透传、结果透传与弹窗文案默认值来自冻结配置。
 */
package com.lzq.dusk.auth

import com.lzq.dusk.auth.biometric.DuskBiometric
import com.lzq.dusk.auth.biometric.DuskBiometricAvailability
import com.lzq.dusk.auth.biometric.DuskBiometricPrompt
import com.lzq.dusk.auth.biometric.DuskBiometricResult
import com.lzq.dusk.auth.credential.DuskAuthOptions
import com.lzq.dusk.auth.credential.DuskBiometricGateway
import com.lzq.dusk.auth.model.DuskAuthError
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class DuskBiometricTest {
    private class FakeBiometricGateway : DuskBiometricGateway {
        var availability: DuskBiometricAvailability = DuskBiometricAvailability.AVAILABLE
        var result: DuskBiometricResult = DuskBiometricResult.Canceled
        var lastPrompt: DuskBiometricPrompt? = null

        override fun availability(): DuskBiometricAvailability = availability

        override suspend fun authenticate(prompt: DuskBiometricPrompt): DuskBiometricResult {
            lastPrompt = prompt
            return result
        }
    }

    private val options = DuskAuthOptions(
        preferImmediatelyAvailableCredentials = false,
        authenticatorMask = 0,
        allowDeviceCredential = false,
        biometricTitle = "身份验证",
        biometricNegativeText = "取消",
    )

    @Test
    fun canAuthenticatePassesThroughGatewayState() {
        val gateway = FakeBiometricGateway()
        val biometric = DuskBiometric(gateway, options)

        listOf(
            DuskBiometricAvailability.AVAILABLE,
            DuskBiometricAvailability.NONE_ENROLLED,
            DuskBiometricAvailability.NO_HARDWARE,
            DuskBiometricAvailability.UNSUPPORTED,
        ).forEach { state ->
            gateway.availability = state
            assertEquals(state, biometric.canAuthenticate())
        }
    }

    @Test
    fun authenticatePassesThroughGatewayResult() = runTest {
        val gateway = FakeBiometricGateway()
        val biometric = DuskBiometric(gateway, options)

        listOf(
            DuskBiometricResult.Success(null),
            DuskBiometricResult.Canceled,
            DuskBiometricResult.Lockout,
            DuskBiometricResult.Unavailable,
            DuskBiometricResult.Failed(DuskAuthError.UNKNOWN, null),
        ).forEach { expected ->
            gateway.result = expected
            assertSame(expected, biometric.authenticate())
        }
    }

    @Test
    fun emptyPromptFieldsUseConfiguredTexts() = runTest {
        val gateway = FakeBiometricGateway()
        val biometric = DuskBiometric(gateway, options)

        biometric.authenticate(DuskBiometricPrompt())

        assertEquals("身份验证", gateway.lastPrompt?.title)
        assertEquals("取消", gateway.lastPrompt?.negativeText)
    }

    @Test
    fun explicitPromptFieldsWinOverConfiguredTexts() = runTest {
        val gateway = FakeBiometricGateway()
        val biometric = DuskBiometric(gateway, options)

        biometric.authenticate(DuskBiometricPrompt(title = "解锁阅读", negativeText = "以后再说"))

        assertEquals("解锁阅读", gateway.lastPrompt?.title)
        assertEquals("以后再说", gateway.lastPrompt?.negativeText)
    }
}
