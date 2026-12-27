/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13 03:10
 * @version 2.3.2
 * @description: 网络成功码集合在配置边界冻结的回归测试
 *
 * 调用方在构造后继续修改传入的可变集合时，运行期配置必须保持构造瞬间的内容：
 * `DuskNetworkOptions`、`DuskNetwork.Builder` 与 `NetworkConfig.snapshot()` 都经过同一个冻结边界，
 * 因此三处都必须与后续集合修改隔离。
 */
package com.lzq.dusk.network.http

import okhttp3.Interceptor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DuskNetworkOptionsTest {
    @Test
    fun optionsFreezeSuccessCodesAgainstLaterMutation() {
        val source = mutableSetOf(0, 200)

        val options = DuskNetworkOptions(successCodes = source)
        source.clear()
        source += 500

        assertEquals("构造后修改原集合不得改变配置", setOf(0, 200), options.successCodes)
    }

    @Test
    fun optionsFreezeInterceptorsAgainstLaterMutation() {
        val first = object : Interceptor {
            override fun intercept(chain: Interceptor.Chain) = chain.proceed(chain.request())
        }
        val source = mutableListOf<Interceptor>(first)

        val options = DuskNetworkOptions(interceptors = source)
        source.clear()

        assertEquals("构造后修改原列表不得改变拦截器配置", listOf(first), options.interceptors)
    }

    @Test
    fun builderFreezesSuccessCodesAtBuildTime() {
        val source = mutableSetOf(0, 200)

        val network = DuskNetwork.builder().successCodes(source).build()
        source.clear()
        source += 500

        assertEquals("构建后修改原集合不得改变客户端配置", setOf(0, 200), network.configuration.successCodes)
    }

    @Test
    fun pluginSnapshotFreezesSuccessCodes() {
        val source = mutableSetOf(0, 200)
        val config = NetworkPlugin.createConfig().apply { successCodes = source }

        val snapshot = config.snapshot()
        source.clear()
        source += 500

        assertEquals("快照后修改原集合不得改变冻结配置", setOf(0, 200), snapshot.successCodes)
    }

    @Test
    fun builderAndPluginValidateAtFreezeTimeAndCanRecoverAfterFailure() {
        val codes = mutableSetOf<Int>()
        val builder = DuskNetwork.builder().successCodes(codes)
        val config = NetworkPlugin.createConfig().apply { successCodes = codes }

        assertThrows(IllegalArgumentException::class.java) { builder.build() }
        assertThrows(IllegalArgumentException::class.java) { config.snapshot() }

        codes += 201
        assertEquals(setOf(201), builder.build().configuration.successCodes)
        assertEquals(setOf(201), config.snapshot().successCodes)
    }

    @Test
    fun emptySuccessCodesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            DuskNetworkOptions(successCodes = emptySet())
        }
    }
}
