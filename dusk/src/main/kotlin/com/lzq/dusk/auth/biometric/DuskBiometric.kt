/**
 * @projectName com.lzq.dusk.auth
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:20
 * @version 2.2.0
 * @description: 生物识别门面
 *
 * 公开契约不暴露 `androidx.biometric` 类型；加密对象只包装标准 JDK 的 Cipher/Signature/Mac，
 * 因此宿主可以在 Compose 页面里直接使用，不与 AndroidX 的宿主类型耦合。
 */
package com.lzq.dusk.auth.biometric

import androidx.annotation.AnyThread
import androidx.annotation.MainThread
import com.lzq.dusk.auth.credential.DuskAuthOptions
import com.lzq.dusk.auth.credential.DuskBiometricGateway
import com.lzq.dusk.auth.model.DuskAuthError
import com.lzq.dusk.core.i18n.DuskErrorText
import java.security.Signature
import javax.crypto.Cipher
import javax.crypto.Mac

/** 生物识别可用性。 */
enum class DuskBiometricAvailability {
    /** 硬件可用且已录入。 */
    AVAILABLE,

    /** 有硬件但未录入生物特征。 */
    NONE_ENROLLED,

    /** 设备没有生物识别硬件。 */
    NO_HARDWARE,

    /** 硬件当前不可用（例如被占用或传感器脏污）。 */
    HARDWARE_UNAVAILABLE,

    /** 需要先安装系统安全更新。 */
    SECURITY_UPDATE_REQUIRED,

    /** 当前系统版本或设备不支持本框架的生物识别能力。 */
    UNSUPPORTED,

    /** 系统未给出明确状态。 */
    UNKNOWN,
}

/**
 * 绑定到一次加密操作的凭据对象。
 *
 * 只包装标准 JDK 类型，宿主通过 [fromCipher] / [fromSignature] / [fromMac] 创建。
 */
class DuskCryptoObject private constructor(
    /** 绑定的 Cipher，未绑定时为 null。 */
    val cipher: Cipher?,
    /** 绑定的 Signature，未绑定时为 null。 */
    val signature: Signature?,
    /** 绑定的 Mac，未绑定时为 null。 */
    val mac: Mac?,
) {
    companion object {
        /** 绑定一个 Cipher。 */
        fun fromCipher(cipher: Cipher): DuskCryptoObject = DuskCryptoObject(cipher, null, null)

        /** 绑定一个 Signature。 */
        fun fromSignature(signature: Signature): DuskCryptoObject = DuskCryptoObject(null, signature, null)

        /** 绑定一个 Mac。 */
        fun fromMac(mac: Mac): DuskCryptoObject = DuskCryptoObject(null, null, mac)
    }
}

/**
 * 生物识别弹窗参数。
 *
 * @param title 弹窗标题，空值使用 [DuskAuthConfig.biometricTitle]。
 * @param subtitle 弹窗副标题。
 * @param description 弹窗说明。
 * @param negativeText 取消按钮文案，空值使用 [DuskAuthConfig.biometricNegativeText]。
 * @param crypto 需要绑定到认证结果的加密对象，空值表示纯身份校验。
 */
data class DuskBiometricPrompt(
    val title: String? = null,
    val subtitle: String? = null,
    val description: String? = null,
    val negativeText: String? = null,
    val crypto: DuskCryptoObject? = null,
)

/** 生物识别结果。 */
sealed interface DuskBiometricResult {
    /** 认证成功，[crypto] 为绑定后的加密对象（未绑定时为空）。 */
    data class Success(val crypto: DuskCryptoObject?) : DuskBiometricResult

    /** 用户取消。 */
    data object Canceled : DuskBiometricResult

    /** 多次失败后被系统锁定。 */
    data object Lockout : DuskBiometricResult

    /** 没有硬件、未录入、当前不可用，或没有可承载系统弹窗的前台页面。 */
    data object Unavailable : DuskBiometricResult

    /** 其它失败，[cause] 仅用于宿主诊断。 */
    data class Failed(val error: DuskAuthError, val cause: Throwable?) : DuskBiometricResult
}

/**
 * 生物识别门面，由 `dusk.auth` 插件安装后通过 [com.lzq.dusk.Dusk.biometric] 获取。
 *
 * 认证会使用容器里当前可承载系统弹窗的前台 Activity；宿主暂停、正在结束或已销毁时
 * 返回 [DuskBiometricResult.Unavailable]，不会使用应用上下文或旧 Activity 拉起弹窗。
 */
class DuskBiometric internal constructor(
    private val gateway: DuskBiometricGateway,
    private val options: DuskAuthOptions,
) {
    /** 查询当前设备的生物识别可用性，不触发任何弹窗。 */
    @AnyThread
    fun canAuthenticate(): DuskBiometricAvailability = gateway.availability()

    /**
     * 发起一次认证，参数留空的字段用 [DuskAuthConfig] 补齐；无可用前台页面时返回
     * [DuskBiometricResult.Unavailable]。系统弹窗需从主线程发起。
     */
    @MainThread
    suspend fun authenticate(prompt: DuskBiometricPrompt = DuskBiometricPrompt()): DuskBiometricResult =
        gateway.authenticate(prompt.withDefaults(options))
}

/** 用配置补齐弹窗里留空的文案。 */
internal fun DuskBiometricPrompt.withDefaults(options: DuskAuthOptions): DuskBiometricPrompt = copy(
    title = title?.takeIf { it.isNotBlank() }
        ?: options.biometricTitle?.takeIf { it.isNotBlank() }
        ?: DuskErrorText.resolveKey("dusk_text_auth_authentication"),
    negativeText = negativeText?.takeIf { it.isNotBlank() }
        ?: options.biometricNegativeText?.takeIf { it.isNotBlank() }
        ?: DuskErrorText.resolveKey("dusk_text_action_cancel"),
)
