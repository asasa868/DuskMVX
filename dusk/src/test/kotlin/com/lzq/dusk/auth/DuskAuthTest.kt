/**
 * @projectName com.lzq.dusk.auth
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:35
 * @version 2.2.0
 * @description: 登录门面单元测试
 *
 * 用假网关覆盖成功、取消、无凭据、不可用与失败分支，并验证请求默认值来自冻结配置。
 */
package com.lzq.dusk.auth

import com.lzq.dusk.auth.biometric.DuskBiometricAvailability
import com.lzq.dusk.auth.biometric.DuskBiometricResult
import com.lzq.dusk.auth.credential.DuskAuthOptions
import com.lzq.dusk.auth.credential.DuskAuthRuntime
import com.lzq.dusk.auth.credential.DuskCredentialGateway
import com.lzq.dusk.auth.credential.clearDuskCredentialState
import com.lzq.dusk.auth.model.DuskAuthError
import com.lzq.dusk.auth.model.DuskAuthResult
import com.lzq.dusk.auth.model.DuskCredential
import com.lzq.dusk.auth.model.DuskCredentialKind
import com.lzq.dusk.auth.model.DuskSignInRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskAuthTest {
    private class FakeCredentialGateway(
        var result: DuskAuthResult = DuskAuthResult.Canceled,
    ) : DuskCredentialGateway {
        var lastRequest: DuskSignInRequest? = null
        var clearCount: Int = 0

        override suspend fun getCredential(request: DuskSignInRequest): DuskAuthResult {
            lastRequest = request
            return result
        }

        override suspend fun clearState() {
            clearCount++
        }
    }

    private val options = DuskAuthOptions(
        preferImmediatelyAvailableCredentials = true,
        authenticatorMask = 0,
        allowDeviceCredential = false,
        biometricTitle = "身份验证",
        biometricNegativeText = "取消",
    )

    @Test
    fun signInReturnsGatewayResultAsIs() = runTest {
        val gateway = FakeCredentialGateway()
        val auth = DuskAuth(gateway, options)
        val credential = DuskCredential("passkey", "{}")

        listOf(
            DuskAuthResult.Success(credential),
            DuskAuthResult.Canceled,
            DuskAuthResult.NoCredential,
            DuskAuthResult.Unavailable,
            DuskAuthResult.Failed(DuskAuthError.UNKNOWN, null),
        ).forEach { expected ->
            gateway.result = expected
            assertSame(expected, auth.signIn(DuskSignInRequest(requestJson = "{}")))
        }
    }

    @Test
    fun passkeyWithoutRequestJsonFailsWithoutTouchingGateway() = runTest {
        val gateway = FakeCredentialGateway()
        val auth = DuskAuth(gateway, options)

        val result = auth.signIn(DuskSignInRequest(kind = DuskCredentialKind.PASSKEY))

        assertTrue(result is DuskAuthResult.Failed)
        assertEquals(DuskAuthError.UNKNOWN, (result as DuskAuthResult.Failed).reason)
        assertNull(gateway.lastRequest)
    }

    @Test
    fun passwordRequestDoesNotNeedRequestJson() = runTest {
        val gateway = FakeCredentialGateway(result = DuskAuthResult.NoCredential)
        val auth = DuskAuth(gateway, options)

        auth.signIn(DuskSignInRequest(kind = DuskCredentialKind.PASSWORD))

        assertEquals(DuskCredentialKind.PASSWORD, gateway.lastRequest?.kind)
    }

    @Test
    fun signInAppliesConfiguredPreferenceWhenRequestLeavesItEmpty() = runTest {
        val gateway = FakeCredentialGateway()
        val auth = DuskAuth(gateway, options)

        auth.signIn(DuskSignInRequest(requestJson = "{}"))

        assertEquals(true, gateway.lastRequest?.preferImmediatelyAvailableCredentials)
    }

    @Test
    fun signInKeepsExplicitPreference() = runTest {
        val gateway = FakeCredentialGateway()
        val auth = DuskAuth(gateway, options)

        auth.signIn(DuskSignInRequest(requestJson = "{}", preferImmediatelyAvailableCredentials = false))

        assertEquals(false, gateway.lastRequest?.preferImmediatelyAvailableCredentials)
    }

    @Test
    fun signOutClearsCredentialState() = runTest {
        val gateway = FakeCredentialGateway()
        val auth = DuskAuth(gateway, options)

        auth.signOut()

        assertEquals(1, gateway.clearCount)
    }

    @Test
    fun clearCredentialStatePropagatesCancellation() = runTest {
        val error = runCatching {
            clearDuskCredentialState { throw CancellationException("取消") }
        }.exceptionOrNull()

        assertTrue("取消必须原样抛出，不能被吞掉", error is CancellationException)
    }

    @Test
    fun clearCredentialStateSwallowsNonCancellationFailure() = runTest {
        var called = false

        clearDuskCredentialState {
            called = true
            throw IllegalStateException("系统无凭据提供方")
        }

        assertTrue("清理动作必须被执行", called)
    }

    @Test
    fun uninstalledRuntimeNeverThrows() = runTest {
        DuskAuthRuntime.reset()

        assertEquals(DuskAuthResult.Unavailable, DuskAuthRuntime.auth().signIn(DuskSignInRequest(requestJson = "{}")))
        assertEquals(DuskBiometricAvailability.UNSUPPORTED, DuskAuthRuntime.biometric().canAuthenticate())
        assertEquals(DuskBiometricResult.Unavailable, DuskAuthRuntime.biometric().authenticate())
    }
}
