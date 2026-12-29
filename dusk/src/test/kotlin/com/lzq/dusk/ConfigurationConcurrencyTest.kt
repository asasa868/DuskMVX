/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29
 * @version 2.12.0
 * @description: 配置冻结与并发注册表回归测试
 *
 * 覆盖并发构建与安装、可变集合防御性复制、构建后修改隔离、安装后修改不影响运行时，
 * 以及 DI、URI 路由、默认插件表与页面注册表的并发读写安全。
 */
package com.lzq.dusk

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.auth.credential.DuskAuthConfig
import com.lzq.dusk.auth.credential.DuskAuthenticator
import com.lzq.dusk.camera.config.DuskCameraConfig
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.di.DuskDI
import com.lzq.dusk.core.plugin.DuskCapabilityResetRegistry
import com.lzq.dusk.core.plugin.DuskConfiguration
import com.lzq.dusk.core.plugin.DuskDefaultPlugins
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.PluginSource
import com.lzq.dusk.core.plugin.builtin.CrashConfig
import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.core.plugin.builtin.DuskUncaughtExceptionHandler
import com.lzq.dusk.core.plugin.builtin.LogLevel
import com.lzq.dusk.core.plugin.builtin.LoggingConfig
import com.lzq.dusk.core.plugin.builtin.LoggingPlugin
import com.lzq.dusk.core.system.DuskUriRouter
import com.lzq.dusk.core.system.DuskUriRouters
import com.lzq.dusk.debug.plugin.DebugConfig
import com.lzq.dusk.debug.plugin.DebugRuntime
import com.lzq.dusk.media.config.DuskMediaConfig
import com.lzq.dusk.navigation.config.DuskNavigationConfig
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.navigation.deeplink.DuskDeepLink
import com.lzq.dusk.navigation.payload.DuskRouteRegistry
import com.lzq.dusk.navigation.route.DuskRoute
import com.lzq.dusk.network.failover.DuskFailoverFailure
import com.lzq.dusk.network.failover.DuskFailoverPolicy
import com.lzq.dusk.network.http.DuskNetwork
import com.lzq.dusk.network.http.DuskNetworkRuntime
import com.lzq.dusk.push.plugin.PushConfig
import com.lzq.dusk.storage.plugin.StorageConfig
import com.lzq.dusk.support.TestPluginContext
import com.lzq.dusk.telemetry.event.DuskAnalyticsSink
import com.lzq.dusk.telemetry.event.DuskTelemetryEvent
import com.lzq.dusk.telemetry.jank.DEBUG_TOOLS
import com.lzq.dusk.telemetry.plugin.TelemetryConfig
import com.lzq.dusk.telemetry.plugin.TelemetryRuntime
import com.lzq.dusk.telemetry.plugin.TelemetryState
import com.lzq.dusk.webview.core.WebViewConfig
import com.lzq.dusk.work.runtime.WorkConfig
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ConfigurationConcurrencyTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskDefaultPlugins.reset()
        DuskUriRouters.reset()
        DuskNetworkRuntime.reset()
        DuskNavigationRuntime.reset()
        DebugRuntime.reset()
        TelemetryRuntime.reset()
        DuskCapabilityResetRegistry.resetAll()
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        DebugRuntime.reset()
        TelemetryRuntime.reset()
        DuskNavigationRuntime.reset()
        DuskNetworkRuntime.reset()
        DuskUriRouters.reset()
        DuskDefaultPlugins.reset()
        DuskCapabilityResetRegistry.resetAll()
        DuskContainer.reset()
    }

    @Test
    fun configurationBuildsAreIsolatedAcrossThreads() {
        val executor = Executors.newFixedThreadPool(THREADS)
        val start = CountDownLatch(1)
        try {
            val futures = (0 until BUILD_COUNT).map { index ->
                executor.submit<DuskConfiguration> {
                    start.await()
                    DuskConfiguration.Builder().apply {
                        autoInstallDefaults = false
                        install(TestPlugin("plugin-$index")) { marker = index }
                    }.build()
                }
            }
            start.countDown()

            futures.forEachIndexed { index, future ->
                val configuration = future.get(10, TimeUnit.SECONDS)
                assertEquals(listOf("plugin-$index"), configuration.pluginIds())
                assertEquals(PluginSource.HOST_CUSTOM, configuration.sourceOf("plugin-$index"))
            }
        } finally {
            shutdown(executor)
        }
    }

    @Test
    fun changingBuilderAfterBuildDoesNotChangeFrozenConfiguration() {
        val builder = DuskConfiguration.Builder().apply {
            autoInstallDefaults = false
            install(TestPlugin("first"))
        }
        val built = builder.build()

        builder.install(TestPlugin("second"))

        assertEquals(listOf("first"), built.pluginIds())
        assertEquals(PluginSource.HOST_CUSTOM, built.sourceOf("first"))
        assertEquals(null, built.sourceOf("second"))
    }

    @Test
    fun networkBuilderSnapshotsPrimitiveAndCollectionConfiguration() {
        val interceptor = object : Interceptor {
            override fun intercept(chain: Interceptor.Chain) = chain.proceed(chain.request())
        }
        val successCodes = mutableSetOf(0, 200)
        val interceptors = mutableListOf(interceptor)
        val backupUrls = mutableListOf("https://backup.example.com/")
        val failureTypes = mutableSetOf(DuskFailoverFailure.CONNECT, DuskFailoverFailure.TIMEOUT)
        val builder = DuskNetwork.builder()
            .baseUrl("https://primary.example.com")
            .successCodes(successCodes)
            .addInterceptor(interceptor)
            .failover(DuskFailoverPolicy(backupUrls, failureTypes))

        val network = builder.build()
        val builtBeforeMutation = network.configuration
        successCodes.clear()
        interceptors.clear()
        backupUrls += "https://later.example.com/"
        failureTypes.clear()
        builder.baseUrl("https://changed.example.com")

        assertEquals("https://primary.example.com", builtBeforeMutation.baseUrl)
        assertEquals(setOf(0, 200), builtBeforeMutation.successCodes)
        assertEquals(listOf(interceptor), builtBeforeMutation.interceptors)
        assertEquals(listOf("https://backup.example.com/"), builtBeforeMutation.failover?.backupBaseUrls)
        assertEquals(
            setOf(DuskFailoverFailure.CONNECT, DuskFailoverFailure.TIMEOUT),
            builtBeforeMutation.failover?.failureTypes,
        )
    }

    @Test
    fun publicPluginConfigsSnapshotMutableCollections() {
        val allowedAuthenticatorSet = mutableSetOf(DuskAuthenticator.DEVICE_CREDENTIAL)
        val authConfig = DuskAuthConfig().apply {
            allowedAuthenticators = allowedAuthenticatorSet
            biometricTitle = "原始标题"
        }
        val authOptions = authConfig.snapshot()
        allowedAuthenticatorSet.clear()
        authConfig.biometricTitle = "修改标题"
        assertTrue(authOptions.allowDeviceCredential)
        assertEquals("原始标题", authOptions.biometricTitle)

        val cameraConfig = DuskCameraConfig().apply { photoQuality = 80 }
        val cameraOptions = cameraConfig.snapshot()
        cameraConfig.photoQuality = 100
        assertEquals(80, cameraOptions.photoQuality)

        val mediaConfig = DuskMediaConfig().apply {
            cacheBytes = 4_096L
            handleAudioFocus = false
        }
        val mediaOptions = mediaConfig.snapshot(application)
        mediaConfig.cacheBytes = 8_192L
        mediaConfig.handleAudioFocus = true
        assertEquals(4_096L, mediaOptions.cacheBytes)
        assertFalse(mediaOptions.handleAudioFocus)

        val workConfig = WorkConfig().apply {
            maxDownloadRetries = 1
            notificationChannelId = "before"
        }
        val workOptions = workConfig.snapshot()
        workConfig.maxDownloadRetries = 5
        workConfig.notificationChannelId = "after"
        assertEquals(1, workOptions.maxDownloadRetries)
        assertEquals("before", workOptions.notificationChannelId)

        val storageConfig = StorageConfig().apply { autoCloseTimeoutMillis = 123L }
        val storageOptions = storageConfig.snapshot(enforceSafety = true)
        storageConfig.autoCloseTimeoutMillis = 999L
        assertEquals(123L, storageOptions.autoCloseTimeoutMillis)

        val deepLinks = mutableListOf(
            DuskDeepLink("dusk", "example.com", "/before") { null },
        )
        val whitelist = mutableSetOf("before.example.com")
        val navigationConfig = DuskNavigationConfig().apply {
            this.deepLinks = deepLinks
            h5Whitelist = whitelist
        }
        val navigationOptions = navigationConfig.snapshot()
        deepLinks.clear()
        whitelist.clear()
        navigationConfig.deepLinks = emptyList()
        navigationConfig.h5Whitelist = emptySet()
        assertEquals(1, navigationOptions.deepLinks.size)
        assertEquals(setOf("before.example.com"), navigationOptions.h5Whitelist)

        val webViewSchemes = mutableSetOf("https")
        val webViewConfig = WebViewConfig().apply { allowedSchemes = webViewSchemes }
        val webViewPolicy = webViewConfig.snapshot()
        webViewSchemes += "http"
        webViewConfig.allowedSchemes = mutableSetOf("http")
        assertEquals(setOf("https"), webViewPolicy.allowedSchemes)

        val pushConfig = PushConfig().apply {
            enabled = true
            autoRouteClicks = true
        }
        val pushOptions = pushConfig.snapshot()
        pushConfig.enabled = false
        pushConfig.autoRouteClicks = false
        assertEquals(true, pushOptions.enabled)
        assertTrue(pushOptions.autoRouteClicks)
    }

    @Test
    fun telemetryInstallCopiesConfigAndSinkList() {
        val received = Collections.synchronizedList(mutableListOf<DuskTelemetryEvent>())
        val sink = DuskAnalyticsSink { received += it }
        val config = TelemetryConfig().apply {
            enabled = true
            consent = true
            jankStatsEnabled = false
            sinks.add(sink)
        }
        val state = TelemetryState()

        state.install(application, config, { null }, { false })
        config.enabled = false
        config.consent = false
        config.sinks.clear()
        runBlocking {
            state.track("after-install", mapOf("source" to "config-mutation"))
            state.awaitIdle()
        }
        state.reset()

        assertEquals(1, received.size)
        assertEquals("after-install", received.single().name)
        assertEquals("config-mutation", received.single().properties["source"])
    }

    @Test
    fun debugInstallCopiesLimitsBeforeCallerMutatesConfig() {
        assertTrue("debug 单元测试必须运行在调试工具变体", DEBUG_TOOLS)
        val container = DuskContainer().apply { isDebug = true }
        val config = DebugConfig().apply {
            enabled = true
            captureLimit = 17
            captureBodyPreviewBytes = 256
        }

        DebugRuntime.install(container, config)
        config.enabled = false
        config.captureLimit = 9_999
        config.captureBodyPreviewBytes = 65_536

        val status = DebugRuntime.bufferStatus()
        DebugRuntime.reset()
        assertEquals(17, status.capacity)
        assertEquals(256, status.previewLimit)
    }

    @Test
    fun crashConfigIsFrozenWhenHandlerIsInstalled() {
        val calls = mutableListOf<String>()
        val config = CrashConfig().apply {
            enabled = true
            directory = tempFolder.root
            chainPreviousHandler = true
            listener = { _, _ -> calls += "installed" }
        }
        val handler = DuskUncaughtExceptionHandler(
            config,
            Thread.UncaughtExceptionHandler { _, _ -> calls += "previous" },
        )
        config.chainPreviousHandler = false
        config.directory = null
        config.listener = { _, _ -> calls += "mutated" }

        handler.uncaughtException(Thread.currentThread(), IllegalStateException("crash"))

        assertEquals(listOf("installed", "previous"), calls)
        assertTrue(tempFolder.root.listFiles().orEmpty().any { it.isFile })
    }

    @Test
    fun loggingFileSinkSnapshotsFileConfigAtInstall() {
        val config = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            minLevel = LogLevel.DEBUG
            file {
                enabled = true
                directory = tempFolder.root
                minLevel = LogLevel.ERROR
                prefix = "before"
                saveDays = 7
            }
        }
        val container = DuskContainer()
        DuskContainer.replaceForTesting(container)
        LoggingPlugin.install(TestPluginContext(application, container), config)
        val state = requireNotNull(container.logState)
        config.file.minLevel = LogLevel.DEBUG
        config.file.prefix = "after"
        config.file.enabled = false

        DuskLog.i("below original file threshold")
        DuskLog.e("kept file event")
        state.close()
        runBlocking { state.awaitClosed() }

        val files = tempFolder.root.listFiles().orEmpty().filter { it.isFile }
        assertEquals(1, files.size)
        assertTrue("文件名应沿用安装时前缀", files.single().name.startsWith("before-"))
        val text = files.single().readText()
        assertTrue(text.contains("kept file event"))
        assertFalse(text.contains("below original file threshold"))
    }

    @Test
    fun diConcurrentReadsWritesAndRemovalsRemainConsistent() {
        val di = DuskDI()
        val executor = Executors.newFixedThreadPool(THREADS)
        val start = CountDownLatch(1)
        try {
            val futures = (0 until THREADS).map { worker ->
                executor.submit {
                    start.await()
                    val tag = "worker-$worker"
                    repeat(150) { index ->
                        when (index % 3) {
                            0 -> di.put(String::class, "$worker-$index", tag)
                            1 -> di.findOrNull(String::class, tag)
                            else -> di.remove(String::class, tag)
                        }
                    }
                }
            }
            start.countDown()
            futures.forEach { it.get(15, TimeUnit.SECONDS) }
        } finally {
            shutdown(executor)
        }

        assertTrue(di.size() <= THREADS)
        di.clearAll()
        assertEquals(0, di.size())
    }

    @Test
    fun uriRouterRegistrySupportsConcurrentRegisterUnregisterAndRoute() {
        val terminal = DuskUriRouter { true }
        val executor = Executors.newFixedThreadPool(THREADS)
        val start = CountDownLatch(1)
        try {
            val futures = (0 until THREADS).map {
                executor.submit {
                    start.await()
                    val router = DuskUriRouter { false }
                    repeat(80) {
                        DuskUriRouters.register(router)
                        DuskUriRouters.route("dusk://article/$it")
                        DuskUriRouters.unregister(router)
                    }
                }
            }
            start.countDown()
            futures.forEach { it.get(15, TimeUnit.SECONDS) }
        } finally {
            shutdown(executor)
        }

        DuskUriRouters.register(terminal)
        assertTrue(DuskUriRouters.route("dusk://article/final"))
        DuskUriRouters.unregister(terminal)
        assertFalse(DuskUriRouters.route("dusk://article/after-reset"))
    }

    @Test
    fun defaultPluginRegistryConcurrentUpdatesKeepUniqueSnapshots() {
        val plugin = TestPlugin("concurrency-plugin")
        val executor = Executors.newFixedThreadPool(THREADS)
        val start = CountDownLatch(1)
        val failure = AtomicReference<Throwable?>()
        try {
            val writers = (0 until THREADS).map { worker ->
                executor.submit {
                    try {
                        start.await()
                        repeat(60) { index ->
                            if ((worker + index) % 2 == 0) {
                                DuskDefaultPlugins.register(plugin)
                            } else {
                                DuskDefaultPlugins.unregister(plugin.id)
                            }
                            val ids = DuskDefaultPlugins.plugins.map { it.id }
                            check(ids.size == ids.toSet().size) { "默认插件表出现重复标识" }
                        }
                    } catch (error: Throwable) {
                        failure.compareAndSet(null, error)
                    }
                }
            }
            start.countDown()
            writers.forEach { it.get(15, TimeUnit.SECONDS) }
        } finally {
            shutdown(executor)
        }

        failure.get()?.let { throw it }
        DuskDefaultPlugins.reset()
        assertFalse(DuskDefaultPlugins.plugins.any { it.id == plugin.id })
    }

    @Test
    fun routeRegistryConcurrentRegisterAndReadRemainSafe() {
        val registry = DuskRouteRegistry()
        val executor = Executors.newFixedThreadPool(THREADS)
        val start = CountDownLatch(1)
        val failures = AtomicInteger(0)
        try {
            val futures = (0 until THREADS).map { worker ->
                executor.submit {
                    start.await()
                    val page = "page-$worker"
                    repeat(150) { index ->
                        if (index % 2 == 0) {
                            registry.register(page) { TestRoute(worker) }
                            if (!registry.contains(page)) failures.incrementAndGet()
                        } else {
                            registry.unregister(page)
                        }
                    }
                }
            }
            start.countDown()
            futures.forEach { it.get(15, TimeUnit.SECONDS) }
        } finally {
            shutdown(executor)
        }

        assertEquals(0, failures.get())
        (0 until THREADS).forEach { registry.unregister("page-$it") }
    }

    private fun shutdown(executor: java.util.concurrent.ExecutorService) {
        executor.shutdownNow()
        assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS))
    }

    private class TestPlugin(
        override val id: String,
    ) : DuskPlugin<TestPluginConfig> {
        override val dependencies: Set<String> = emptySet()

        override fun createConfig(): TestPluginConfig = TestPluginConfig()

        override fun install(context: DuskPluginContext, config: TestPluginConfig) = Unit
    }

    private class TestPluginConfig {
        var marker: Int = -1
    }

    private data class TestRoute(val value: Int) : DuskRoute

    private companion object {
        const val THREADS = 6
        const val BUILD_COUNT = 48
    }
}
