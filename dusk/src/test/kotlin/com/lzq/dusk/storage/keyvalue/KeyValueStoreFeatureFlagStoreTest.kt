/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 10:50
 * @version 2.1.0
 * @description: 键值存储开关适配器测试
 *
 * 覆盖空存储、单键 JSON 往返、自定义键名、空白键拒绝以及损坏或非对象 JSON 的容错。
 */
package com.lzq.dusk.storage.keyvalue

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyValueStoreFeatureFlagStoreTest {

    @Test
    fun emptyStoreReturnsEmptySnapshot() = runBlocking {
        val adapter = KeyValueStoreFeatureFlagStore(MemoryKeyValueStore())

        assertTrue("空存储应返回空快照", adapter.read().isEmpty())
    }

    @Test
    fun writeAndReadRoundTripThroughSingleKey() = runBlocking {
        val store = MemoryKeyValueStore()
        val adapter = KeyValueStoreFeatureFlagStore(store)
        val values = mapOf("offline" to "true", "mode" to "dark")

        adapter.write(values)

        assertEquals("往返应保持内容", values, adapter.read())
        assertEquals("快照只应占用一个键", 1, store.snapshot.value.size)
        val raw = store.snapshot.value[KeyValueStoreFeatureFlagStore.DEFAULT_KEY]
        assertNotNull("应写入默认键名", raw)
        assertTrue("内容应为 JSON 对象", raw!!.startsWith("{") && raw.endsWith("}"))
    }

    @Test
    fun emptySnapshotRoundTrips() = runBlocking {
        val store = MemoryKeyValueStore()
        val adapter = KeyValueStoreFeatureFlagStore(store)

        adapter.write(emptyMap())

        assertTrue("空快照往返后仍为空", adapter.read().isEmpty())
        assertEquals("空快照也应占用单键", 1, store.snapshot.value.size)
    }

    @Test
    fun customKeyIsUsedForStorage() = runBlocking {
        val store = MemoryKeyValueStore()
        val adapter = KeyValueStoreFeatureFlagStore(store, key = "custom.flags")

        adapter.write(mapOf("k" to "v"))

        assertEquals("应写入自定义键", """{"k":"v"}""", store.read("custom.flags"))
        assertEquals("读取应使用自定义键", mapOf("k" to "v"), adapter.read())
    }

    @Test
    fun corruptJsonFallsBackToEmptySnapshot() = runBlocking {
        val store = MemoryKeyValueStore(mapOf(KeyValueStoreFeatureFlagStore.DEFAULT_KEY to "不是 JSON"))
        val adapter = KeyValueStoreFeatureFlagStore(store)

        assertTrue("损坏 JSON 应按空快照处理", adapter.read().isEmpty())
    }

    @Test
    fun nonObjectJsonFallsBackToEmptySnapshot() = runBlocking {
        val store = MemoryKeyValueStore(mapOf(KeyValueStoreFeatureFlagStore.DEFAULT_KEY to "[1,2,3]"))
        val adapter = KeyValueStoreFeatureFlagStore(store)

        assertTrue("非对象 JSON 应按空快照处理", adapter.read().isEmpty())
    }

    @Test
    fun nonStringValuesFallBackToEmptySnapshot() = runBlocking {
        val store = MemoryKeyValueStore(mapOf(KeyValueStoreFeatureFlagStore.DEFAULT_KEY to """{"a":1}"""))
        val adapter = KeyValueStoreFeatureFlagStore(store)

        assertTrue("非字符串取值应按空快照处理", adapter.read().isEmpty())
    }

    @Test
    fun blankKeyIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            KeyValueStoreFeatureFlagStore(MemoryKeyValueStore(), key = "  ")
        }
    }
}
