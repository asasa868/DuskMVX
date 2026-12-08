package com.example.duskmvx.wanandroid.core

import com.lzq.dawn.page.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 同时断言三种公开策略及取消后的任务登记。 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34], manifest=Config.NONE)
class WanTaskPolicyTest {
    @Test fun latestIgnoreAndParallelRespectTheirPublicContracts() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            for(policy in TaskPolicy.entries) {
                val owner = CoroutineScope(SupervisorJob()+Dispatchers.Main)
                val page = PageController<Int,String>(0,owner)
                val failures = mutableListOf<Exception>()
                fun launch(value: Int) = page.launchTask("same",policy,TaskFailure { _, error -> failures += error },PageTask { task -> delay(if(value==1) 100 else 10); task.updateState { it+value } })
                val first=launch(1); val second=launch(2)
                assertTrue(first.accepted)
                assertEquals(policy != TaskPolicy.IGNORE_WHILE_RUNNING,second.accepted)
                advanceUntilIdle()
                assertEquals(when(policy) { TaskPolicy.LATEST -> 2; TaskPolicy.IGNORE_WHILE_RUNNING -> 1; TaskPolicy.PARALLEL -> 3 },page.state.value)
                assertTrue(failures.isEmpty()); assertTrue(page.tasks.value.activeByKey.isEmpty())
                page.close(); owner.cancel()
            }
        } finally { Dispatchers.resetMain() }
    }
}
