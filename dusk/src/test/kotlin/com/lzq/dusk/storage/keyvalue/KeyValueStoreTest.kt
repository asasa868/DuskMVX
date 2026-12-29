/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 22:50
 * @version 2.0.0
 * @description: 键值存储契约与 DataStore 适配测试
 *
 * 覆盖读写删清、批量写入、观察流、类型化键编解码以及 DataStore 适配。
 * DataStore 部分使用内存 `Storage` 后端，避免 Windows 构建机上文件改名锁导致的偶发失败。
 */
package com.lzq.dusk.storage.keyvalue

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import java.io.IOException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** 纯内存 DataStore 实现，严格遵循 `DataStore` 接口语义且不触碰磁盘。 */
private class InMemoryPreferencesDataStore : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())

    override val data: Flow<Preferences> = state

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        val updated = transform(state.value)
        state.value = updated
        return updated
    }
}

private class RecoveringPreferencesDataStore : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    var failReads = true

    override val data: Flow<Preferences> = flow {
        if (failReads) throw IOException("DataStore 读取失败")
        emit(state.value)
    }

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        val updated = transform(state.value)
        state.value = updated
        return updated
    }
}

class KeyValueStoreTest {
    private fun dataStore(): DataStore<Preferences> = InMemoryPreferencesDataStore()

    @Test
    fun memoryStoreSupportsReadWriteRemoveAndClear() = runBlocking {
        val store = MemoryKeyValueStore()

        assertNull(store.read("k"))
        store.write("k", "v")
        assertEquals("v", store.read("k"))
        store.remove("k")
        assertNull(store.read("k"))
        store.writeAll(mapOf("a" to "1", "b" to "2"))
        assertEquals(mapOf("a" to "1", "b" to "2"), store.snapshot.value)
        store.clear()
        assertTrue(store.snapshot.value.isEmpty())
    }

    @Test
    fun memoryStoreObservesEveryChange() = runBlocking {
        val store = MemoryKeyValueStore(mapOf("k" to "first"))
        val collected = mutableListOf<String?>()
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            store.observe("k").take(2).toList(collected)
        }

        store.write("k", "second")
        job.join()

        assertEquals(listOf("first", "second"), collected)
    }

    @Test
    fun typedKeysRoundTripAndReportDecodeFailures() = runBlocking {
        val store = MemoryKeyValueStore()
        val counter = KeyValueKey("counter", KeyValueCodecs.int)
        val enabled = KeyValueKey("enabled", KeyValueCodecs.boolean)

        store.write(counter, 42)
        store.write(enabled, true)

        assertEquals(42, store.read(counter))
        assertEquals(true, store.read(enabled))
        assertEquals("42", store.read("counter"))

        store.write("counter", "不是数字")
        val error = assertThrows(KeyValueDecodeException::class.java) {
            runBlocking { store.read(counter) }
        }
        assertEquals("dusk_error_storage_cannot_decode_value_key", error.errorKey.value)
        assertTrue(error.message!!.contains("counter"))
        // 原始值可能是令牌等敏感内容，只能留在属性里供程序内排查，不得进入异常消息。
        assertFalse("异常消息不得包含原始值", error.message!!.contains("不是数字"))
        assertEquals("不是数字", error.raw)
    }

    @Test
    fun dataStoreAdapterPersistsAndObservesChanges() = runBlocking {
        val store = DataStoreKeyValueStore(dataStore())

        assertNull(store.read("token"))
        store.write("token", "abc")
        assertEquals("abc", store.read("token"))

        store.writeAll(mapOf("a" to "1", "b" to "2"))
        assertEquals("1", store.read("a"))
        assertEquals("2", store.read("b"))

        val collected = mutableListOf<String?>()
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            store.observe("token").take(2).toList(collected)
        }
        store.write("token", "def")
        job.join()
        assertEquals(listOf("abc", "def"), collected)

        store.remove("token")
        assertNull(store.read("token"))
        store.clear()
        assertNull(store.read("a"))
    }

    @Test
    fun dataStoreAdapterExposesCurrentValueThroughFirst() = runBlocking {
        val store = DataStoreKeyValueStore(dataStore())

        store.write("k", "v")

        assertEquals("v", store.observe("k").first())
    }

    @Test
    fun dataStoreIoFailurePropagatesAndReadRecoversAfterStorageReturns() = runBlocking {
        val dataStore = RecoveringPreferencesDataStore()
        val store = DataStoreKeyValueStore(dataStore)

        val failure = assertThrows(IOException::class.java) { runBlocking { store.read("token") } }
        assertEquals("DataStore 读取失败", failure.message)
        val observationFailure = assertThrows(IOException::class.java) { runBlocking { store.observe("token").first() } }
        assertEquals("DataStore 读取失败", observationFailure.message)

        dataStore.failReads = false
        store.write("token", "restored")

        assertEquals("restored", store.read("token"))
        assertEquals("restored", store.observe("token").first())
    }

    @Test
    fun blankKeysAreRejectedByEveryImplementation() = runBlocking {
        val memory = MemoryKeyValueStore()
        assertThrows(IllegalArgumentException::class.java) { runBlocking { memory.write("", "v") } }
        assertThrows(IllegalArgumentException::class.java) { KeyValueKey("", KeyValueCodecs.string) }
        Unit
    }
}
