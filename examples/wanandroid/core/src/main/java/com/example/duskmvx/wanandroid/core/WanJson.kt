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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** 示例统一 JSON 配置：忽略未知字段，编码时保留默认值，不显式输出空值。 */
val WanJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

/** 读取文本字段，缺字段与显式空值都退化为空串。 */
fun JsonObject.text(key: String): String =
    (get(key) as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content.orEmpty()

/** 读取整数字段，缺字段与非法文本退化为默认值。 */
fun JsonObject.int(key: String, fallback: Int = 0): Int =
    (get(key) as? JsonPrimitive)?.takeUnless { it is JsonNull }?.intOrNull ?: fallback

/** 读取长整数字段。 */
fun JsonObject.long(key: String, fallback: Long = 0L): Long =
    (get(key) as? JsonPrimitive)?.takeUnless { it is JsonNull }?.longOrNull ?: fallback

/** 读取布尔字段，仅接受字面量 true。 */
fun JsonObject.bool(key: String): Boolean =
    (get(key) as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content?.toBooleanStrictOrNull() == true

/** 读取嵌套对象字段，类型不符时返回空值。 */
fun JsonObject.objectOrNull(key: String): JsonObject? = get(key) as? JsonObject

/** 读取数组字段，类型不符时返回空值。 */
fun JsonObject.arrayOrNull(key: String): JsonArray? = get(key) as? JsonArray

/** 把元素收敛为对象，类型不符时返回空值。 */
fun JsonElement.asObjectOrNull(): JsonObject? = this as? JsonObject

/** 把元素收敛为数组，类型不符时返回空值。 */
fun JsonElement.asArrayOrNull(): JsonArray? = this as? JsonArray

/** 读取布尔字段，缺字段与非法文本返回空值。 */
fun JsonObject.booleanOrNull(key: String): Boolean? =
    (get(key) as? JsonPrimitive)?.takeUnless { it is JsonNull }?.booleanOrNull
