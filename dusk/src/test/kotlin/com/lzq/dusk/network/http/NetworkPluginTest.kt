/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 21:25
 * @version 2.0.0
 * @description: 网络内置插件冷启动与配置冻结测试
 *
 * 断言默认安装只冻结配置、零 OkHttpClient 实例化；首次取用才创建一次并复用宿主客户端工厂。
 */
package com.lzq.dusk.network.http

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.PluginSource
import com.lzq.dusk.network.failover.DuskFailoverPolicy
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import okhttp3.CookieJar
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.Retrofit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
class NetworkPluginTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskNetworkRuntime.reset()
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        DuskNetworkRuntime.reset()
        DuskContainer.reset()
    }

    private fun context(): DuskPluginContext = object : DuskPluginContext {
        override val application: Application = this@NetworkPluginTest.application
        override val container: DuskContainer = DuskContainer.current()
        override val source: PluginSource = PluginSource.DEFAULT
        override val isMainProcess: Boolean = true
        override fun onRollback(action: () -> Unit) = Unit
    }

    @Test
    fun standaloneAndInstalledDefaultsStayLazyEvenWhenRetrofitHasNoBaseUrl() {
        NetworkPlugin.install(context(), NetworkPlugin.createConfig())
        val installed = DuskNetworkRuntime.network()
        val standalone = DuskNetwork.Builder().build()

        for (network in listOf(standalone, installed, installed.newBuilder().build())) {
            with(network.configuration) {
                assertEquals("", baseUrl)
                assertEquals(DuskNetworkTimeouts(10.seconds, 20.seconds, 20.seconds, 30.seconds), timeouts)
                assertEquals(DuskNetworkLogLevel.NONE, logLevel)
                assertTrue(interceptors.isEmpty())
                assertNull(cookieJar)
                assertNull(failover)
                assertNull(clientProvider)
                assertNull(retrofitFactory)
                assertSame(Dispatchers.IO, ioDispatcher)
                assertEquals(DuskEnvelopeFields("code", "message", "data"), envelopeFields)
                assertEquals(setOf(0, 200), successCodes)
                assertFalse(allowNullData)
            }
            assertThrows(IllegalArgumentException::class.java) { network.retrofit }
            assertFalse(network.debugSnapshotIfCreated().created)
        }
        assertEquals(0, DuskNetworkRuntime.clientInitializations)
    }

    @Test
    fun bothEntryPointsAndClonesFreezeCollectionsAndPreserveOwnedClientOrder() {
        val codes = mutableSetOf(201)
        val first = Interceptor { it.proceed(it.request()) }
        val second = Interceptor { it.proceed(it.request()) }
        val jar = object : CookieJar by CookieJar.NO_COOKIES {}
        val policy = DuskFailoverPolicy(listOf("https://backup.example.com/"))
        val limits = DuskNetworkTimeouts(1.seconds, 2.seconds, 3.seconds, 4.seconds)
        val fields = DuskEnvelopeFields("status", "detail", "value")
        val builder = DuskNetwork.builder().baseUrl("https://example.com").timeouts(limits)
            .logLevel(DuskNetworkLogLevel.HEADERS).addInterceptor(first).addInterceptor(second)
            .cookieJar(jar).failover(policy).ioDispatcher(Dispatchers.Default)
            .envelopeFields(fields).successCodes(codes).allowNullData(true)
        val config = NetworkPlugin.createConfig().apply {
            baseUrl = "https://example.com"
            timeouts = limits
            logLevel = DuskNetworkLogLevel.HEADERS
            interceptors = mutableListOf(first, second)
            cookieJar = jar
            failover = policy
            ioDispatcher = Dispatchers.Default
            envelopeFields = fields
            successCodes = codes
            allowNullData = true
        }

        codes += 202
        val standalone = builder.build()
        NetworkPlugin.install(context(), config)
        codes.clear()
        builder.addInterceptor(first)
        config.interceptors.clear()
        config.cookieJar = null
        config.failover = null
        val installed = DuskNetworkRuntime.network()
        val cloneBuilder = installed.newBuilder()
        val clone = cloneBuilder.build()
        cloneBuilder.addInterceptor(first)
        DuskNetworkDebugHooks.observer = DuskNetworkDebugObserver { }

        for (network in listOf(standalone, installed, clone)) {
            with(network.configuration) {
                assertEquals("https://example.com", baseUrl)
                assertEquals(setOf(201, 202), successCodes)
                assertEquals(listOf(first, second), interceptors)
                assertSame(jar, cookieJar)
                assertEquals("容灾策略必须按值复制进冻结配置", policy, failover)
                assertSame(Dispatchers.Default, ioDispatcher)
                assertEquals(fields, envelopeFields)
                assertTrue(allowNullData)
            }
            with(network.client) {
                assertSame(jar, cookieJar)
                assertEquals(listOf(1000, 2000, 3000, 4000), listOf(
                    connectTimeoutMillis, readTimeoutMillis, writeTimeoutMillis, callTimeoutMillis,
                ))
                assertEquals(4, interceptors.size)
                assertEquals(listOf(first, second), interceptors.take(2))
                assertEquals(HttpLoggingInterceptor.Level.HEADERS, (interceptors[2] as HttpLoggingInterceptor).level)
                assertTrue(interceptors.last() is DuskNetworkDebugInterceptor)
            }
        }
    }

    @Test
    fun clonesResolveHostAndCustomRetrofitOncePerNetworkWithoutInitializingTheirSource() {
        val events = mutableListOf<String>()
        val host = OkHttpClient()
        val provider = {
            events.add("client")
            host
        }
        val factory = { client: OkHttpClient, url: String ->
            assertSame(host, client)
            events.add(url)
            Retrofit.Builder().baseUrl(url).client(client).build()
        }
        val base = "https://example.com/api"
        val policy = DuskFailoverPolicy(listOf("https://backup.example.com/"))
        val standalone = DuskNetwork.builder().baseUrl(base).withClient(provider)
            .failover(policy).retrofitFactory(factory).build()
        val config = NetworkPlugin.createConfig().apply {
            baseUrl = base
            clientProvider = provider
            retrofitFactory = factory
            failover = policy
        }
        NetworkPlugin.install(context(), config)
        config.clientProvider = null
        config.retrofitFactory = null
        val installed = DuskNetworkRuntime.network()
        val clone = installed.newBuilder().baseUrl("$base/v2/").build()
        assertTrue(events.isEmpty())

        assertSame(host, clone.retrofit.callFactory())
        assertSame(clone.retrofit, clone.retrofit)
        assertEquals(listOf("client", "$base/v2/"), events)
        assertEquals(0, DuskNetworkRuntime.clientInitializations)
        for (network in listOf(standalone, installed)) {
            events.clear()
            assertSame(host, network.client)
            assertEquals(listOf("client"), events)
            assertSame(host, network.retrofit.callFactory())
            assertSame(network.retrofit, network.retrofit)
            assertEquals(listOf("client", "$base/"), events)
        }
        assertEquals(1, DuskNetworkRuntime.clientInitializations)
    }

    @Test
    fun installFreezesErrorHandlerSeparatelyFromDerivedClients() {
        val errors = mutableListOf<DuskHttpResult<*>>()
        val config = NetworkPlugin.createConfig().apply { errorHandler = { errors.add(it) } }
        NetworkPlugin.install(context(), config)
        config.errorHandler = null
        DuskNetworkRuntime.network().newBuilder().build()
        val failure = DuskHttpResult.ApiFailure(42, "失败", 200)

        DuskNetworkRuntime.report(DuskHttpResult.Success(Unit))
        DuskNetworkRuntime.report(failure)

        assertEquals(listOf(failure), errors)
    }

    @Test
    fun installFreezesConfigurationWithoutCreatingClient() {
        val providerCalls = AtomicInteger()
        val config = NetworkPlugin.createConfig().apply {
            baseUrl = "https://example.com"
            clientProvider = {
                providerCalls.incrementAndGet()
                OkHttpClient()
            }
        }

        NetworkPlugin.install(context(), config)

        assertTrue(DuskNetworkRuntime.isInstalled)
        assertEquals(0, providerCalls.get())
        assertEquals(0, DuskNetworkRuntime.clientInitializations)
    }

    @Test
    fun hostClientIsCreatedOnceOnFirstUseAndReused() {
        val providerCalls = AtomicInteger()
        val hostClient = OkHttpClient()
        val config = NetworkPlugin.createConfig().apply {
            clientProvider = {
                providerCalls.incrementAndGet()
                hostClient
            }
        }
        NetworkPlugin.install(context(), config)

        assertSame(hostClient, DuskNetworkRuntime.network().client)
        assertSame(hostClient, DuskNetworkRuntime.network().client)

        assertEquals(1, providerCalls.get())
        assertEquals(1, DuskNetworkRuntime.clientInitializations)
    }

    @Test
    fun configurationIsSnapshotAtInstallTime() {
        val config = NetworkPlugin.createConfig().apply { baseUrl = "https://first.example.com" }
        NetworkPlugin.install(context(), config)

        config.baseUrl = "https://second.example.com"

        assertEquals("https://first.example.com", DuskNetworkRuntime.network().configuration.baseUrl)
    }

    @Test
    fun rollbackClearsRuntimeRegistration() {
        var rollback: (() -> Unit)? = null
        val installing = object : DuskPluginContext {
            override val application: Application = this@NetworkPluginTest.application
            override val container: DuskContainer = DuskContainer.current()
            override val source: PluginSource = PluginSource.DEFAULT
            override val isMainProcess: Boolean = true
            override fun onRollback(action: () -> Unit) {
                rollback = action
            }
        }

        NetworkPlugin.install(installing, NetworkPlugin.createConfig())
        assertTrue(DuskNetworkRuntime.isInstalled)

        rollback!!.invoke()

        assertFalse(DuskNetworkRuntime.isInstalled)
    }
}
