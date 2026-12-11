/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 依赖注入迁移配方
 *
 * 业务类只依赖接口与构造函数，DuskDI 负责装配；迁移到 Hilt 时只替换装配注解，构造函数不变。
 */
package com.example.duskmvx.wanandroid.core.recipes

import com.lzq.dusk.Dusk
import com.lzq.dusk.put

/** 会话读写边界。 */
interface TokenStore {
    /** 读取当前令牌。 */
    fun read(): String?

    /** 写入令牌。 */
    fun write(value: String)
}

/** 业务类不感知容器实现。 */
class SessionRepository(private val store: TokenStore) {
    /** 返回当前令牌。 */
    fun token(): String? = store.read()
}

// region snippet:recipe.di-to-hilt
/** DuskDI 装配：构造函数注入，注册一行完成；迁移 Hilt 时业务类无需改动。 */
fun installSessionBindings(store: TokenStore) {
    Dusk.put(TokenStore::class, store)
    Dusk.put(SessionRepository::class, SessionRepository(store))
}
// endregion
