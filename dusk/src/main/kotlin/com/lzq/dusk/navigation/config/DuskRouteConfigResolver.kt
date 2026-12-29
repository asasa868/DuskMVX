/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:05
 * @version 2.2.0
 * @description: 路由配置三级合并
 *
 * 每级独立解码与语义校验：远端版本不低于缓存版本才采纳；任何一级失败都只记录原因，
 * 由下一级顶上，绝不向调用方抛出，保证启动链路与页面解析不被远端配置拖垮。
 */
package com.lzq.dusk.navigation.config

import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

/** 一次刷新的结果。 */
internal class DuskRouteConfigResolution(
    val config: DuskRouteConfig,
    val state: DuskRouteConfigState,
)

/** 执行「远端 > 缓存 > 默认」的合并。 */
internal class DuskRouteConfigResolver(
    private val source: DuskRouteConfigSource?,
    private val cache: KeyValueStore?,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /**
     * 拉取并合并配置。
     *
     * @return 生效配置与其来源状态；只有协程取消会向上传播。
     */
    suspend fun refresh(): DuskRouteConfigResolution {
        var error: String? = null
        val cached = loadCached().also { if (it.error != null) error = it.error }

        val remote = loadRemote().also { if (it.error != null) error = it.error }
        val remoteConfig = remote.config
        val cachedConfig = cached.config

        if (remoteConfig != null && (cachedConfig == null || remoteConfig.version >= cachedConfig.version)) {
            cacheRemote(remote.raw)?.let { error = it }
            return DuskRouteConfigResolution(
                config = remoteConfig,
                state = DuskRouteConfigState(DuskRouteConfigOrigin.REMOTE, clock(), error),
            )
        }
        if (remoteConfig != null && cachedConfig != null) {
            error = DuskErrorText.resolveKey(
                "dusk_error_route_config_remote_version_lower",
                remoteConfig.version,
                cachedConfig.version,
            )
        }
        if (cachedConfig != null) {
            return DuskRouteConfigResolution(
                config = cachedConfig,
                state = DuskRouteConfigState(DuskRouteConfigOrigin.CACHE, clock(), error),
            )
        }
        return DuskRouteConfigResolution(
            config = DuskRouteConfig(version = 0),
            state = DuskRouteConfigState(DuskRouteConfigOrigin.DEFAULT, clock(), error),
        )
    }

    private class Level(val config: DuskRouteConfig?, val raw: String?, val error: String?)

    private suspend fun loadCached(): Level {
        val store = cache ?: return Level(null, null, null)
        val raw = try {
            store.read(CACHE_KEY)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            return Level(
                null,
                null,
                DuskErrorText.resolveKey(
                    "dusk_error_route_config_failed_read_route_configuration_cache",
                    error.message ?: error::class.simpleName,
                ),
            )
        }
        if (raw == null) return Level(null, null, null)
        val decoded = decode(raw, "缓存")
        return if (decoded == null) {
            Level(null, raw, DuskErrorText.resolveKey("dusk_error_route_config_cache_invalid"))
        } else {
            Level(decoded, raw, null)
        }
    }

    private suspend fun loadRemote(): Level {
        val current = source ?: return Level(null, null, null)
        val raw = try {
            current.fetch()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            return Level(
                null,
                null,
                DuskErrorText.resolveKey(
                    "dusk_error_route_config_failed_fetch_remote_route_configuration",
                    error.message ?: error::class.simpleName,
                ),
            )
        }
        if (raw == null) {
            return Level(
                null,
                null,
                DuskErrorText.resolveKey("dusk_error_route_config_remote_route_configuration_empty"),
            )
        }
        val decoded = decode(raw, "远端")
        return if (decoded == null) {
            Level(null, raw, DuskErrorText.resolveKey("dusk_error_route_config_remote_invalid"))
        } else {
            Level(decoded, raw, null)
        }
    }

    private fun decode(raw: String, label: String): DuskRouteConfig? {
        val config = try {
            json.decodeFromString(DuskRouteConfig.serializer(), raw)
        } catch (error: Throwable) {
            return null
        }
        if (DuskRouteConfigValidator.validate(config) != null) return null
        return config
    }

    /** 远端配置成功后尽力写回缓存，写入失败只记录原因。 */
    private suspend fun cacheRemote(raw: String?): String? {
        val store = cache ?: return null
        if (raw == null) return null
        return try {
            store.write(CACHE_KEY, raw)
            null
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            DuskErrorText.resolveKey(
                "dusk_error_route_config_failed_write_route_configuration_cache",
                error.message ?: error::class.simpleName,
            )
        }
    }

    private companion object {
        const val CACHE_KEY = "dusk.navigation.route_config"

        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
    }
}
