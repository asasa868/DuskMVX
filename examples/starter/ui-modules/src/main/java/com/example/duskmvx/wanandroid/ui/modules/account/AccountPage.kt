/**
 * @projectName com.example.duskmvx.wanandroid.ui.modules.account
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:01
 * @version 2.10.0
 * @description: 账号登录、注册和会话切换页面
 *
 * 敏感输入仅驻留当前组合，切换方式或登录成功后清空。
 */
package com.example.duskmvx.wanandroid.ui.modules.account

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.lzq.dusk.ui.component.input.DuskPasswordField
import com.lzq.dusk.ui.component.input.DuskTextField
import com.example.duskmvx.wanandroid.ui.modules.common.*

class AccountLabels(
    val title: String, val name: String, val password: String, val show: String, val hide: String,
    val login: String, val register: String, val code: String, val send: String, val sent: String,
    val system: String, val guest: String, val switchTo: String, val logout: String, val error: String,
)

@Composable
fun AccountPage(
    accounts: Accounts,
    labels: AccountLabels,
    modifier: Modifier = Modifier,
    onAuthenticated: (Account) -> Unit = {},
) = key(accounts) {
    val sessions by accounts.sessions.collectAsState()
    var name by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var useCode by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    val operation = rememberOperation()
    val enabled = !operation.busy
    fun enter(action: suspend () -> Boolean) = operation.start {
        if (!action()) return@start false
        secret = ""
        onAuthenticated(checkNotNull(accounts.sessions.value.current))
        true
    }
    ModulePage(labels.title, modifier) {
        sessions.current?.let { current ->
            Text(current.name)
            Action(labels.logout, enabled) { operation.start { accounts.signOut() } }
        }
        sessions.accounts.filterNot { it == sessions.current }.forEach { account ->
            Action("${labels.switchTo} ${account.name}", enabled) { enter { accounts.switchTo(account.id) } }
        }
        DuskTextField(name, { name = it; sent = false }, Modifier.fillMaxWidth(), label = labels.name, enabled = enabled)
        key(useCode) {
            DuskPasswordField(secret, { secret = it }, Modifier.fillMaxWidth(), labels.hide, labels.show,
                label = if (useCode) labels.code else labels.password, enabled = enabled)
        }
        if (useCode) {
            Action(labels.send, enabled && name.isNotBlank()) {
                operation.start { accounts.requestCode(name).also { sent = it } }
            }
            if (sent) Notice(labels.sent)
        }
        if (operation.failed) Notice(labels.error)
        val ready = enabled && name.isNotBlank() && secret.isNotBlank()
        Action(labels.login, ready, primary = true) {
            val mode = if (useCode) SignInMode.CODE else SignInMode.PASSWORD
            enter { accounts.signIn(SignIn(mode, name.trim(), secret)) }
        }
        if (!useCode) Action(labels.register, ready) {
            enter { accounts.signIn(SignIn(SignInMode.REGISTER, name.trim(), secret)) }
        }
        Action(if (useCode) labels.password else labels.code, enabled) {
            useCode = !useCode
            secret = ""
            sent = false
        }
        Action(labels.system, enabled) { enter { accounts.signIn(SignIn(SignInMode.SYSTEM)) } }
        Action(labels.guest, enabled) { enter { accounts.signIn(SignIn(SignInMode.GUEST)) } }
    }
}
