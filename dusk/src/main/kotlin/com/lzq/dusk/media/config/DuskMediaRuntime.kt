/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 09:42
 * @version 2.3.0
 * @description: 媒体能力运行时登记表
 *
 * 插件安装只冻结配置与宿主上下文，不创建播放器与缓存；`SimpleCache` 在首次
 * 创建播放器时才实例化并在进程内保持单例，因此可用 [cacheCreations] 断言
 * 「安装后为零、首次使用才创建一次」。
 */
package com.lzq.dusk.media.config

import android.app.Application
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.lzq.dusk.core.plugin.DuskCapabilityResetRegistry
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.media.audio.DuskAudioFocusController
import com.lzq.dusk.media.player.DuskMediaException
import com.lzq.dusk.media.player.DuskPlayer
import com.lzq.dusk.media.player.ExoDuskPlayerEngine
import com.lzq.dusk.media.plugin.MediaPlugin
import java.util.concurrent.atomic.AtomicInteger

/** 媒体能力运行时登记表，仅包内与测试可见。 */
@OptIn(markerClass = [UnstableApi::class])
internal object DuskMediaRuntime {
    private val lock = Any()
    private var options: DuskMediaOptions? = null
    private var application: Application? = null
    private var cache: SimpleCache? = null
    private val creations = AtomicInteger(0)

    /** 插件是否已完成配置冻结。 */
    val isInstalled: Boolean
        get() = synchronized(lock) { options != null }

    /** 已创建的 `SimpleCache` 实例数量，安装后未使用前必须为零。 */
    val cacheCreations: Int
        get() = creations.get()

    /** 冻结插件配置，只保存上下文，不创建播放器、缓存或广播接收器。 */
    internal fun install(application: Application, options: DuskMediaOptions) {
        synchronized(lock) {
            this.application = application.applicationContext as? Application ?: application
            this.options = options
            cache?.release()
            cache = null
            creations.set(0)
            // 登记到内核重置表，测试基座重置与关闭时无需依赖媒体包即可清理本运行时。
            DuskCapabilityResetRegistry.register(RESET_KEY, ::reset)
        }
    }

    /** 返回冻结后的选项，未安装时为空。 */
    internal fun options(): DuskMediaOptions? = synchronized(lock) { options }

    /**
     * 创建一个播放器实例。
     *
     * @throws DuskMediaException 插件未安装时抛出。
     */
    fun createPlayer(): DuskPlayer {
        val host: Application
        val frozen: DuskMediaOptions
        synchronized(lock) {
            host = application ?: throw DuskMediaException.fromKey(
                DuskErrorKey("dusk_error_media_not_installed"),
            )
            frozen = options ?: throw DuskMediaException.fromKey(
                DuskErrorKey("dusk_error_media_not_installed"),
                context = host,
            )
        }
        val engine = ExoDuskPlayerEngine(host, frozen, simpleCache(host, frozen))
        var playerReference: DuskPlayer? = null
        val mainHandler = android.os.Handler(host.mainLooper)
        val audioFocus = DuskAudioFocusController(
            context = host,
            audioManager = host.getSystemService(AudioManager::class.java),
            onInterrupted = { mainHandler.post { playerReference?.pauseIfActive() } },
            handleAudioFocus = frozen.handleAudioFocus,
            handleHeadsetUnplug = frozen.pauseOnHeadsetUnplug,
        ).also { it.registerNoisyReceiver() }
        val lifecycle = if (frozen.pauseOnBackground) ProcessLifecycleOwner.get().lifecycle else null
        val player = DuskPlayer(
            engine = engine,
            audioFocusController = audioFocus,
            tickerDispatcher = DuskContainer.current().dispatchers.main,
            backgroundLifecycle = lifecycle,
        )
        playerReference = player
        return player
    }

    /** 清空登记表与缓存并移除内核重置登记项，供插件回滚与测试隔离使用；未安装时重复调用无副作用。 */
    fun reset() {
        DuskCapabilityResetRegistry.unregister(RESET_KEY)
        val previous = synchronized(lock) {
            val current = cache
            cache = null
            options = null
            application = null
            creations.set(0)
            current
        }
        val _ = runCatching { previous?.release() }
    }

    /** 进程级单例缓存；目录与容量在安装期固定，重入安全。 */
    private fun simpleCache(host: Application, frozen: DuskMediaOptions): SimpleCache = synchronized(lock) {
        cache ?: SimpleCache(
            frozen.cacheDir,
            LeastRecentlyUsedCacheEvictor(frozen.cacheBytes),
            StandaloneDatabaseProvider(host),
        ).also {
            cache = it
            creations.incrementAndGet()
        }
    }
}

/** 媒体运行时在内核重置登记表中的键。 */
private val RESET_KEY = Any()
