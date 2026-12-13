/**
 * @projectName com.example.duskmvx.wanandroid.benchmark
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: MMKV 与 DataStore 的 KeyValueStore 读写微基准
 *
 * 两侧都通过框架公开的 [com.lzq.dusk.storage.keyvalue.KeyValueStore] 契约调用，
 * 使差异只来自实现本身；DataStore 的读写包含事务与协程调度成本，属于契约语义的一部分。
 */
package com.example.duskmvx.wanandroid.benchmark

import androidx.benchmark.junit4.BenchmarkRule
import androidx.benchmark.junit4.measureRepeated
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lzq.dusk.storage.keyvalue.DataStoreKeyValueStore
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.tencent.mmkv.MMKV
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** 对比 MMKV 与 DataStore 在单键读写上的成本。 */
@RunWith(AndroidJUnit4::class)
class KeyValueStoreBenchmark {
    @get:Rule
    val benchmarkRule = BenchmarkRule()

    private lateinit var scope: CoroutineScope
    private lateinit var mmkv: MMKV
    private lateinit var mmkvStore: KeyValueStore
    private lateinit var dataStoreStore: KeyValueStore
    private lateinit var dataStoreFile: File

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        MMKV.initialize(context)
        mmkv = MMKV.mmkvWithID("dusk-benchmark-${System.nanoTime()}")
        mmkvStore = MmkvKeyValueStore(mmkv)

        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStoreFile = File(context.cacheDir, "dusk-benchmark-${System.nanoTime()}.preferences_pb")
        dataStoreStore = DataStoreKeyValueStore(
            PreferenceDataStoreFactory.create(scope = scope, produceFile = { dataStoreFile }),
        )

        // 清空并预置一条读基准数据，保证两侧起点一致。
        runBlocking {
            mmkvStore.clear()
            dataStoreStore.clear()
            mmkvStore.write(KEY, VALUE)
            dataStoreStore.write(KEY, VALUE)
        }
    }

    @After
    fun tearDown() {
        scope.cancel()
        mmkv.clearAll()
        dataStoreFile.delete()
    }

    @Test
    fun mmkvWrite() = benchmarkRule.measureRepeated {
        runBlocking { mmkvStore.write(KEY, VALUE) }
    }

    @Test
    fun dataStoreWrite() = benchmarkRule.measureRepeated {
        runBlocking { dataStoreStore.write(KEY, VALUE) }
    }

    @Test
    fun mmkvRead() = benchmarkRule.measureRepeated {
        runBlocking { checkNotNull(mmkvStore.read(KEY)) }
    }

    @Test
    fun dataStoreRead() = benchmarkRule.measureRepeated {
        runBlocking { checkNotNull(dataStoreStore.read(KEY)) }
    }

    private companion object {
        const val KEY = "benchmark.key"
        const val VALUE = "暮光阅读 MMKV 与 DataStore 基准值"
    }
}
