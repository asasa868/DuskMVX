/**
 * @projectName com.example.dusk.consumer2
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 10:30
 * @version 2.0.0
 * @description: Coil 3 复用宿主网络客户端示例
 *
 * 图片请求沿用 Dusk 网络插件冻结的 OkHttpClient，认证头、Cookie、超时与连接池
 * 与接口请求完全一致，不会绕过会话或另建连接池。
 */
package com.example.dusk.consumer2

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.lzq.dusk.network.http.DuskNetworkRuntime

// region snippet:migration.coil3
/** Coil 3 复用网络插件冻结的客户端；迁移时只替换图片加载器工厂，不重建网络栈。 */
fun duskImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
    .components { add(OkHttpNetworkFetcherFactory(callFactory = { DuskNetworkRuntime.network().client })) }
    .crossfade(true)
    .build()
// endregion
