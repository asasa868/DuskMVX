/**
 * @projectName com.lzq.dusk.auth
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:20
 * @version 2.3.0
 * @description: 认证公开模型
 *
 * 登录请求、凭据、错误与结果模型统一放在 model 子包；门面 [com.lzq.dusk.auth.DuskAuth]
 * 留在包根，只负责流程编排。
 */
package com.lzq.dusk.auth.model

/** 登录请求类型。 */
enum class DuskCredentialKind {
    /** Passkey（WebAuthn 公钥凭据）。 */
    PASSKEY,

    /** 密码凭据。 */
    PASSWORD,
}

/**
 * 登录请求的最小字段集合。
 *
 * @param kind 请求的凭据类型。
 * @param requestJson 服务端下发的 WebAuthn 请求 JSON；[DuskCredentialKind.PASSKEY] 必填。
 * @param clientDataHash 需要签名的 clientDataHash，仅在宿主同时设置了 origin 时才有意义。
 * @param preferImmediatelyAvailableCredentials 是否优先使用立即可用的凭据，空值继承 [DuskAuthConfig]。
 */
data class DuskSignInRequest(
    val kind: DuskCredentialKind = DuskCredentialKind.PASSKEY,
    val requestJson: String? = null,
    val clientDataHash: ByteArray? = null,
    val preferImmediatelyAvailableCredentials: Boolean? = null,
)

/**
 * 不透明凭据。
 *
 * [type] 为 `passkey` 或 `password`；[data] 是原始 JSON 字符串，由宿主自行校验与保存，框架不落盘。
 */
data class DuskCredential(
    val type: String,
    val data: String,
)

/** 登录失败的系统原因。 */
enum class DuskAuthError {
    /** 用户主动取消。 */
    USER_CANCELED,

    /** 设备没有可用的凭据提供方。 */
    NO_PROVIDER,

    /** 流程被系统中断。 */
    INTERRUPTED,

    /** 需要先安装系统安全更新。 */
    SECURITY_UPDATE_REQUIRED,

    /** 其余未归类错误。 */
    UNKNOWN,
}

/** 登录结果。 */
sealed interface DuskAuthResult {
    /** 成功取得凭据。 */
    data class Success(val credential: DuskCredential) : DuskAuthResult

    /** 用户取消。 */
    data object Canceled : DuskAuthResult

    /** 没有可用凭据。 */
    data object NoCredential : DuskAuthResult

    /** 系统不支持、没有凭据提供方，或当前没有可承载系统界面的前台页面。 */
    data object Unavailable : DuskAuthResult

    /** 其它失败，[cause] 仅用于宿主诊断，不应直接展示给用户。 */
    data class Failed(val reason: DuskAuthError, val cause: Throwable?) : DuskAuthResult
}
