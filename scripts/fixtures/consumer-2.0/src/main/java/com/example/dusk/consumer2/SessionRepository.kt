/**
 * @projectName com.example.dusk.consumer2
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 10:05
 * @version 2.0.0
 * @description: 门面与轻量依赖容器示例
 *
 * 业务类只依赖构造函数，装配交给 `DuskDI`；迁移到 Hilt 时只替换装配注解，业务类本身不改。
 */
package com.example.dusk.consumer2

import com.lzq.dusk.Dusk
import com.lzq.dusk.find
import com.lzq.dusk.put
import com.lzq.dusk.storage.keyvalue.KeyValueStore

/** 会话仓库：构造函数注入存储接口，不感知容器实现。 */
class SessionRepository(private val store: KeyValueStore) {
    /** 读取当前会话令牌，未登录时为空。 */
    suspend fun token(): String? = store.read("session")
}

// region snippet:migration.facade-di
/** 用 Dusk 门面装配依赖：`put` 立即注册，`find` 取出，测试可整体替换容器。 */
fun installSessionBindings(store: KeyValueStore) {
    Dusk.put<KeyValueStore>(store)
    Dusk.put(SessionRepository::class, SessionRepository(Dusk.find<KeyValueStore>()))
}
// endregion
