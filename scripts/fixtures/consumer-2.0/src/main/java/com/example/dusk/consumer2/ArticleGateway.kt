/**
 * @projectName com.example.dusk.consumer2
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 10:15
 * @version 2.0.0
 * @description: 网络与 kotlinx.serialization 迁移示例
 *
 * 1.x 的 `DawnNetWork` 继承式入口与 Gson 适配器迁移为组合式 `DuskNetwork`：
 * 客户机按需创建，响应信封由 `DuskHttpResult` 收敛，模型使用编译期序列化。
 */
package com.example.dusk.consumer2

import com.lzq.dusk.network.http.DuskHttpResult
import com.lzq.dusk.network.http.DuskNetworkRuntime
import kotlinx.serialization.Serializable
import okhttp3.Request

/** 业务模型：编译期生成序列化器，保留 Kotlin 非空与默认参数语义。 */
@Serializable
data class Article(val id: Long, val title: String)

// region snippet:migration.network-serialization
/**
 * 用组合式客户端执行一次信封请求。
 *
 * 客户端在首次访问时创建，冷启动不会建立连接池；Gson 反射适配器已被 kotlinx.serialization 取代。
 */
suspend fun loadArticle(url: String): DuskHttpResult<Article> {
    val request = Request.Builder().url(url).build()
    return DuskNetworkRuntime.network().execute(request, Article.serializer())
}
// endregion
