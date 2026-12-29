/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:05
 * @version 2.2.0
 * @description: 后端「页面 + 参数」指令契约
 *
 * 默认契约固定为 `{"page","params"}`，字段名或自有协议可通过替换解码器接入；
 * 页面参数只交给注册表里显式声明的序列化器或手写解码函数，框架不做反射。
 */
package com.lzq.dusk.navigation.payload

import androidx.annotation.AnyThread
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.navigation.route.DuskRoute
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

/**
 * 后端下发的一次页面指令。
 *
 * @param page 页面 id，与 [DuskRouteRegistry] 注册键一致。
 * @param params 页面参数，无参页面为空或省略。
 */
@Serializable
data class DuskRoutePayload(
    val page: String,
    val params: JsonObject? = null,
)

/** 页面指令解码器，是自有协议接入的替换点。 */
interface DuskRoutePayloadDecoder {
    /** 解码原始文本，非法内容应抛出异常。 */
    fun decode(raw: String): DuskRoutePayload
}

/** 默认 JSON 解码器，读取 `page` 与 `params` 两个字段。 */
class JsonDuskRoutePayloadDecoder : DuskRoutePayloadDecoder {
    override fun decode(raw: String): DuskRoutePayload =
        payloadJson.decodeFromString(DuskRoutePayload.serializer(), raw)

    private companion object {
        val payloadJson = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
    }
}

/** 一次页面指令的解析结论。 */
sealed interface DuskRouteResolution {
    /** 解析成功。 */
    data class Resolved(val route: DuskRoute) : DuskRouteResolution

    /** 页面未注册、被禁用或当前版本不满足最低版本。 */
    data class UnknownPage(val page: String) : DuskRouteResolution

    /** 页面已注册但参数缺失或类型不符，且没有接管者。 */
    data class InvalidParams(val page: String, val cause: Throwable) : DuskRouteResolution

    /** 按配置明确忽略。 */
    data class Ignored(val page: String) : DuskRouteResolution
}

/**
 * 页面注册表。
 *
 * 每个页面 id 只能有一个解码器，后注册者覆盖先注册者，便于宿主追加或替换框架示例页面。
 */
@AnyThread
class DuskRouteRegistry {
    private val decoders = java.util.concurrent.ConcurrentHashMap<String, (JsonObject?) -> DuskRoute>()

    /**
     * 用序列化器注册页面。
     *
     * 参数会按该序列化器解码，缺失必填字段时抛出序列化异常，最终映射为 [DuskRouteResolution.InvalidParams]。
     */
    fun <T : DuskRoute> register(page: String, serializer: KSerializer<T>) {
        register(page) { params ->
            registryJson.decodeFromJsonElement(serializer, params ?: JsonObject(emptyMap()))
        }
    }

    /** 用手写解码函数注册页面，作为自有参数结构的逃生口。 */
    fun register(page: String, decode: (JsonObject?) -> DuskRoute) {
        require(page.isNotBlank()) {
            DuskErrorText.resolveKey("dusk_error_route_payload_page_id_must_not_blank")
        }
        decoders[page] = decode
    }

    /** 移除页面注册，返回是否确实移除了某个解码器。 */
    fun unregister(page: String): Boolean = decoders.remove(page) != null

    /** 页面是否已注册。 */
    fun contains(page: String): Boolean = decoders.containsKey(page)

    /** 返回页面解码器，未注册时为空。 */
    internal fun decoderFor(page: String): ((JsonObject?) -> DuskRoute)? = decoders[page]

    private companion object {
        val registryJson = Json { ignoreUnknownKeys = true }
    }
}

/** 深链命名段参数转换为页面参数对象。 */
internal fun Map<String, String>.toRouteParams(): JsonObject =
    JsonObject(mapValues { (_, value) -> kotlinx.serialization.json.JsonPrimitive(value) })
