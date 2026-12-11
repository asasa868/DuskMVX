/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 页面任务调度策略回归
 *
 * 2.0 不再暴露 1.x 的 `TaskPolicy` 与任务表，三种策略改为通过公开页面行为验证：
 * 运行中忽略、最新获胜与并行执行都必须成立，且取消不会留下失败提示。
 */
package com.example.duskmvx.wanandroid.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 以公开状态断言三种任务策略。 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class WanTaskPolicyTest {
    private val calls = mutableListOf<Pair<String, List<Any?>>>()
    private var respond: suspend (String, List<Any?>) -> kotlinx.serialization.json.JsonElement? = { name, _ ->
        json(
            when (name) {
                "articles", "collections" -> """{"datas":[{"id":1,"title":"文章","link":"https://example.com/a"}],"over":true}"""
                else -> "[]"
            },
        )
    }

    private fun check(work: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            work()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun runningAppendIgnoresRepeatedRequestAndKeepsSinglePageRequest() = check {
        val gate = CompletableDeferred<Unit>()
        respond = { name, args ->
            if (name == "articles" && args[0] == 0) {
                json("""{"datas":[{"id":1,"title":"首页1"}],"over":false}""")
            } else {
                withContext(NonCancellable) { gate.await() }
                json("""{"datas":[{"id":2,"title":"首页2"}],"over":true}""")
            }
        }
        val model = testModel(calls) { name, args -> respond(name, args) }
        val key = PageKey(Feed.HOME)
        model.enter(key)
        advanceUntilIdle()
        model.append(key)
        runCurrent()
        model.append(key)
        runCurrent()
        assertEquals("运行中的追加必须忽略重复请求", 1, calls.count { it.first == "articles" && it.second[0] == 1 })
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(1, 2), model.state.value.pages.getValue(key).items.map { it.int("id") })
        assertFalse(model.state.value.pages.getValue(key).error != null)
    }

    @Test
    fun latestRefreshWinsEvenWhenOldRequestIgnoresCancellation() = check {
        val gate = CompletableDeferred<Unit>()
        var round = 0
        respond = { name, _ ->
            if (name == "articles") {
                when (++round) {
                    1 -> withContext(NonCancellable) {
                        gate.await()
                        json("""{"datas":[{"id":101,"title":"慢响应"}],"over":false}""")
                    }
                    else -> json("""{"datas":[{"id":202,"title":"快响应"}],"over":true}""")
                }
            } else {
                json("[]")
            }
        }
        val model = testModel(calls) { name, args -> respond(name, args) }
        val key = PageKey(Feed.HOME)
        model.refresh(key, forceExtras = false)
        runCurrent()
        model.refresh(key, forceExtras = false)
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()
        val page = model.state.value.pages.getValue(key)
        assertEquals("迟到的旧响应不能覆盖最新结果", listOf(202), page.items.map { it.int("id") })
        assertTrue(page.over)
        assertFalse(page.loading)
        assertNull(page.error)
    }

    @Test
    fun parallelFavoritesBothStartBeforeEitherCompletes() = check {
        val gate = CompletableDeferred<Unit>()
        respond = { name, _ ->
            if (name == "addCollection") {
                withContext(NonCancellable) { gate.await() }
                json("""{"id":1}""")
            } else {
                json("[]")
            }
        }
        val model = testModel(calls) { name, args -> respond(name, args) }
        model.favorite(Article.linkEntry("站外一", "https://example.com/one"))
        model.favorite(Article.linkEntry("站外二", "https://example.com/two"))
        runCurrent()
        assertEquals("不同条目的收藏必须并行执行", 2, calls.count { it.first == "addCollection" })
        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(model.state.value.collecting.isEmpty())
        assertTrue(model.state.value.favoriteOverrides.values.all { it })
    }
}
