/**
 * @projectName com.lzq.dusk.auth
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:20
 * @version 2.2.0
 * @description: 生产网关实现
 *
 * 凭据走 Credential Manager；生物识别走平台 `BiometricPrompt`，因为 AndroidX 的弹窗实现
 * 只接受 `FragmentActivity`，与本框架「只用 ComponentActivity、不引入 Fragment」的基线冲突。
 * `androidx.biometric` 只用于可用性查询，并顺带提供 `USE_BIOMETRIC` 清单权限。
 */
package com.lzq.dusk.auth.credential

import android.app.Activity
import android.app.Application
import android.content.Context
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import androidx.annotation.RequiresApi
import androidx.biometric.BiometricManager
import androidx.core.content.ContextCompat
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialManagerCallback
import androidx.credentials.CredentialOption
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.GetPasswordOption
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PasswordCredential
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.GetCredentialException
import com.lzq.dusk.auth.biometric.DuskBiometricAvailability
import com.lzq.dusk.auth.biometric.DuskBiometricPrompt
import com.lzq.dusk.auth.biometric.DuskBiometricResult
import com.lzq.dusk.auth.biometric.DuskCryptoObject
import com.lzq.dusk.auth.model.DuskAuthError
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.auth.model.DuskAuthResult
import com.lzq.dusk.auth.model.DuskCredential
import com.lzq.dusk.auth.model.DuskCredentialKind
import com.lzq.dusk.auth.model.DuskSignInRequest
import com.lzq.dusk.auth.model.toAuthResult
import com.lzq.dusk.auth.model.toBiometricAvailability
import com.lzq.dusk.auth.model.toBiometricResult
import com.lzq.dusk.core.plugin.builtin.DuskLog
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** 凭据系统调用的窄接口，隔离 Credential Manager 以便验证前台页面与取消语义。 */
internal interface DuskCredentialClient {
    /** 使用指定上下文发起异步凭据请求。 */
    fun getCredential(
        context: Context,
        request: GetCredentialRequest,
        cancellationSignal: CancellationSignal,
        executor: Executor,
        callback: CredentialManagerCallback<GetCredentialResponse, GetCredentialException>,
    )

    /** 清除系统凭据会话状态。 */
    suspend fun clearState()
}

private class AndroidCredentialManagerClient(context: Context) : DuskCredentialClient {
    private val manager = CredentialManager.create(context)

    override fun getCredential(
        context: Context,
        request: GetCredentialRequest,
        cancellationSignal: CancellationSignal,
        executor: Executor,
        callback: CredentialManagerCallback<GetCredentialResponse, GetCredentialException>,
    ) {
        manager.getCredentialAsync(context, request, cancellationSignal, executor, callback)
    }

    override suspend fun clearState() {
        manager.clearCredentialState(ClearCredentialStateRequest())
    }
}

/** 生产凭据网关。 */
internal class AndroidDuskCredentialGateway(
    private val context: Context,
    private val options: DuskAuthOptions,
    private val activityProvider: () -> Activity?,
    private val clientProvider: () -> DuskCredentialClient = { AndroidCredentialManagerClient(context) },
) : DuskCredentialGateway {
    private val client: DuskCredentialClient by lazy(clientProvider)
    private val requestMutex = Mutex()

    override suspend fun getCredential(request: DuskSignInRequest): DuskAuthResult = try {
        requestMutex.withLock {
            val host = activityProvider()?.takeIf { it.isUsableForSystemUi() }
                ?: return@withLock DuskAuthResult.Unavailable
            val credentialRequest = GetCredentialRequest.Builder()
                .addCredentialOption(request.toCredentialOption())
                .setPreferImmediatelyAvailableCredentials(
                    request.preferImmediatelyAvailableCredentials ?: options.preferImmediatelyAvailableCredentials,
                )
                .build()
            awaitCredential(host, credentialRequest)
        }
    } catch (error: CancellationException) {
        // 协程取消必须原样抛出，不能被错误映射吞掉。
        throw error
    } catch (error: Throwable) {
        error.toAuthResult()
    }

    override suspend fun clearState() {
        clearDuskCredentialState {
            client.clearState()
        }
    }

    private suspend fun awaitCredential(host: Activity, request: GetCredentialRequest): DuskAuthResult =
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            val settled = AtomicBoolean(false)
            lateinit var observer: ActivityDestroyObserver

            fun finish(result: DuskAuthResult) {
                if (!settled.compareAndSet(false, true)) return
                observer.close()
                if (continuation.isActive) continuation.resume(result)
            }

            observer = ActivityDestroyObserver(host) {
                signal.cancel()
                finish(DuskAuthResult.Unavailable)
            }
            observer.register()
            continuation.invokeOnCancellation {
                if (settled.compareAndSet(false, true)) {
                    observer.close()
                    signal.cancel()
                }
            }
            if (settled.get() || !host.isUsableForSystemUi()) {
                signal.cancel()
                finish(DuskAuthResult.Unavailable)
                return@suspendCancellableCoroutine
            }
            val callback = object : CredentialManagerCallback<GetCredentialResponse, GetCredentialException> {
                override fun onResult(result: GetCredentialResponse) {
                    finish(DuskAuthResult.Success(result.credential.toDuskCredential()))
                }

                override fun onError(e: GetCredentialException) {
                    finish(e.toAuthResult())
                }
            }
            try {
                client.getCredential(host, request, signal, ContextCompat.getMainExecutor(host), callback)
            } catch (error: Throwable) {
                finish(error.toAuthResult())
            }
        }

    private fun DuskSignInRequest.toCredentialOption(): CredentialOption = when (kind) {
        DuskCredentialKind.PASSKEY -> GetPublicKeyCredentialOption(requestJson.orEmpty(), clientDataHash)
        DuskCredentialKind.PASSWORD -> GetPasswordOption()
    }

    private fun Credential.toDuskCredential(): DuskCredential = when (this) {
        is PublicKeyCredential -> DuskCredential("passkey", authenticationResponseJson)
        is PasswordCredential -> DuskCredential(
            "password",
            buildJsonObject {
                put("id", id)
                put("password", password)
            }.toString(),
        )
        // 未知凭据类型交给宿主按 type 自行处理，框架不猜测其内部结构。
        else -> DuskCredential(type, "")
    }
}

/**
 * 清除系统凭据会话状态。
 *
 * 协程取消必须原样抛出，不能被当作普通失败吞掉；其余系统异常（无 Provider、服务异常）
 * 记录结构化日志后返回，保持登出为尽力而为的清理动作且不向宿主抛出未声明异常。
 *
 * @param clear 实际执行清理的挂起动作。
 */
internal suspend fun clearDuskCredentialState(clear: suspend () -> Unit) {
    try {
        clear()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Throwable) {
        DuskLog.w(TAG_LOG, "清除系统凭据会话状态失败", error)
    }
}

/** 认证模块日志标签。 */
private const val TAG_LOG: String = "DuskAuth"

/** 平台生物识别弹窗的取消句柄。 */
internal interface DuskBiometricLaunchHandle {
    /** 取消当前系统弹窗；重复调用必须无副作用。 */
    fun cancel()
}

/** 平台生物识别弹窗回调，隔离 AndroidX 与平台类型以便验证生命周期行为。 */
internal interface DuskBiometricLauncherCallback {
    fun onSuccess(crypto: DuskCryptoObject?)

    fun onError(errorCode: Int)

    fun onFailure(error: Throwable)
}

/** 生物识别弹窗启动器。 */
internal interface DuskBiometricLauncher {
    fun launch(
        activity: Activity,
        prompt: DuskBiometricPrompt,
        options: DuskAuthOptions,
        callback: DuskBiometricLauncherCallback,
    ): DuskBiometricLaunchHandle
}

/** 平台 BiometricPrompt 启动器。 */
private class AndroidBiometricPromptLauncher : DuskBiometricLauncher {
    @RequiresApi(Build.VERSION_CODES.P)
    override fun launch(
        activity: Activity,
        prompt: DuskBiometricPrompt,
        options: DuskAuthOptions,
        callback: DuskBiometricLauncherCallback,
    ): DuskBiometricLaunchHandle {
        val executor = ContextCompat.getMainExecutor(activity)
        val signal = CancellationSignal()
        val cancelled = AtomicBoolean(false)
        val platformCallback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                callback.onSuccess(result.cryptoObject?.toDuskCryptoObject())
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                callback.onError(errorCode)
            }
        }
        val instance = buildPrompt(activity, prompt, options, executor, platformCallback)
        val crypto = prompt.crypto?.toPlatformCrypto()
        executor.execute {
            if (cancelled.get()) return@execute
            runCatching {
                if (crypto == null) {
                    instance.authenticate(signal, executor, platformCallback)
                } else {
                    instance.authenticate(crypto, signal, executor, platformCallback)
                }
            }.onFailure { error ->
                if (!cancelled.get()) callback.onFailure(error)
            }
        }
        return object : DuskBiometricLaunchHandle {
            override fun cancel() {
                cancelled.set(true)
                signal.cancel()
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun buildPrompt(
        activity: Activity,
        prompt: DuskBiometricPrompt,
        options: DuskAuthOptions,
        executor: Executor,
        callback: BiometricPrompt.AuthenticationCallback,
    ): BiometricPrompt {
        val builder = BiometricPrompt.Builder(activity)
            .setTitle(
                prompt.title.orEmpty().ifBlank {
                    options.biometricTitle?.takeIf { it.isNotBlank() }
                        ?: DuskErrorText.resolveKey("dusk_text_auth_authentication")
                },
            )
        prompt.subtitle?.takeIf { it.isNotBlank() }?.let(builder::setSubtitle)
        prompt.description?.takeIf { it.isNotBlank() }?.let(builder::setDescription)
        // 设备凭据从 API 29 起才进入平台弹窗，API 28 只能做纯生物识别；
        // API 30 起改用位掩码接口，低版本走已废弃但唯一可用的开关。
        val deviceCredentialApplied = options.allowDeviceCredential && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(options.authenticatorMask)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            builder.setDeviceCredentialAllowed(options.allowDeviceCredential)
        }
        // 与设备凭据同时设置取消按钮会被系统拒绝；其余情况必须提供取消按钮。
        if (!deviceCredentialApplied) {
            builder.setNegativeButton(
                prompt.negativeText.orEmpty().ifBlank {
                    options.biometricNegativeText?.takeIf { it.isNotBlank() }
                        ?: DuskErrorText.resolveKey("dusk_text_action_cancel")
                },
                executor,
            ) { _, _ -> }
        }
        return builder.build()
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun BiometricPrompt.CryptoObject.toDuskCryptoObject(): DuskCryptoObject? {
        // Java 平台类型每次访问都是新的可空值，先取出局部变量再判空。
        val cipher = cipher
        if (cipher != null) return DuskCryptoObject.fromCipher(cipher)
        val signature = signature
        if (signature != null) return DuskCryptoObject.fromSignature(signature)
        val mac = mac
        if (mac != null) return DuskCryptoObject.fromMac(mac)
        return null
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun DuskCryptoObject.toPlatformCrypto(): BiometricPrompt.CryptoObject? {
        val cipher = cipher
        if (cipher != null) return BiometricPrompt.CryptoObject(cipher)
        val signature = signature
        if (signature != null) return BiometricPrompt.CryptoObject(signature)
        val mac = mac
        if (mac != null) return BiometricPrompt.CryptoObject(mac)
        return null
    }
}

/** 生产生物识别网关。 */
internal class AndroidDuskBiometricGateway(
    private val context: Context,
    private val options: DuskAuthOptions,
    private val activityProvider: () -> Activity?,
    private val launcher: DuskBiometricLauncher = AndroidBiometricPromptLauncher(),
) : DuskBiometricGateway {
    private val requestMutex = Mutex()

    override fun availability(): DuskBiometricAvailability {
        // 平台 BiometricPrompt 从 API 28 起可用，更低版本统一报告不支持，避免误导宿主。
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return DuskBiometricAvailability.UNSUPPORTED
        return runCatching {
            BiometricManager.from(context).canAuthenticate(options.authenticatorMask).toBiometricAvailability()
        }.getOrDefault(DuskBiometricAvailability.UNKNOWN)
    }

    override suspend fun authenticate(prompt: DuskBiometricPrompt): DuskBiometricResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return DuskBiometricResult.Unavailable
        return try {
            requestMutex.withLock {
                val activity = activityProvider()?.takeIf { it.isUsableForSystemUi() }
                    ?: return@withLock DuskBiometricResult.Unavailable
                authenticateWithLauncher(activity, prompt)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            DuskBiometricResult.Failed(DuskAuthError.UNKNOWN, error)
        }
    }

    private suspend fun authenticateWithLauncher(
        activity: Activity,
        prompt: DuskBiometricPrompt,
    ): DuskBiometricResult = suspendCancellableCoroutine { continuation ->
        val settled = AtomicBoolean(false)
        val handleLock = Any()
        lateinit var observer: ActivityDestroyObserver
        var handle: DuskBiometricLaunchHandle? = null

        fun finish(result: DuskBiometricResult, cancelPrompt: Boolean) {
            if (!settled.compareAndSet(false, true)) return
            observer.close()
            val activeHandle = synchronized(handleLock) {
                handle.also { handle = null }
            }
            if (cancelPrompt) activeHandle?.cancel()
            if (continuation.isActive) continuation.resume(result)
        }

        observer = ActivityDestroyObserver(activity) {
            finish(DuskBiometricResult.Unavailable, cancelPrompt = true)
        }
        observer.register()
        continuation.invokeOnCancellation {
            if (settled.compareAndSet(false, true)) {
                observer.close()
                val activeHandle = synchronized(handleLock) {
                    handle.also { handle = null }
                }
                activeHandle?.cancel()
            }
        }
        if (settled.get() || !activity.isUsableForSystemUi()) {
            finish(DuskBiometricResult.Unavailable, cancelPrompt = true)
            return@suspendCancellableCoroutine
        }

        val callback = object : DuskBiometricLauncherCallback {
            override fun onSuccess(crypto: DuskCryptoObject?) {
                finish(DuskBiometricResult.Success(crypto), cancelPrompt = false)
            }

            override fun onError(errorCode: Int) {
                finish(errorCode.toBiometricResult(), cancelPrompt = false)
            }

            override fun onFailure(error: Throwable) {
                finish(DuskBiometricResult.Failed(DuskAuthError.UNKNOWN, error), cancelPrompt = false)
            }
        }
        val launched = try {
            launcher.launch(activity, prompt, options, callback)
        } catch (error: Throwable) {
            finish(DuskBiometricResult.Failed(DuskAuthError.UNKNOWN, error), cancelPrompt = false)
            return@suspendCancellableCoroutine
        }
        val accepted = synchronized(handleLock) {
            if (settled.get()) {
                false
            } else {
                handle = launched
                true
            }
        }
        if (!accepted) launched.cancel()
    }
}

/** 当前 Activity 是否仍可安全承载需要前台页面的系统 UI。 */
private fun Activity.isUsableForSystemUi(): Boolean = !isFinishing && !isDestroyed

/** 监听指定 Activity 销毁，用于撤销已发起的系统 UI 请求。 */
private class ActivityDestroyObserver(
    private val activity: Activity,
    private val onDestroyed: () -> Unit,
) {
    private val lock = Any()
    private var callbacks: Application.ActivityLifecycleCallbacks? = null
    private var closed = false

    fun register() {
        synchronized(lock) {
            if (closed || callbacks != null) return
            val lifecycle = object : Application.ActivityLifecycleCallbacks {
                override fun onActivityDestroyed(destroyed: Activity) {
                    if (destroyed !== activity) return
                    close()
                    onDestroyed()
                }

                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

                override fun onActivityStarted(activity: Activity) = Unit

                override fun onActivityResumed(activity: Activity) = Unit

                override fun onActivityPaused(activity: Activity) = Unit

                override fun onActivityStopped(activity: Activity) = Unit

                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            }
            callbacks = lifecycle
            activity.application.registerActivityLifecycleCallbacks(lifecycle)
        }
    }

    fun close() {
        val lifecycle = synchronized(lock) {
            if (closed) return
            closed = true
            callbacks.also { callbacks = null }
        } ?: return
        activity.application.unregisterActivityLifecycleCallbacks(lifecycle)
    }
}
