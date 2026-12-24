<!--
 @projectName DuskMVX
 @author Lzq
 @date : Created by Lzq on 2026/12/15 08:26
 @version 2.7.0
 @description: 业务模块接入与替换

 与晨读模板和界面库源码同步维护。
-->

# 2.7 业务模块接入与替换

> 2.10.0 起，`dusk-ui` 只保留通用组件、页面模板、默认主题与玻璃主题；阅读业务已迁到示例内部模块 `examples/wanandroid/ui-modules`，包根为 `com.example.duskmvx.wanandroid.ui.modules`，旧 `com.lzq.dusk.ui.modules` 不再随 UI 制品发布。本文保留 2.7 接入说明作为历史对照；当前类型与包映射见[阅读业务内部模块](showcase/wanandroid/modules.md)，通用库口径见 [dusk-ui 文档](ui/README.md)，升级步骤见[2.9 → 2.10 迁移指南](dusk-2.10-upgrade-from-2.9.zh-CN.md)。

[晨读模板](dusk-2.7-starter.zh-CN.md)演示了如何组合九个页面。2.7 时可直接引入界面库 `com.github.asasa868.DuskMVX:ui:2.7.0`；2.10.0 起改为引用仓库内阅读业务模块（Starter 模板使用模板自带的 `ui-modules` 副本），并导入 `com.example.duskmvx.wanandroid.ui.modules` 下对应的子包。各页由宿主提供文案，放在有界容器中，页面内部处理滚动。宿主负责导航、用户身份与业务对象的生命周期。

## 账号和会话

给 `account.Accounts` 传入 `AccountGateway` 和可选的 `SessionStore`，再将它与 `AccountLabels` 交给 `AccountPage`。缺省的 `MemorySessions` 在进程结束时清空。离线访客可以用 `GuestGateway`。切换账号先调用网关的 `activate`，退出先调用 `signOut`，两者成功才修改会话。切换身份时按用户标识重新打开数据分区。

接后端时，宿主实现发送验证码、激活和退出逻辑，并提供请求工厂。下面的适配器假定服务成功时返回已验证的账号标识。系统凭据也需要服务端验证。不要把口令、验证码或令牌写进展示身份、日志或本地历史。

<!-- snippet:begin id=starter.auth source=examples/starter/app/src/main/java/com/example/dusk/starter/DemoGateway.kt -->
```kotlin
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
```
<!-- snippet:end id=starter.auth -->

## 消息中心

`message.Messages` 可以从初始列表或 `receive` 接收消息。用 `mark(group, read, id)` 修改单条状态，省略标识就修改整组。相同分组和标识的重投保留已读状态。推送服务应提供稳定的消息标识，模板对缺少标识的消息单独生成标识，无法识别其重投。

在宿主安装推送插件，用户开启接收后再订阅。关闭开关时取消收集协程。替换推送时，实现 `MessageSource` 并交给 `collectFrom`。模板创建系统渠道并订阅应用内消息，系统通知授权、投递和账号隔离仍由宿主负责。

<!-- snippet:begin id=starter.push source=examples/starter/app/src/main/java/com/example/dusk/starter/StarterApplication.kt -->
```kotlin
internal class StarterPush : MessageSource {
    override fun messages(): Flow<Message> {
        Dusk.activateDeferred()
        val channels = Dusk.notifications()
        channels.ensure(channels.defaults.getValue(DuskDefaultChannel.MESSAGE))
        return Dusk.push().client().messages.mapNotNull { it.toInbox() }
    }
}

internal fun DuskPushMessage.toInbox(): Message? {
    if (channelId.isBlank() || title.isNullOrBlank() && body.isNullOrBlank()) return null
    return Message(
        data["id"]?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
        channelId, title?.takeIf { it.isNotBlank() } ?: "新消息", body.orEmpty(),
    )
}
```
<!-- snippet:end id=starter.push -->

## 收藏、浏览与搜索

小列表可用应用私有偏好文件。每个分区只持有一个 `RecordStore` 实例。测试可换成 `MemoryRecords`，大数据量可用数据库实现有序更新并暴露最新列表。退出登录不会自动删除偏好文件，涉及敏感信息时请按业务策略清理。

<!-- snippet:begin id=starter.store source=examples/starter/app/src/main/java/com/example/dusk/starter/MainActivity.kt -->
```kotlin
private suspend fun openLibrary(app: StarterApplication, id: String) = Library(
    Favorites(preferenceRecords(app, "favorites/$id")),
    History(preferenceRecords(app, "history/$id")),
    Search(preferenceRecords(app, "search/$id"), LocalSearch(books)),
)
```
<!-- snippet:end id=starter.store -->

| 子包 | 常用操作 |
| --- | --- |
| `favorite` | `Favorites.add` 按标识去重置顶，`remove` 删除指定条目。 |
| `history` | `History.visit` 按最近访问排序，默认保留 100 条，`clear` 清空。 |
| `search` | `Search.submit` 成功后记录关键词，默认保留 20 条。替换 `SearchSource` 可查远端，传入 `SearchPage` 的 `results` 参数可接管结果列表。 |

## 设置和反馈

`settings.SettingsPage` 通过 `SettingsSource` 读取开关并回写状态。模板的 `MemorySettings` 和 `LocalFeedback` 只在进程内保留数据。通过 `links` 添加入口，通过 `AboutPage` 和 `AgreementPage` 参数提供版本、说明和协议正文。将 `FeedbackGateway.submit` 换成实际提交逻辑，成功返回真值时清空草稿。失败可保留内容重试。
