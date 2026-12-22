/**
 * @projectName com.example.dusk.starter
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:10
 * @version 2.7.0
 * @description: 模板账号与消息适配测试
 *
 * 验证多账号切换、一次性口令、拒绝异常消息和退出清理。
 */
package com.example.dusk.starter

import com.lzq.dusk.push.event.DuskPushMessage
import com.example.duskmvx.wanandroid.ui.modules.account.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class GatewayTest {
    @Test fun registerSwitchAndRevoke() = runBlocking {
        var cleared = false
        val gateway = DemoGateway({ SignIn(SignInMode.PASSWORD, "a", "123") }, { cleared = true })
        val accounts = Accounts(gateway)
        assertFalse(accounts.requestCode("unknown"))
        assertTrue(accounts.signIn(SignIn(SignInMode.REGISTER, "a", "123")))
        assertFalse(accounts.signIn(SignIn(SignInMode.REGISTER, "a", "123")))
        assertFalse(accounts.signIn(SignIn(SignInMode.PASSWORD, "a", "bad")))
        assertTrue(accounts.requestCode("a"))
        assertTrue(accounts.signIn(SignIn(SignInMode.CODE, "a", "270000")))
        assertFalse(accounts.signIn(SignIn(SignInMode.CODE, "a", "270000")))
        assertTrue(accounts.signIn(SignIn(SignInMode.GUEST)))
        assertTrue(accounts.switchTo("reader:a"))
        assertTrue(accounts.signOut())
        assertTrue(cleared)
        assertFalse(accounts.switchTo("reader:a"))
        assertTrue(accounts.signIn(SignIn(SignInMode.SYSTEM)))
        assertEquals("a", accounts.sessions.value.current!!.name)
    }

    @Test fun invalidPushIsIgnored() {
        assertNull(DuskPushMessage("updates").toInbox())
        val message = DuskPushMessage("updates", body = "到货", data = mapOf("id" to "1")).toInbox()!!
        assertEquals("1", message.id)
        assertEquals("updates", message.group)
        assertFalse(message.read)
    }
}
