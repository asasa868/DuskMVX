/**
 * @projectName com.example.duskmvx.wanandroid.ui.modules.account
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:01
 * @version 2.10.0
 * @description: 多账号会话与凭据网关
 *
 * 网关拥有凭据和令牌，页面只持有展示身份。所有切换和退出均经同一网关确认。
 */
package com.example.duskmvx.wanandroid.ui.modules.account

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class Account(val id: String, val name: String, val guest: Boolean = false) {
    init { require(id.isNotBlank() && name.isNotBlank()) }
}

data class Sessions(val accounts: List<Account> = emptyList(), val current: Account? = null) {
    init {
        require(accounts.distinctBy { it.id }.size == accounts.size)
        require(current == null || current in accounts)
    }
}

interface SessionStore {
    val sessions: StateFlow<Sessions>
    fun save(value: Sessions)
}

class MemorySessions : SessionStore {
    private val state = MutableStateFlow(Sessions())
    override val sessions = state.asStateFlow()
    override fun save(value: Sessions) { state.value = value }
}

enum class SignInMode { PASSWORD, REGISTER, CODE, SYSTEM, GUEST }

/** 密码和验证码只用于单次请求，不进入会话与自动生成的字符串。 */
class SignIn(val mode: SignInMode, val name: String = "", val secret: String = "")

interface AccountGateway {
    suspend fun requestCode(name: String): Boolean
    suspend fun authenticate(request: SignIn): Account?
    suspend fun activate(account: Account): Boolean
    suspend fun signOut(account: Account): Boolean
}

/** 无后端时只允许游客进入，实名身份必须由宿主验证。 */
class GuestGateway(private val guestName: String) : AccountGateway {
    override suspend fun requestCode(name: String) = false
    override suspend fun authenticate(request: SignIn) =
        if (request.mode == SignInMode.GUEST) Account("guest", guestName, true) else null
    override suspend fun activate(account: Account) = account.guest
    override suspend fun signOut(account: Account) = account.guest
}

class Accounts(private val gateway: AccountGateway, private val store: SessionStore = MemorySessions()) {
    private val lock = Mutex()
    val sessions = store.sessions

    suspend fun requestCode(name: String) = name.isNotBlank() && gateway.requestCode(name.trim())

    suspend fun signIn(request: SignIn): Boolean = lock.withLock {
        if (request.mode != SignInMode.GUEST && request.mode != SignInMode.SYSTEM &&
            (request.name.isBlank() || request.secret.isBlank())) return@withLock false
        val account = gateway.authenticate(request) ?: return@withLock false
        val others = sessions.value.accounts.filterNot { it.id == account.id }
        store.save(Sessions(others + account, account))
        true
    }

    suspend fun switchTo(id: String): Boolean = lock.withLock {
        val state = sessions.value
        val target = state.accounts.find { it.id == id } ?: return@withLock false
        if (!gateway.activate(target)) return@withLock false
        store.save(state.copy(current = target))
        true
    }

    suspend fun signOut(): Boolean = lock.withLock {
        val state = sessions.value
        val current = state.current ?: return@withLock false
        if (!gateway.signOut(current)) return@withLock false
        store.save(Sessions(state.accounts - current))
        true
    }
}
