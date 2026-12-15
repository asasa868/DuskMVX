/**
 * @projectName com.lzq.dusk.ui.modules
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:01
 * @version 2.7.0
 * @description: 会话状态机测试
 *
 * 覆盖重复登录、失败切换、游客退出和空输入。
 */
package com.lzq.dusk.ui.modules

import com.lzq.dusk.ui.modules.account.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AccountsTest {
    @Test fun deniedRequestsNeverReplaceCurrent() = runBlocking {
        val accounts = Accounts(GuestGateway("Guest"))
        assertFalse(accounts.signIn(SignIn(SignInMode.PASSWORD)))
        assertTrue(accounts.signIn(SignIn(SignInMode.GUEST)))
        assertTrue(accounts.signIn(SignIn(SignInMode.GUEST)))
        assertFalse(accounts.switchTo("missing"))
        assertFalse(accounts.requestCode("  "))
        assertFalse(accounts.signIn(SignIn(SignInMode.CODE, "a", "bad")))
        assertEquals(1, accounts.sessions.value.accounts.size)
        assertTrue(accounts.sessions.value.current!!.guest)
        assertTrue(accounts.signOut())
        assertFalse(accounts.signOut())
        assertEquals(Sessions(), accounts.sessions.value)
    }
}
