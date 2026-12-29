/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 09:20
 * @version 2.1.0
 * @description: 多来源功能开关
 *
 * 合并顺序为「调试覆盖 > 远端 > 本地缓存 > 默认值」，远端失败时保留当前生效值与缓存，
 * 持久化由宿主通过 [FeatureFlagStore] 提供，`core` 不依赖任何存储实现。
 */
package com.lzq.dusk.core.state

import androidx.annotation.AnyThread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.util.DuskClock

/** 宿主提供的开关持久化边界；`storage` 包提供 `KeyValueStore` 适配实现。 */
interface FeatureFlagStore {
    /** 读取上次缓存的开关快照，失败时抛出异常。 */
    suspend fun read(): Map<String, String>

    /** 覆盖写入开关快照，失败时抛出异常。 */
    suspend fun write(values: Map<String, String>)
}

/** 远端开关配置来源，失败时由 [FeatureFlags] 保留既有值。 */
fun interface FeatureFlagSource {
    /** 拉取远端配置，失败时抛出异常。 */
    suspend fun fetch(): Map<String, String>
}

/**
 * 功能开关中心。
 *
 * 生效值按「调试覆盖 > 远端 > 本地缓存 > 默认值」合并，通过 [values] 暴露；
 * 远端来源抛异常时刷新返回失败结果，不会回退或清空已生效的值。
 * 来源正常返回即视为一次成功刷新；来源实现内部自行回退（如调试远端灰度）
 * 时，[lastRefreshAtMillis] 记录的是刷新完成时间，来源状态请观察来源自身暴露的信息。
 *
 * @param defaults 内置默认值，优先级最低。
 * @param store 本地缓存边界，为空时不做持久化。
 * @param source 远端配置来源，为空时 [refresh] 直接成功返回。
 * @param clock 时间读取实现，用于记录最近一次成功刷新的时间。
 */
@AnyThread
class FeatureFlags(
    private val defaults: Map<String, String> = emptyMap(),
    private val store: FeatureFlagStore? = null,
    private val source: FeatureFlagSource? = null,
    private val clock: DuskClock = DuskContainer.current().clock,
) {
    private val gate = Any()
    private val overrides = LinkedHashMap<String, String>()
    private var cached: Map<String, String> = emptyMap()
    private var remote: Map<String, String> = emptyMap()
    private val stateFlow = MutableStateFlow(defaults.toMap())

    @Volatile
    private var lastRefreshAt: Long? = null

    /** 当前生效的开关快照。 */
    val values: StateFlow<Map<String, String>> = stateFlow.asStateFlow()

    /** 返回当前调试覆盖的副本，供诊断导出使用。 */
    internal fun overrideSnapshot(): Map<String, String> = synchronized(gate) { overrides.toMap() }

    /**
     * 读取布尔开关。
     *
     * @param key 开关名。
     * @param default 开关缺失或取值不是合法布尔文本时返回的默认值。
     */
    fun boolean(key: String, default: Boolean = false): Boolean =
        values.value[key]?.toBooleanStrictOrNull() ?: default

    /**
     * 读取文本开关。
     *
     * @param key 开关名。
     * @param default 开关缺失时返回的默认值。
     */
    fun string(key: String, default: String? = null): String? = values.value[key] ?: default

    /**
     * 设置调试覆盖，优先级最高。
     *
     * @param key 开关名，不得为空白。
     * @param value 覆盖值，传空值表示清除覆盖并回落到下层来源。
     * @throws IllegalArgumentException 开关名为空白时抛出。
     */
    fun override(key: String, value: String?) {
        require(key.isNotBlank()) {
            DuskErrorText.resolveKey("dusk_error_feature_flag_key_required")
        }
        synchronized(gate) {
            if (value == null) overrides.remove(key) else overrides[key] = value
            publishLocked()
        }
    }

    /**
     * 启动加载：先读本地缓存，再尝试拉取远端。
     *
     * 远端失败不会抛出，也不会改变已生效的值；如需感知失败请直接调用 [refresh]。
     * 本地缓存读取失败会原样抛出。
     */
    suspend fun load() {
        val cachedValues = store?.read()
        if (cachedValues != null) {
            synchronized(gate) {
                cached = cachedValues
                publishLocked()
            }
        }
        refresh()
    }

    /**
     * 拉取远端配置并覆盖当前生效值。
     *
     * 来源正常返回时立即生效并尝试写入本地缓存；来源抛异常时保留当前值与缓存并返回失败结果。
     * 来源返回值即最终生效的远端层，本类不区分其内部是否发生过回退。
     *
     * @return 拉取与持久化均成功时为成功；来源抛异常或缓存写入失败时为失败；
     * 未配置远端来源时视为成功且不更新 [lastRefreshAtMillis]。
     */
    suspend fun refresh(): Result<Unit> {
        val remoteSource = source ?: return Result.success(Unit)
        val fetched = try {
            remoteSource.fetch()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            return Result.failure(error)
        }
        synchronized(gate) {
            remote = fetched
            lastRefreshAt = clock.nowMillis()
            publishLocked()
        }

        val persistence = store ?: return Result.success(Unit)
        return try {
            persistence.write(fetched)
            Result.success(Unit)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Result.failure(error)
        }
    }

    /**
     * 返回最近一次成功完成刷新（来源正常返回）的毫秒时间，从未成功刷新或未配置来源时为空。
     *
     * 该时间不保证远端命中：来源内部回退到缓存或默认值时仍会向前推进。
     */
    fun lastRefreshAtMillis(): Long? = lastRefreshAt

    /** 在持有 [gate] 时按优先级合并四层来源并发布，保证并发更新不会用旧快照覆盖新快照。 */
    private fun publishLocked() {
        stateFlow.value = buildMap {
            putAll(defaults)
            putAll(cached)
            putAll(remote)
            putAll(overrides)
        }
    }
}
