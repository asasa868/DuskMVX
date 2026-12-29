/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 02:38
 * @version 2.11.3
 * @description: 后台任务失败数据契约测试
 */
package com.lzq.dusk.work

import com.lzq.dusk.work.download.DuskDownloadWorker
import com.lzq.dusk.work.operation.DuskOperationWorker
import com.lzq.dusk.work.runtime.failureData
import org.junit.Assert.assertEquals
import org.junit.Test

class DuskWorkerFailureDataTest {
    @Test
    fun bothPublicErrorKeysReadTheSameFailureData() {
        val key = "dusk_work_error"
        val message = "任务失败"
        val data = failureData(message)

        assertEquals(key, DuskDownloadWorker.ERROR_KEY)
        assertEquals(key, DuskOperationWorker.ERROR_KEY)
        assertEquals(mapOf(key to message), data.keyValueMap)
    }

    @Test
    fun failureDataKeepsExactly512CharactersAndTruncatesLongerMessages() {
        val message = "错".repeat(511) + "末"
        val key = "dusk_work_error"

        assertEquals(message, failureData(message).getString(key))
        assertEquals(message, failureData(message + "余").getString(key))
    }

    @Test
    fun onlyNullUsesTheUnknownErrorFallback() {
        val key = "dusk_work_error"

        assertEquals("dusk_error_work_unknown_error", failureData(null).getString(key))
        assertEquals("", failureData("").getString(key))
        assertEquals("  ", failureData("  ").getString(key))
    }
}
