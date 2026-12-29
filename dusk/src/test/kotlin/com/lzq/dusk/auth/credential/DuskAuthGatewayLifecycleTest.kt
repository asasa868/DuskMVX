/**
 * @projectName com.lzq.dusk.auth
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29
 * @version 2.12.0
 * @description: 认证生产网关生命周期回归
 *
 * 验证系统凭据与生物识别弹窗只使用前台 Activity，页面销毁/重建或调用方取消时
 * 及时撤销请求，迟到回调不触达旧协程，并发请求按宿主串行执行。
 */
package com.lzq.dusk.auth.credential

import android.app.Activity
import android.content.Context
import android.os.CancellationSignal
import androidx.credentials.CredentialManagerCallback
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.PasswordCredential
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.auth.biometric.DuskBiometricPrompt
import com.lzq.dusk.auth.biometric.DuskBiometricResult
import com.lzq.dusk.auth.model.DuskAuthError
import com.lzq.dusk.auth.model.DuskAuthResult
import com.lzq.dusk.auth.model.DuskBiometricCodes
import com.lzq.dusk.auth.model.DuskCredentialKind
import com.lzq.dusk.auth.model.DuskSignInRequest
import java.util.concurrent.Executor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/** 验证生产凭据/生物识别网关的前台绑定与取消行为。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
@OptIn(ExperimentalCoroutinesApi::class)
class DuskAuthGatewayLifecycleTest {
    private val application: Context = ApplicationProvider.getApplicationContext()
    private val controllers = mutableListOf<ActivityController<Activity>>()
    private val options = DuskAuthOptions(
        preferImmediatelyAvailableCredentials = false,
        authenticatorMask = 0,
        allowDeviceCredential = false,
        biometricTitle = "身份验证",
        biometricNegativeText = "取消",
    )

    @After
    fun tearDown() {
        controllers.forEach { controller ->
            val _ = runCatching { controller.destroy() }
        }
        controllers.clear()
    }

    @Test
    fun credentialWithoutForegroundActivityReturnsUnavailableWithoutCallingClient() = runTest {
        val finishing = activity()
        finishing.finish()
        val (destroyedController, destroyed) = newActivity()
        destroyedController.destroy()

        listOf<Activity?>(null, finishing, destroyed).forEach { host ->
            val client = FakeCredentialClient()
            val gateway = credentialGateway({ host }, client)

            val result = withTimeout(1_000) {
                gateway.getCredential(DuskSignInRequest(kind = DuskCredentialKind.PASSWORD))
            }

            assertEquals(DuskAuthResult.Unavailable, result)
            assertTrue("无可用前台 Activity 时不得调用系统客户端", client.calls.isEmpty())
        }
    }

    @Test
    fun credentialUsesForegroundActivityAndReturnsCredential() = runTest {
        val (_, host) = newActivity()
        val client = FakeCredentialClient()
        val gateway = credentialGateway({ host }, client)
        val pending = backgroundScope.async {
            gateway.getCredential(DuskSignInRequest(kind = DuskCredentialKind.PASSWORD))
        }
        runCurrent()

        val call = client.calls.single()
        assertSame("凭据选择器必须使用前台 Activity", host, call.context)
        call.callback.onResult(credentialResponse("primary"))
        runCurrent()

        assertPasswordCredential(pending.await(), "primary")
    }

    @Test
    fun credentialErrorsMapToPublicResults() = runTest {
        val (_, host) = newActivity()
        val client = FakeCredentialClient()
        val gateway = credentialGateway({ host }, client)

        val canceled = backgroundScope.async {
            gateway.getCredential(DuskSignInRequest(kind = DuskCredentialKind.PASSWORD))
        }
        runCurrent()
        client.calls.single().callback.onError(GetCredentialCancellationException())
        runCurrent()
        assertEquals(DuskAuthResult.Canceled, canceled.await())

        client.calls.clear()
        val unavailable = backgroundScope.async {
            gateway.getCredential(DuskSignInRequest(kind = DuskCredentialKind.PASSWORD))
        }
        runCurrent()
        client.calls.single().callback.onError(GetCredentialUnsupportedException())
        runCurrent()
        assertEquals(DuskAuthResult.Unavailable, unavailable.await())
    }

    @Test
    fun credentialActivityDestroyCancelsRequestAndIgnoresLateCallback() = runTest {
        val (controller, host) = newActivity()
        val client = FakeCredentialClient()
        val gateway = credentialGateway({ host }, client)
        val pending = backgroundScope.async {
            gateway.getCredential(DuskSignInRequest(kind = DuskCredentialKind.PASSWORD))
        }
        runCurrent()
        val call = client.calls.single()

        controller.destroy()
        runCurrent()

        assertEquals(DuskAuthResult.Unavailable, withTimeout(1_000) { pending.await() })
        assertTrue("页面销毁必须取消系统凭据请求", call.signal.isCanceled)
        call.callback.onResult(credentialResponse("late"))
        runCurrent()
        assertEquals("迟到回调不得覆盖已结算结果", DuskAuthResult.Unavailable, pending.await())
    }

    @Test
    fun credentialReplacementActivityIsolatedFromOldCallback() = runTest {
        val (firstController, firstHost) = newActivity()
        var host: Activity? = firstHost
        val client = FakeCredentialClient()
        val gateway = credentialGateway({ host }, client)
        val first = backgroundScope.async {
            gateway.getCredential(DuskSignInRequest(kind = DuskCredentialKind.PASSWORD))
        }
        runCurrent()
        val firstCall = client.calls.single()

        firstController.destroy()
        runCurrent()
        assertEquals(DuskAuthResult.Unavailable, withTimeout(1_000) { first.await() })

        val (_, secondHost) = newActivity()
        host = secondHost
        val second = backgroundScope.async {
            gateway.getCredential(DuskSignInRequest(kind = DuskCredentialKind.PASSWORD))
        }
        runCurrent()
        assertEquals(2, client.calls.size)
        assertSame(secondHost, client.calls[1].context)

        firstCall.callback.onResult(credentialResponse("old"))
        runCurrent()
        assertFalse("旧页面迟到回调不得完成新请求", second.isCompleted)

        client.calls[1].callback.onResult(credentialResponse("new"))
        runCurrent()
        assertPasswordCredential(second.await(), "new")
    }

    @Test
    fun credentialConcurrentRequestsAreSerialized() = runTest {
        val (_, host) = newActivity()
        val client = FakeCredentialClient()
        val gateway = credentialGateway({ host }, client)
        val first = backgroundScope.async {
            gateway.getCredential(DuskSignInRequest(kind = DuskCredentialKind.PASSWORD))
        }
        runCurrent()
        assertEquals(1, client.calls.size)

        val second = backgroundScope.async {
            gateway.getCredential(DuskSignInRequest(kind = DuskCredentialKind.PASSWORD))
        }
        runCurrent()
        assertEquals("并发认证请求必须按宿主串行执行", 1, client.calls.size)

        client.calls[0].callback.onResult(credentialResponse("first"))
        runCurrent()
        assertEquals(2, client.calls.size)
        client.calls[1].callback.onResult(credentialResponse("second"))
        runCurrent()

        assertPasswordCredential(first.await(), "first")
        assertPasswordCredential(second.await(), "second")
    }

    @Test
    fun credentialCallerCancellationCancelsSignalAndIgnoresLateCallback() = runTest {
        val (_, host) = newActivity()
        val client = FakeCredentialClient()
        val gateway = credentialGateway({ host }, client)
        val pending = backgroundScope.async {
            gateway.getCredential(DuskSignInRequest(kind = DuskCredentialKind.PASSWORD))
        }
        runCurrent()
        val call = client.calls.single()

        pending.cancel()
        runCurrent()

        assertTrue("调用方取消必须同步取消系统请求", call.signal.isCanceled)
        call.callback.onResult(credentialResponse("late"))
        runCurrent()
    }

    @Test
    fun biometricWithoutForegroundActivityReturnsUnavailableWithoutLaunch() = runTest {
        val finishing = activity()
        finishing.finish()
        val (destroyedController, destroyed) = newActivity()
        destroyedController.destroy()

        listOf<Activity?>(null, finishing, destroyed).forEach { host ->
            val launcher = FakeBiometricLauncher()
            val gateway = biometricGateway({ host }, launcher)

            val result = withTimeout(1_000) { gateway.authenticate(DuskBiometricPrompt()) }

            assertEquals(DuskBiometricResult.Unavailable, result)
            assertTrue("无可用前台 Activity 时不得拉起系统弹窗", launcher.calls.isEmpty())
        }
    }

    @Test
    fun biometricUsesForegroundActivityAndMapsCancelAndErrors() = runTest {
        val (_, host) = newActivity()
        val launcher = FakeBiometricLauncher()
        val gateway = biometricGateway({ host }, launcher)

        val success = backgroundScope.async { gateway.authenticate(DuskBiometricPrompt()) }
        runCurrent()
        assertSame(host, launcher.calls.single().activity)
        launcher.calls.single().callback.onSuccess(null)
        runCurrent()
        assertEquals(DuskBiometricResult.Success(null), success.await())

        launcher.calls.clear()
        val canceled = backgroundScope.async { gateway.authenticate(DuskBiometricPrompt()) }
        runCurrent()
        launcher.calls.single().callback.onError(DuskBiometricCodes.USER_CANCELED)
        runCurrent()
        assertEquals(DuskBiometricResult.Canceled, canceled.await())

        launcher.calls.clear()
        val rejected = backgroundScope.async { gateway.authenticate(DuskBiometricPrompt()) }
        runCurrent()
        launcher.calls.single().callback.onError(99)
        runCurrent()
        assertEquals(DuskBiometricResult.Failed(DuskAuthError.UNKNOWN, null), rejected.await())
    }

    @Test
    fun biometricActivityDestroyCancelsPromptAndIgnoresLateCallback() = runTest {
        val (controller, host) = newActivity()
        val launcher = FakeBiometricLauncher()
        val gateway = biometricGateway({ host }, launcher)
        val pending = backgroundScope.async { gateway.authenticate(DuskBiometricPrompt()) }
        runCurrent()
        val call = launcher.calls.single()

        controller.destroy()
        runCurrent()

        assertEquals(DuskBiometricResult.Unavailable, withTimeout(1_000) { pending.await() })
        assertEquals(1, call.handle.cancellations)
        call.callback.onSuccess(null)
        call.callback.onError(DuskBiometricCodes.USER_CANCELED)
        runCurrent()
        assertEquals(DuskBiometricResult.Unavailable, pending.await())
    }

    @Test
    fun biometricConcurrentRequestsAreSerializedAndIsolated() = runTest {
        val (_, host) = newActivity()
        val launcher = FakeBiometricLauncher()
        val gateway = biometricGateway({ host }, launcher)
        val first = backgroundScope.async { gateway.authenticate(DuskBiometricPrompt()) }
        runCurrent()
        assertEquals(1, launcher.calls.size)

        val second = backgroundScope.async { gateway.authenticate(DuskBiometricPrompt()) }
        runCurrent()
        assertEquals("并发生物识别请求必须串行", 1, launcher.calls.size)

        launcher.calls[0].callback.onSuccess(null)
        runCurrent()
        assertEquals(2, launcher.calls.size)
        launcher.calls[0].callback.onError(DuskBiometricCodes.USER_CANCELED)
        runCurrent()
        assertFalse("旧弹窗迟到回调不得完成新请求", second.isCompleted)

        launcher.calls[1].callback.onSuccess(null)
        runCurrent()
        assertEquals(DuskBiometricResult.Success(null), first.await())
        assertEquals(DuskBiometricResult.Success(null), second.await())
    }

    @Test
    fun biometricCallerCancellationCancelsPrompt() = runTest {
        val (_, host) = newActivity()
        val launcher = FakeBiometricLauncher()
        val gateway = biometricGateway({ host }, launcher)
        val pending = backgroundScope.async { gateway.authenticate(DuskBiometricPrompt()) }
        runCurrent()
        val call = launcher.calls.single()

        pending.cancel()
        runCurrent()

        assertEquals(1, call.handle.cancellations)
        call.callback.onSuccess(null)
        runCurrent()
    }

    private fun credentialGateway(
        hostProvider: () -> Activity?,
        client: FakeCredentialClient,
    ): AndroidDuskCredentialGateway =
        AndroidDuskCredentialGateway(application, options, hostProvider) { client }

    private fun biometricGateway(
        hostProvider: () -> Activity?,
        launcher: FakeBiometricLauncher,
    ): AndroidDuskBiometricGateway =
        AndroidDuskBiometricGateway(application, options, hostProvider, launcher)

    private fun activity(): Activity = newActivity().second

    private fun newActivity(): Pair<ActivityController<Activity>, Activity> {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        controllers += controller
        return controller to controller.get()
    }

    private fun credentialResponse(id: String): GetCredentialResponse =
        GetCredentialResponse(PasswordCredential(id, "password-$id"))

    private fun assertPasswordCredential(result: DuskAuthResult, id: String) {
        assertTrue("应返回成功凭据", result is DuskAuthResult.Success)
        val credential = (result as DuskAuthResult.Success).credential
        assertEquals("password", credential.type)
        assertEquals(
            Json.parseToJsonElement("""{"id":"$id","password":"password-$id"}"""),
            Json.parseToJsonElement(credential.data),
        )
    }

    private class FakeCredentialClient : DuskCredentialClient {
        data class Call(
            val context: Context,
            val signal: CancellationSignal,
            val callback: CredentialManagerCallback<GetCredentialResponse, GetCredentialException>,
        )

        val calls = mutableListOf<Call>()

        override fun getCredential(
            context: Context,
            request: GetCredentialRequest,
            cancellationSignal: CancellationSignal,
            executor: Executor,
            callback: CredentialManagerCallback<GetCredentialResponse, GetCredentialException>,
        ) {
            calls += Call(context, cancellationSignal, callback)
        }

        override suspend fun clearState() = Unit
    }

    private class FakeHandle : DuskBiometricLaunchHandle {
        var cancellations = 0

        override fun cancel() {
            cancellations++
        }
    }

    private class FakeBiometricLauncher : DuskBiometricLauncher {
        data class Call(
            val activity: Activity,
            val callback: DuskBiometricLauncherCallback,
            val handle: FakeHandle,
        )

        val calls = mutableListOf<Call>()

        override fun launch(
            activity: Activity,
            prompt: DuskBiometricPrompt,
            options: DuskAuthOptions,
            callback: DuskBiometricLauncherCallback,
        ): DuskBiometricLaunchHandle {
            val handle = FakeHandle()
            calls += Call(activity, callback, handle)
            return handle
        }
    }
}
