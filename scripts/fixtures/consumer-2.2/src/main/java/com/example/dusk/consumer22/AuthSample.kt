/**
 * @projectName com.example.dusk.consumer22
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 21:20
 * @version 2.2.0
 * @description: 认证能力示例
 *
 * 凭据登录与生物识别都只暴露自有模型；`androidx.credentials` / `androidx.biometric`
 * 是框架内部实现依赖，不会出现在消费端的公开签名里。
 */
package com.example.dusk.consumer22

import com.lzq.dusk.Dusk
import com.lzq.dusk.auth.biometric.DuskBiometricAvailability
import com.lzq.dusk.auth.biometric.DuskBiometricPrompt
import com.lzq.dusk.auth.biometric.DuskBiometricResult
import com.lzq.dusk.auth.model.DuskAuthError
import com.lzq.dusk.auth.model.DuskAuthResult
import com.lzq.dusk.auth.model.DuskCredentialKind
import com.lzq.dusk.auth.model.DuskSignInRequest

// region snippet:auth.sign-in
/** 无密登录：Passkey 请求 JSON 由服务端下发，成功时只拿到不透明凭据。 */
suspend fun signInWithPasskey(requestJson: String): DuskAuthResult =
    Dusk.auth().signIn(
        DuskSignInRequest(kind = DuskCredentialKind.PASSKEY, requestJson = requestJson),
    )

/** 结果分流：取消、无凭据、系统不可用都是正常状态，按普通分支处理即可。 */
fun describeAuthResult(result: DuskAuthResult): String = when (result) {
    is DuskAuthResult.Success -> "已取得 ${result.credential.type} 凭据"
    DuskAuthResult.Canceled -> "用户取消"
    DuskAuthResult.NoCredential -> "没有可用凭据"
    DuskAuthResult.Unavailable -> "系统暂不支持无密登录"
    is DuskAuthResult.Failed -> "登录失败：${result.reason.name}"
}
// endregion

// region snippet:auth.error-mapping
/** 系统错误映射：宿主只需展示自有文案，原始异常只用于诊断。 */
fun authErrorMessage(error: DuskAuthError): String = when (error) {
    DuskAuthError.USER_CANCELED -> "已取消"
    DuskAuthError.NO_PROVIDER -> "设备没有可用的凭据提供方"
    DuskAuthError.INTERRUPTED -> "流程被系统中断，请重试"
    DuskAuthError.SECURITY_UPDATE_REQUIRED -> "请先安装系统安全更新"
    DuskAuthError.UNKNOWN -> "登录暂不可用"
}
// endregion

// region snippet:auth.biometric
/** 可用性检查不弹窗；只有 `AVAILABLE` 才建议展示生物识别入口。 */
fun biometricAvailability(): DuskBiometricAvailability = Dusk.biometric().canAuthenticate()

/** 发起一次认证；锁定、取消与不可用都作为结果返回，不抛异常。 */
suspend fun confirmIdentity(): DuskBiometricResult =
    Dusk.biometric().authenticate(DuskBiometricPrompt(title = "解锁离线阅读"))
// endregion
