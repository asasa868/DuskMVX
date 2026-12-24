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
import android.content.Context
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresApi
import androidx.biometric.BiometricManager
import androidx.core.content.ContextCompat
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialOption
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPasswordOption
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PasswordCredential
import androidx.credentials.PublicKeyCredential
import com.lzq.dusk.auth.biometric.DuskBiometricAvailability
import com.lzq.dusk.auth.biometric.DuskBiometricPrompt
import com.lzq.dusk.auth.biometric.DuskBiometricResult
import com.lzq.dusk.auth.biometric.DuskCryptoObject
import com.lzq.dusk.auth.model.DuskAuthError
import com.lzq.dusk.auth.model.DuskAuthResult
import com.lzq.dusk.auth.model.DuskCredential
import com.lzq.dusk.auth.model.DuskCredentialKind
import com.lzq.dusk.auth.model.DuskSignInRequest
import com.lzq.dusk.auth.model.toAuthResult
import com.lzq.dusk.auth.model.toBiometricAvailability
import com.lzq.dusk.auth.model.toBiometricResult
import com.lzq.dusk.core.plugin.builtin.DuskLog
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** 生产凭据网关。 */
internal class AndroidDuskCredentialGateway(
    private val context: Context,
    private val options: DuskAuthOptions,
    private val activityProvider: () -> Activity?,
) : DuskCredentialGateway {
    override suspend fun getCredential(request: DuskSignInRequest): DuskAuthResult = try {
        val manager = CredentialManager.create(context)
        val credentialRequest = GetCredentialRequest.Builder()
            .addCredentialOption(request.toCredentialOption())
            .setPreferImmediatelyAvailableCredentials(
                request.preferImmediatelyAvailableCredentials ?: options.preferImmediatelyAvailableCredentials,
            )
            .build()
        // 凭据选择器需要 Activity 上下文才能拉起系统界面；没有前台页面时退化为应用上下文。
        val host = activityProvider() ?: context
        val response = manager.getCredential(host, credentialRequest)
        DuskAuthResult.Success(response.credential.toDuskCredential())
    } catch (error: CancellationException) {
        // 协程取消必须原样抛出，不能被错误映射吞掉。
        throw error
    } catch (error: Throwable) {
        error.toAuthResult()
    }

    override suspend fun clearState() {
        clearDuskCredentialState {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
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

/** 生产生物识别网关。 */
internal class AndroidDuskBiometricGateway(
    private val context: Context,
    private val options: DuskAuthOptions,
    private val activityProvider: () -> Activity?,
) : DuskBiometricGateway {
    override fun availability(): DuskBiometricAvailability {
        // 平台 BiometricPrompt 从 API 28 起可用，更低版本统一报告不支持，避免误导宿主。
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return DuskBiometricAvailability.UNSUPPORTED
        return runCatching {
            BiometricManager.from(context).canAuthenticate(options.authenticatorMask).toBiometricAvailability()
        }.getOrDefault(DuskBiometricAvailability.UNKNOWN)
    }

    override suspend fun authenticate(prompt: DuskBiometricPrompt): DuskBiometricResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return DuskBiometricResult.Unavailable
        val activity = activityProvider() ?: return DuskBiometricResult.Unavailable
        return authenticateWithPlatformPrompt(activity, prompt)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private suspend fun authenticateWithPlatformPrompt(
        activity: Activity,
        prompt: DuskBiometricPrompt,
    ): DuskBiometricResult = suspendCancellableCoroutine { continuation ->
        val executor = ContextCompat.getMainExecutor(activity)
        val signal = CancellationSignal()
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                if (continuation.isActive) {
                    continuation.resume(DuskBiometricResult.Success(result.cryptoObject?.toDuskCryptoObject()))
                }
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (continuation.isActive) continuation.resume(errorCode.toBiometricResult())
            }
        }
        var promptInstance: BiometricPrompt? = null
        try {
            promptInstance = buildPrompt(activity, prompt, executor, callback)
        } catch (error: Throwable) {
            continuation.resume(DuskBiometricResult.Failed(DuskAuthError.UNKNOWN, error))
        }
        val instance = promptInstance
        if (instance != null) {
            continuation.invokeOnCancellation { signal.cancel() }
            val crypto = prompt.crypto?.toPlatformCrypto()
            executor.execute {
                runCatching {
                    if (crypto == null) {
                        instance.authenticate(signal, executor, callback)
                    } else {
                        instance.authenticate(crypto, signal, executor, callback)
                    }
                }.onFailure { error ->
                        if (continuation.isActive) {
                            continuation.resume(DuskBiometricResult.Failed(DuskAuthError.UNKNOWN, error))
                        }
                    }
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun buildPrompt(
        activity: Activity,
        prompt: DuskBiometricPrompt,
        executor: java.util.concurrent.Executor,
        callback: BiometricPrompt.AuthenticationCallback,
    ): BiometricPrompt {
        val builder = BiometricPrompt.Builder(activity)
            .setTitle(prompt.title.orEmpty().ifBlank { options.biometricTitle })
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
                prompt.negativeText.orEmpty().ifBlank { options.biometricNegativeText },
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
