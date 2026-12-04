package com.lzq.dusk.statetask

import com.lzq.dawn.base.model.BaseRootRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job

/** 本地延迟数据源用于稳定复现请求交错，不访问外部网络。 */
internal open class ScenarioRepository : BaseRootRepository() {
    var refreshRequests = 0
        protected set
    private val regionJobs = mutableMapOf<String, Job>()

    open fun search(query: String): Flow<String> = flow {
        require(query.isNotBlank()) { "请输入关键词" }
        delay(if (query == "A") 1_500 else 150)
        emit("结果：$query")
    }

    open fun refresh(): Flow<String> = flow {
        val number = ++refreshRequests
        delay(1_000)
        emit("第 $number 次刷新完成")
    }

    open fun region(key: String): Flow<String> = flow {
        val job = currentCoroutineContext().job
        regionJobs[key] = job
        try {
            delay(if (key == "left") 3_000 else 1_000)
            check(key != "right-error") { "右区离线" }
            emit(if (key == "left") "左区数据" else "右区数据")
        } finally {
            if (regionJobs[key] === job) regionJobs.remove(key)
        }
    }

    // 这是数据源自行提供的取消能力，旧请求入口没有返回可取消句柄。
    open fun cancelRegion(key: String) {
        regionJobs[key]?.cancel()
    }
}
