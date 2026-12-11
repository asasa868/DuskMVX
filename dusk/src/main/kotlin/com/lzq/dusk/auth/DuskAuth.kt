/**
 * @projectName com.lzq.dusk.auth
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:20
 * @version 2.2.0
 * @description: 凭据登录门面
 *
 * 公开契约只使用自有模型，`androidx.credentials` 的类型不会出现在任何公开签名中；
 * 真正的系统交互由内部网关完成，因此登录流程可以在纯 JVM 单元测试里用假实现覆盖。
 */
package com.lzq.dusk.auth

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

    /** 系统不支持或没有凭据提供方。 */
    data object Unavailable : DuskAuthResult

    /** 其它失败，[cause] 仅用于宿主诊断，不应直接展示给用户。 */
    data class Failed(val reason: DuskAuthError, val cause: Throwable?) : DuskAuthResult
}

/**
 * 凭据登录门面，由 `dusk.auth` 插件安装后通过 [com.lzq.dusk.Dusk.auth] 获取。
 *
 * 安装阶段不会创建任何系统客户端，也不会触发弹窗；只有调用 [signIn] 才会触碰系统服务。
 */
class DuskAuth internal constructor(
    private val gateway: DuskCredentialGateway,
    private val options: DuskAuthOptions,
) {
    /**
     * 请求一次登录。
     *
     * Passkey 登录必须携带服务端下发的请求 JSON，缺失时直接返回 [DuskAuthResult.Failed]，
     * 不会触碰系统服务。
     */
    suspend fun signIn(request: DuskSignInRequest): DuskAuthResult {
        if (request.kind == DuskCredentialKind.PASSKEY && request.requestJson.isNullOrBlank()) {
            return DuskAuthResult.Failed(
                DuskAuthError.UNKNOWN,
                IllegalArgumentException("Passkey 登录必须提供 requestJson"),
            )
        }
        return gateway.getCredential(request.withDefaults(options))
    }

    /** 清除系统的凭据会话状态（例如退出登录后不再自动填充）。 */
    suspend fun signOut() {
        gateway.clearState()
    }
}

/** 用配置补齐请求里留空的偏好字段。 */
internal fun DuskSignInRequest.withDefaults(options: DuskAuthOptions): DuskSignInRequest =
    if (preferImmediatelyAvailableCredentials != null) {
        this
    } else {
        copy(preferImmediatelyAvailableCredentials = options.preferImmediatelyAvailableCredentials)
    }
