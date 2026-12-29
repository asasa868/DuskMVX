/**
 * @projectName com.lzq.dusk.network.http
 * @author Lzq
 * @date : Created by Lzq on 2026/12/25
 * @version 2.11.2
 * @description: 强类型信封调用适配器
 *
 * 复用服务声明生成的调用，保留原有容灾、调试、取消与连接管理。
 */
package com.lzq.dusk.network.http

import com.lzq.dusk.core.i18n.DuskErrorText
import java.io.IOException
import java.lang.invoke.MethodType
import java.lang.reflect.Method
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.util.concurrent.ConcurrentHashMap
import kotlin.metadata.KmType
import kotlin.metadata.isNullable
import kotlin.metadata.jvm.JvmMethodSignature
import kotlin.metadata.jvm.KotlinClassMetadata
import kotlin.metadata.jvm.signature
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializer
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.CallAdapter
import retrofit2.Callback
import retrofit2.Invocation
import retrofit2.Response
import retrofit2.Retrofit

/** 挂起方法也会先转换为调用类型，普通业务返回值交还给后续工厂。 */
internal class DuskResultCallAdapterFactory(private val options: DuskNetworkOptions) : CallAdapter.Factory() {
    private val signatures = ConcurrentHashMap<Class<*>, Map<JvmMethodSignature, KmType>>()

    override fun get(returnType: Type, annotations: Array<Annotation>, retrofit: Retrofit): CallAdapter<*, *>? {
        if (returnType !is ParameterizedType || returnType.rawType != Call::class.java) return null
        val result = getParameterUpperBound(0, returnType)
        if (getRawType(result) != DuskHttpResult::class.java) return null
        require(result is ParameterizedType) {
            DuskErrorText.resolveKey("dusk_error_network_concrete_business_type_required")
        }
        val dataType = getParameterUpperBound(0, result)
        return ResultAdapter(options) { method ->
            val descriptor = MethodType.methodType(method.returnType, method.parameterTypes.toList()).toMethodDescriptorString()
            val types = signatures.computeIfAbsent(method.declaringClass) { service ->
                val metadata = requireNotNull(service.getAnnotation(Metadata::class.java)) {
                    DuskErrorText.resolveKey("dusk_error_network_kotlin_metadata_required", service)
                }
                val declaration = KotlinClassMetadata.readLenient(metadata) as KotlinClassMetadata.Class
                declaration.kmClass.functions.mapNotNull { function ->
                    function.signature?.let { it to function.returnType }
                }.toMap()
            }
            val type = requireNotNull(types[JvmMethodSignature(method.name, descriptor)]) {
                DuskErrorText.resolveKey("dusk_error_network_return_type_unreadable", method)
            }
            val envelope = if (method.returnType == Call::class.java) type.argument(0) else type
            try {
                decoder(dataType, envelope.argument(0))
            } catch (error: IllegalArgumentException) {
                throw IllegalArgumentException(
                    DuskErrorText.resolveKey("dusk_error_network_business_type_unresolved", method, dataType),
                    error,
                )
            }
        }
    }

    private fun KmType.argument(index: Int): KmType =
        requireNotNull(arguments.getOrNull(index)?.type) {
            DuskErrorText.resolveKey("dusk_error_network_concrete_generic_signature_required")
        }

    // 类名和类型实参以 Retrofit 的运行时签名为准，避免按元数据中的名称加载混淆后的类。
    @OptIn(ExperimentalSerializationApi::class)
    private fun decoder(type: Type, declaration: KmType): KSerializer<Any?> {
        val arguments = if (type is ParameterizedType) {
            type.actualTypeArguments.indices.map { index ->
                decoder(getParameterUpperBound(index, type), declaration.argument(index))
            }
        } else emptyList()
        require(arguments.size == declaration.arguments.size) {
            DuskErrorText.resolveKey("dusk_error_network_generic_signature_unsupported")
        }
        return serializer(getRawType(type).kotlin, arguments, declaration.isNullable)
    }
}

/** 每个服务方法缓存自己的序列化器，首调时用实际调用信息区分重载。 */
private class ResultAdapter(
    private val options: DuskNetworkOptions,
    private val resolve: (Method) -> KSerializer<Any?>,
) : CallAdapter<ResponseBody, Call<DuskHttpResult<Any?>>> {
    @Volatile
    private var cached: KSerializer<Any?>? = null

    override fun responseType(): Type = ResponseBody::class.java

    override fun adapt(call: Call<ResponseBody>): Call<DuskHttpResult<Any?>> {
        val decoder = cached ?: run {
            val method = requireNotNull(call.request().tag(Invocation::class.java)) {
                DuskErrorText.resolveKey("dusk_error_network_service_call_missing")
            }.method()
            resolve(method).also { cached = it }
        }
        return ResultCall(call, options, decoder)
    }
}

/** 传输、业务和解码失败均放入结果，只有取消或调用本身出错才走异常通道。 */
private class ResultCall(
    private val delegate: Call<ResponseBody>,
    private val options: DuskNetworkOptions,
    private val decoder: KSerializer<Any?>,
) : Call<DuskHttpResult<Any?>> {
    // 底层超时也可能触发取消标志，单独记录调用方主动取消，避免误判超时。
    @Volatile
    private var cancelled = false

    override fun cancel() {
        cancelled = true
        delegate.cancel()
    }

    override fun isCanceled() = delegate.isCanceled
    override fun isExecuted() = delegate.isExecuted
    override fun request() = delegate.request()
    override fun timeout() = delegate.timeout()
    override fun clone() = ResultCall(delegate.clone(), options, decoder)

    override fun execute(): Response<DuskHttpResult<Any?>> = classify { delegate.execute() }

    override fun enqueue(callback: Callback<DuskHttpResult<Any?>>) {
        delegate.enqueue(object : Callback<ResponseBody> {
            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) = deliver { response }
            override fun onFailure(call: Call<ResponseBody>, t: Throwable) = deliver { throw t }

            private fun deliver(response: () -> Response<ResponseBody>) {
                val result = try {
                    classify(response)
                } catch (error: Exception) {
                    callback.onFailure(this@ResultCall, error)
                    return
                }
                callback.onResponse(this@ResultCall, result)
            }
        })
    }

    private inline fun classify(response: () -> Response<ResponseBody>): Response<DuskHttpResult<Any?>> {
        val result = try {
            val raw = response()
            val body = (raw.body() ?: raw.errorBody())?.use { it.string() }.orEmpty()
            DuskHttpResults.classify(
                raw.code(), body, decoder, options.successCodes, DuskNetwork.DEFAULT_JSON,
                options.envelopeFields, options.allowNullData, validateErrorData = false,
            )
        } catch (error: IOException) {
            DuskHttpResult.NetworkFailure(error)
        }
        if (cancelled) throw CancellationException(DuskErrorText.resolveKey("dusk_error_request_cancelled_2"))
        DuskNetworkRuntime.report(result)
        return Response.success(result)
    }
}
