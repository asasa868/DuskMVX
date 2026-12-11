/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 图片加载配方
 *
 * Coil 3 复用 `DuskNetwork` 已冻结的 OkHttpClient，认证头、Cookie 与超时和接口请求保持一致。
 */
package com.example.duskmvx.wanandroid.recipes

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.lzq.dusk.network.http.DuskNetworkRuntime

// region snippet:recipe.coil-host-reuse
/** 复用网络插件冻结的客户端，图片请求不再另建连接池或丢失会话。 */
fun duskImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
    .components {
        add(OkHttpNetworkFetcherFactory(callFactory = { DuskNetworkRuntime.network().client }))
    }
    .build()
// endregion
