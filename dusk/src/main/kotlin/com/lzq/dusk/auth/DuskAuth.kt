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

import androidx.annotation.MainThread
import com.lzq.dusk.auth.credential.DuskAuthOptions
import com.lzq.dusk.auth.credential.DuskCredentialGateway
import com.lzq.dusk.auth.model.DuskAuthError
import com.lzq.dusk.auth.model.DuskAuthResult
import com.lzq.dusk.auth.model.DuskCredentialKind
import com.lzq.dusk.auth.model.DuskSignInRequest
import com.lzq.dusk.core.i18n.DuskErrorText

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
     * 不会触碰系统服务。调用时没有可承载系统界面的前台 Activity 时返回
     * [DuskAuthResult.Unavailable]，不会退化为应用上下文拉起选择器。
     */
    @MainThread
    suspend fun signIn(request: DuskSignInRequest): DuskAuthResult {
        if (request.kind == DuskCredentialKind.PASSKEY && request.requestJson.isNullOrBlank()) {
            return DuskAuthResult.Failed(
                DuskAuthError.UNKNOWN,
                IllegalArgumentException(
                    DuskErrorText.resolveKey("dusk_error_auth_passkey_sign_requires_requestjson"),
                ),
            )
        }
        return gateway.getCredential(request.withDefaults(options))
    }

    /** 清除系统的凭据会话状态（例如退出登录后不再自动填充）。 */
    @MainThread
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
