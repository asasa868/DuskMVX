/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 示例共用的 kotlinx.serialization 配置与 JSON 读取扩展
 *
 * 2.0 全面改用编译期序列化：动态行仍以 JSON 对象承载，但类型来自 kotlinx.serialization，
 * 不再依赖 Gson 的反射与 TypeToken；读取扩展保持「缺字段不崩溃、显式空值不误判」的边界。
 */
package com.example.duskmvx.wanandroid.core

import kotlinx.serialization.json.Json

/** 示例统一 JSON 配置：忽略未知字段，编码时保留默认值，不显式输出空值。 */
val WanJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}
