/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 12:10
 * @version 2.11.0
 * @description: 进程重建与系统任务路径回归测试
 *
 * 验证移除 `WorkManagerInitializer` 后：有持久化任务数据库时可在系统服务启动前完成初始化，
 * 从未使用过后台能力的冷启动进程仍保持零 WorkManager 实例。
 */
package com.lzq.dusk.work

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkManager
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.work.operation.DuskOperationRequest
import com.lzq.dusk.work.runtime.DuskWorkRuntime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskWorkProcessRestartTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskWorkRuntime.reset()
        clearWorkManagerSingleton()
        application = ApplicationProvider.getApplicationContext()
        deleteWorkDatabase()
    }

    @After
    fun tearDown() {
        DuskWorkRuntime.reset()
        DuskContainer.reset()
        clearWorkManagerSingleton()
        deleteWorkDatabase()
    }

    @Test
    fun coldStartWithoutPersistedWorkKeepsZeroWorkManagerInstances() {
        DuskMVX.initialize(application)

        assertFalse(
            "从未使用后台能力的冷启动进程不得因系统路径初始化 WorkManager",
            DuskWorkRuntime.initializeForSystemProcess(application),
        )
        assertEquals(0, DuskWorkRuntime.workManagerCreations)
        val error = runCatching { WorkManager.getInstance(application) }.exceptionOrNull()
        assertTrue("冷启动未使用后台能力时不得创建 WorkManager：$error", error is IllegalStateException)
    }

    @Test
    fun processRestartWithPersistedWorkInitializesBeforeSystemService() {
        // 模拟前一次进程：按真实配置按需初始化并成功入队一条离线操作，生成落盘的 WorkManager 数据库。
        // 测试初始化器使用内存数据库，无法代表进程重建后的磁盘状态，因此这里走门面的真实初始化路径。
        DuskMVX.initialize(application)
        DuskWork.enqueueOperation(DuskOperationRequest("restart-1", "favorite", "{}"))
        val database = java.io.File(application.noBackupFilesDir, WORK_DATABASE)
        val deadline = System.currentTimeMillis() + 5_000
        while (!database.exists() && System.currentTimeMillis() < deadline) {
            Thread.sleep(10)
        }
        assertTrue("入队后应生成持久化的 WorkManager 数据库", database.exists())

        // 模拟进程死亡：清空内存登记、初始化状态与 WorkManager 静态单例，仅保留磁盘数据库。
        DuskWorkRuntime.reset()
        DuskContainer.reset()
        clearWorkManagerSingleton()

        assertTrue(
            "存在持久化任务时系统任务路径必须完成初始化",
            DuskWorkRuntime.initializeForSystemProcess(application),
        )
        assertNotNull("系统服务启动前必须能取到可用的 WorkManager", WorkManager.getInstance(application))
        assertFalse("重复调用必须幂等", DuskWorkRuntime.initializeForSystemProcess(application))

        // 新进程首次安装插件时复用已初始化实例，不重复计数为安装期创建。
        DuskMVX.initialize(application)
        assertEquals(0, DuskWorkRuntime.workManagerCreations)
        assertNotNull(DuskWorkRuntime.workManager())
        assertEquals(1, DuskWorkRuntime.workManagerCreations)
    }

    /** 清空 WorkManagerImpl 进程级静态单例，等价于新进程尚未初始化。 */
    private fun clearWorkManagerSingleton() {
        val impl = Class.forName("androidx.work.impl.WorkManagerImpl")
        listOf("sDelegatedInstance", "sDefaultInstance").forEach { name ->
            val field = impl.getDeclaredField(name)
            field.isAccessible = true
            field.set(null, null)
        }
    }

    /** 删除持久化数据库与附属文件（含 no-backup 目录），保证冷启动用例从完全空白状态开始。 */
    private fun deleteWorkDatabase() {
        application.deleteDatabase(WORK_DATABASE)
        val candidates = listOf(
            application.getDatabasePath(WORK_DATABASE),
            java.io.File(application.noBackupFilesDir, WORK_DATABASE),
        )
        candidates.forEach { database ->
            listOf("", "-journal", "-wal", "-shm").forEach { suffix ->
                val file = java.io.File(database.path + suffix)
                if (file.exists()) file.delete()
            }
        }
    }

    private companion object {
        /** WorkManager 默认数据库文件名。 */
        const val WORK_DATABASE: String = "androidx.work.workdb"
    }
}
