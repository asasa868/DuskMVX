/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 19:34
 * @version 2.0.0
 * @description: 信封解析与请求执行
 *
 * 只依赖 OkHttp 与 `kotlinx.serialization`：成功、业务失败、网络异常与序列化异常
 * 在同一个入口内完成分类，调用方拿到的是已经收敛好的 [DuskHttpResult]。
 * 信封字段名通过 [DuskEnvelopeFields] 显式声明，避免把未知字段忽略后误判为成功。
 */
package com.lzq.dusk.network.http

import androidx.annotation.AnyThread
import com.lzq.dusk.core.i18n.DuskErrorText
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import okhttp3.Call
import okhttp3.Request
import java.io.IOException

/** 响应信封解析与请求执行入口。 */
@AnyThread
object DuskHttpResults {
    /** 默认视为成功的业务码。 */
    val DEFAULT_SUCCESS_CODES: Set<Int> = setOf(0, 200)

    /** 保留到 [DuskHttpResult.SerializationFailure] 中的原始响应体最大字符数。 */
    const val MAX_RAW_BODY_CHARS: Int = 512

    /** 目标类型不可空却收到空业务数据时的资源键。 */
    private const val NULL_DATA_FOR_NON_NULL_KEY: String =
        "dusk_error_http_business_data_null_for_non_nullable"

    /**
     * 解析响应信封。
     *
     * 业务数据为空时按业务失败处理，避免把缺失数据伪装成成功；
     * 缺少业务码字段说明服务端契约已经变化，直接按序列化失败上报，绝不默认成功。
     *
     * @param body 原始响应体。
     * @param dataSerializer 业务数据序列化器。
     * @param successCodes 视为成功的业务码集合。
     * @param json JSON 配置。
     * @param statusCode 实际 HTTP 状态码，供业务失败分支记录。
     * @param fields 信封字段名映射，宿主按自己的服务端契约声明。
     * @param allowNullData 成功业务码下允许业务数据为空，供删除、收藏等无回传数据的写接口使用。
     */
    fun <T> parseEnvelope(
        body: String,
        dataSerializer: KSerializer<T>,
        successCodes: Set<Int> = DEFAULT_SUCCESS_CODES,
        json: Json = DuskNetwork.DEFAULT_JSON,
        statusCode: Int = 200,
        fields: DuskEnvelopeFields = DuskEnvelopeFields(),
        allowNullData: Boolean = false,
    ): DuskHttpResult<T> = decodeEnvelope(
        body, dataSerializer, successCodes, json, statusCode, fields, allowNullData, validateErrorData = true,
    )

    private fun <T> decodeEnvelope(
        body: String,
        dataSerializer: KSerializer<T>,
        successCodes: Set<Int>,
        json: Json,
        statusCode: Int,
        fields: DuskEnvelopeFields,
        allowNullData: Boolean,
        validateErrorData: Boolean,
    ): DuskHttpResult<T> {
        val root = try {
            json.parseToJsonElement(body)
        } catch (error: SerializationException) {
            return DuskHttpResult.SerializationFailure(error, body.take(MAX_RAW_BODY_CHARS))
        } catch (error: IllegalArgumentException) {
            return DuskHttpResult.SerializationFailure(error, body.take(MAX_RAW_BODY_CHARS))
        }
        val envelope = root as? JsonObject
            ?: return DuskHttpResult.SerializationFailure(
                IllegalArgumentException(
                    DuskErrorText.resolveKey("dusk_error_http_result_response_envelope_must_json_object"),
                ),
                body.take(MAX_RAW_BODY_CHARS),
            )
        val codeElement = envelope[fields.code]
            ?: return DuskHttpResult.SerializationFailure(
                IllegalArgumentException(
                    DuskErrorText.resolveKey("dusk_error_http_envelope_code_missing", fields.code),
                ),
                body.take(MAX_RAW_BODY_CHARS),
            )
        val code = (codeElement as? JsonPrimitive)?.takeUnless { it is JsonNull }?.intOrNull
            ?: return DuskHttpResult.SerializationFailure(
                IllegalArgumentException(
                    DuskErrorText.resolveKey("dusk_error_http_envelope_code_not_integer", fields.code),
                ),
                body.take(MAX_RAW_BODY_CHARS),
            )
        val message = (envelope[fields.message] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content
        // 保留既有手工入口对错误载荷的校验。声明式接口只约定成功模型，错误载荷可为另一种结构。
        val success = code in successCodes
        val dataElement = envelope[fields.data]?.takeUnless { it is JsonNull || (!success && !validateErrorData) }
        val data: T? = if (dataElement == null) {
            null
        } else {
            try {
                json.decodeFromJsonElement(dataSerializer, dataElement)
            } catch (error: SerializationException) {
                return DuskHttpResult.SerializationFailure(error, body.take(MAX_RAW_BODY_CHARS))
            } catch (error: IllegalArgumentException) {
                return DuskHttpResult.SerializationFailure(error, body.take(MAX_RAW_BODY_CHARS))
            }
        }
        return when {
            !success -> DuskHttpResult.ApiFailure(code, message, statusCode)
            data != null -> DuskHttpResult.Success(data)
            // 只有目标类型本身可空时才允许 null；否则调用方会按非空类型使用而空指针。
            allowNullData && dataSerializer.descriptor.isNullable -> {
                @Suppress("UNCHECKED_CAST")
                DuskHttpResult.Success(null as T)
            }

            else -> DuskHttpResult.ApiFailure(
                code = code,
                message = message ?: if (allowNullData) {
                    DuskErrorText.resolveKey(NULL_DATA_FOR_NON_NULL_KEY)
                } else {
                    DuskErrorText.resolveKey("dusk_error_http_missing_business_data")
                },
                statusCode = statusCode,
            )
        }
    }

    /**
     * 执行一次同步 HTTP 请求并分类结果。
     *
     * 阻塞读写全部切换到 [ioDispatcher]；取消协程不会中断已提交的阻塞调用，
     * 需要可取消的流式请求请使用 `DuskSseClient`、`DuskWebSocketClient` 或 `DuskFileTransfer`。
     */
    suspend fun <T> execute(
        callFactory: Call.Factory,
        request: Request,
        dataSerializer: KSerializer<T>,
        successCodes: Set<Int> = DEFAULT_SUCCESS_CODES,
        json: Json = DuskNetwork.DEFAULT_JSON,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        fields: DuskEnvelopeFields = DuskEnvelopeFields(),
        allowNullData: Boolean = false,
    ): DuskHttpResult<T> = withContext(ioDispatcher) {
        val result: DuskHttpResult<T> = try {
            callFactory.newCall(request).execute().use { response ->
                classify(response.code, response.body.string(), dataSerializer, successCodes, json, fields, allowNullData)
            }
        } catch (error: IOException) {
            DuskHttpResult.NetworkFailure(error)
        }
        DuskNetworkRuntime.report(result)
        result
    }

    /** 两种请求入口在读取响应后共用状态码判断、错误信封回退和业务数据解码。 */
    internal fun <T> classify(
        status: Int,
        body: String,
        serializer: KSerializer<T>,
        successCodes: Set<Int>,
        json: Json,
        fields: DuskEnvelopeFields,
        allowNullData: Boolean,
        validateErrorData: Boolean = true,
    ): DuskHttpResult<T> {
        if (status in 200..299) {
            return decodeEnvelope(body, serializer, successCodes, json, status, fields, allowNullData, validateErrorData)
        }
        val envelope = try {
            json.parseToJsonElement(body) as? JsonObject
        } catch (_: IllegalArgumentException) {
            null
        }
        val code = (envelope?.get(fields.code) as? JsonPrimitive)?.intOrNull
        val message = (envelope?.get(fields.message) as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content
        return DuskHttpResult.ApiFailure(
            code ?: status,
            message ?: DuskErrorText.resolveKey("dusk_error_http_result_http_status_code", status),
            status,
        )
    }
}
