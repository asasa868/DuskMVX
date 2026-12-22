/**
 * @projectName com.example.dusk.starter
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:07
 * @version 2.7.0
 * @description: 离线演示账号及网络替换示例
 *
 * 演示口令只在当前进程验证。正式环境用服务端校验替换，避免持久化原始凭据。
 */
package com.example.dusk.starter

import com.lzq.dusk.Dusk
import com.lzq.dusk.auth.model.*
import com.lzq.dusk.network.http.*
import com.example.duskmvx.wanandroid.ui.modules.account.*
import kotlinx.serialization.builtins.serializer
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom

internal class DemoGateway(
    private val saved: suspend () -> SignIn? = ::savedPassword,
    private val clear: suspend () -> Unit = { Dusk.auth().signOut() },
) : AccountGateway {
    private val salt = ByteArray(32).also { SecureRandom().nextBytes(it) }
    private val users = mutableMapOf<String, ByteArray>()
    private var requested: String? = null
    private val guests = GuestGateway("游客")

    private fun digest(password: String) = MessageDigest.getInstance("SHA-256").run {
        update(salt)
        digest(password.toByteArray())
    }

    override suspend fun requestCode(name: String): Boolean {
        requested = name.takeIf { it in users }
        return requested != null
    }

    override suspend fun authenticate(request: SignIn): Account? {
        val input = if (request.mode == SignInMode.SYSTEM) saved() ?: return null else request
        val name = input.name
        when (input.mode) {
            SignInMode.GUEST -> return guests.authenticate(input)
            SignInMode.REGISTER -> {
                if (name in users || name.isBlank() || input.secret.isBlank()) return null
                users[name] = digest(input.secret)
            }
            SignInMode.PASSWORD -> if (!MessageDigest.isEqual(users[name] ?: return null, digest(input.secret))) return null
            SignInMode.CODE -> {
                val valid = requested == name && input.secret == "270000"
                requested = null
                if (!valid) return null
            }
            SignInMode.SYSTEM -> return null
        }
        return Account("reader:$name", name)
    }

    override suspend fun activate(account: Account) = account.guest || account.name in users
    override suspend fun signOut(account: Account): Boolean {
        if (!account.guest) clear()
        requested = null
        return true
    }
}

// region snippet:starter.auth
internal suspend fun savedPassword(): SignIn? {
    val result = Dusk.auth().signIn(DuskSignInRequest(DuskCredentialKind.PASSWORD))
    val credential = (result as? DuskAuthResult.Success)?.credential ?: return null
    if (credential.type != "password") return null
    val data = JSONObject(credential.data)
    return SignIn(SignInMode.PASSWORD, data.getString("id"), data.getString("password"))
}

/** 由宿主提供请求工厂和会话管理，接口响应中的数据为已验证账号标识。 */
internal class NetworkAccounts(
    private val network: DuskNetwork,
    private val request: (SignIn) -> Request,
    private val sessions: AccountGateway,
) : AccountGateway by sessions {
    override suspend fun authenticate(request: SignIn): Account? {
        val input = if (request.mode == SignInMode.SYSTEM) savedPassword() ?: return null else request
        if (input.mode == SignInMode.GUEST) return sessions.authenticate(input)
        val result = network.execute(this.request(input), String.serializer())
        val id = (result as? DuskHttpResult.Success)?.value?.takeIf { it.isNotBlank() } ?: return null
        return Account(id, input.name)
    }
}
// endregion snippet:starter.auth
