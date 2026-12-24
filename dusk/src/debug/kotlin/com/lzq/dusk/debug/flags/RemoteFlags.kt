/**
 * @projectName com.lzq.dusk.debug.flags
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:08
 * @version 2.7.0
 * @description: 调试环境远端灰度
 *
 * 缓存规则而非用户命中值，切换账号时以新标识重新分桶。
 */
package com.lzq.dusk.debug.flags

import com.lzq.dusk.core.state.FeatureFlagSource
import com.lzq.dusk.core.state.FeatureFlagStore
import com.lzq.dusk.core.state.FeatureFlags
import com.lzq.dusk.debug.DuskDebug
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** 拉取结果与生效值分开观察，失败时可区分缓存命中和默认值。 */
enum class FlagOrigin { DEFAULTS, CACHE, REMOTE, REMOTE_UNSAVED }

@Serializable
private data class Rule(val value: String, val percent: Int = 100)

/**
 * 每个环境使用独立缓存，标识仅在本地分桶。只允许加密连接和本机测试服务。
 *
 * 远端失败时 [fetch] 会回退到缓存或默认值并正常返回，因此 [FeatureFlags.refresh] 视为刷新成功、
 * 也会推进 `lastRefreshAtMillis`；实际来源请看 [origin]。
 */
class RemoteFlags(
    private val endpoint: HttpUrl,
    private val subject: String,
    defaults: Map<String, String>,
    private val store: FeatureFlagStore,
    client: OkHttpClient = OkHttpClient(),
) {
    private val local = defaults.toMap()
    private val http = client.newBuilder().followRedirects(false).callTimeout(10, TimeUnit.SECONDS).build()
    private val selected = MutableStateFlow(FlagOrigin.DEFAULTS)
    val origin = selected.asStateFlow()
    val flags = FeatureFlags(local, source = FeatureFlagSource { fetch() })

    init {
        require(subject.isNotBlank())
        require(endpoint.isHttps || endpoint.host in setOf("localhost", "127.0.0.1", "::1"))
    }

    private fun evaluate(raw: String): Map<String, String> {
        val rules = Json.decodeFromString<Map<String, Rule>>(raw)
        val result = local.toMutableMap()
        for ((key, rule) in rules) {
            require(key in local && rule.percent in 0..100)
            val digest = MessageDigest.getInstance("SHA-256").digest((key + "\u0000" + subject).toByteArray())
            val bucket = (ByteBuffer.wrap(digest).int.toLong() and 0xffffffffL) % 100
            if (bucket < rule.percent) result[key] = rule.value
        }
        return result
    }

    private suspend fun fetch(): Map<String, String> = withContext(Dispatchers.IO) {
        check(DuskDebug.enabled)
        val raw = try {
            http.newCall(Request.Builder().url(endpoint).build()).execute().use { response ->
                check(response.isSuccessful)
                val source = response.body.source()
                require(!source.request(65_537))
                source.readUtf8()
            }.also { evaluate(it) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            val cached = try {
                store.read()["rules"]?.takeIf { it.length <= 65_536 }?.let(::evaluate)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            selected.value = if (cached == null) FlagOrigin.DEFAULTS else FlagOrigin.CACHE
            return@withContext cached ?: local
        }
        currentCoroutineContext().ensureActive()
        check(DuskDebug.enabled)
        selected.value = try {
            store.write(mapOf("rules" to raw))
            FlagOrigin.REMOTE
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            FlagOrigin.REMOTE_UNSAVED
        }
        evaluate(raw)
    }
}
