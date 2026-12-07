package com.example.main_compose.content

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import com.lzq.dawn.page.TaskSnapshot
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** 真正组合和生命周期订阅断言，计数代理不新增框架接口。 */
class ContentRouteDeviceTest {
    @get:Rule val compose = createComposeRule()

    private class Owner : LifecycleOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry
    }
    private class CountedState<T>(private val source: StateFlow<T>) : StateFlow<T> by source {
        val active = AtomicInteger()
        override suspend fun collect(collector: FlowCollector<T>): Nothing {
            active.incrementAndGet()
            try { source.collect(collector) } finally { active.decrementAndGet() }
        }
    }
    private class CountedEffects<T>(private val source: SharedFlow<T>) : SharedFlow<T> by source {
        val active = AtomicInteger()
        override suspend fun collect(collector: FlowCollector<T>): Nothing {
            active.incrementAndGet()
            try { source.collect(collector) } finally { active.decrementAndGet() }
        }
    }

    @Test fun c02_c12_twentyRecompositionsKeepOneCollectorAndUseLatestCallback() {
        val states = CountedState(MutableStateFlow(ContentListState()))
        val tasks = CountedState(MutableStateFlow(TaskSnapshot(emptyMap())))
        val rawEffects = MutableSharedFlow<ContentListEffect>()
        val effects = CountedEffects(rawEffects)
        val owner = Owner(); val counter = mutableIntStateOf(0); val callback = mutableIntStateOf(0)
        val received = intArrayOf(0, 0); val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        compose.runOnUiThread { owner.registry.currentState = Lifecycle.State.STARTED }
        compose.setContent {
            androidx.compose.material3.Text("宿主计数：${counter.intValue}")
            val version = callback.intValue
            MaterialTheme { ContentListRoute(states, tasks, effects, {}, {}, {}, { received[version]++ }, { _, _ -> }, owner) }
        }
        compose.waitUntil { effects.active.get() == 1 && states.active.get() == 1 && tasks.active.get() == 1 }
        compose.runOnUiThread { scope.launch { rawEffects.emit(ContentListEffect.Message("一条提示")) } }
        compose.waitUntil { received[0] == 1 }
        repeat(20) { compose.runOnIdle { counter.intValue++ }; compose.waitForIdle() }
        assertEquals(1, states.active.get()); assertEquals(1, tasks.active.get()); assertEquals(1, effects.active.get()); assertEquals(1, received[0])
        compose.runOnIdle { callback.intValue = 1 }; compose.waitForIdle()
        compose.runOnUiThread { scope.launch { rawEffects.emit(ContentListEffect.Message("新回调")) } }
        compose.waitUntil { received[1] == 1 }; assertEquals(1, received[0])
        compose.runOnUiThread { scope.cancel() }
    }

    @Test fun c09_c13_stopReleasesAllSubscriptionsAndResumeShowsLatestWithoutReplay() {
        val raw = MutableStateFlow(ContentListState())
        val states = CountedState(raw); val tasks = CountedState(MutableStateFlow(TaskSnapshot(emptyMap())))
        val rawEffects = MutableSharedFlow<ContentListEffect>(); val effects = CountedEffects(rawEffects)
        val owner = Owner(); var messages = 0
        compose.runOnUiThread { owner.registry.currentState = Lifecycle.State.STARTED }
        compose.setContent { MaterialTheme { ContentListRoute(states, tasks, effects, {}, {}, {}, { messages++ }, { _, _ -> }, owner) } }
        compose.waitUntil { states.active.get() == 1 && tasks.active.get() == 1 && effects.active.get() == 1 }
        compose.runOnUiThread { owner.registry.currentState = Lifecycle.State.CREATED }
        compose.waitUntil { states.active.get() == 0 && tasks.active.get() == 0 && effects.active.get() == 0 }
        raw.value = ContentListState(hasLoaded = true, sourceRevision = 3, visibleRevision = 3,
            visibleItems = listOf(ContentItem(7, "后台最新标题", "https://example.com/7")))
        assertTrue(rawEffects.tryEmit(ContentListEffect.Message("停止期间丢弃")))
        compose.runOnUiThread { owner.registry.currentState = Lifecycle.State.STARTED }
        compose.onNodeWithText("7 · 后台最新标题").assertExists(); compose.waitForIdle(); assertEquals(0, messages)
    }

    @Test fun c16_itemNavigationIsOnlyAnExplicitEvent() {
        val item = ContentItem(42, "宿主导航", "https://example.com/42")
        val states = MutableStateFlow(ContentListState(hasLoaded = true, visibleItems = listOf(item)))
        val counter = mutableIntStateOf(0); val calls = mutableListOf<Pair<Int, String>>()
        val tasks = MutableStateFlow(TaskSnapshot(emptyMap()))
        val effects = MutableSharedFlow<ContentListEffect>()
        compose.setContent {
            androidx.compose.material3.Text("宿主计数：${counter.intValue}")
            MaterialTheme { ContentListRoute(states, tasks, effects, {}, {}, {}, {}, { id, url -> calls += id to url }) }
        }
        compose.onNodeWithTag("content-item-42").performClick()
        repeat(20) { compose.runOnIdle { counter.intValue++ }; compose.waitForIdle() }
        assertEquals(listOf(42 to item.url), calls)
    }

    @Test fun c08_emptyNoMatchAndSearchFailureHaveDistinctPresentationAndRetry() {
        val states = MutableStateFlow(ContentListState(hasLoaded = true))
        val tasks = MutableStateFlow(TaskSnapshot(emptyMap()))
        val effects = MutableSharedFlow<ContentListEffect>(); var retries = 0
        compose.setContent { MaterialTheme { ContentListRoute(states, tasks, effects, {}, {}, { retries++ }, {}, { _, _ -> }) } }
        compose.onNodeWithText("暂无内容").assertExists()
        states.value = ContentListState(hasLoaded = true, sourceItems = listOf(ContentItem(1, "标题", "https://example.com")))
        compose.onNodeWithText("没有匹配标题").assertExists()
        states.value = states.value.copy(searchError = "受控异常")
        compose.onNodeWithText("筛选失败：受控异常").assertExists()
        compose.onNodeWithTag("content-retry").performClick(); assertEquals(1, retries)
    }

    @Test fun c18_ownerAndSourceReplacementAndDisposalReleaseOldSubscriptions() {
        val a = CountedState(MutableStateFlow(ContentListState()))
        val b = CountedState(MutableStateFlow(ContentListState()))
        val tasks = CountedState(MutableStateFlow(TaskSnapshot(emptyMap())))
        val effects = CountedEffects(MutableSharedFlow<ContentListEffect>())
        val first = Owner(); val second = Owner()
        val selected = mutableStateOf<LifecycleOwner>(first); val source = mutableStateOf<StateFlow<ContentListState>>(a); val shown = mutableStateOf(true)
        compose.runOnUiThread { first.registry.currentState = Lifecycle.State.STARTED; second.registry.currentState = Lifecycle.State.CREATED }
        compose.setContent { if (shown.value) MaterialTheme { ContentListRoute(source.value, tasks, effects, {}, {}, {}, {}, { _, _ -> }, selected.value) } }
        compose.waitUntil { a.active.get() == 1 && effects.active.get() == 1 }
        compose.runOnIdle { selected.value = second; source.value = b }
        compose.waitUntil { a.active.get() == 0 && b.active.get() == 0 && tasks.active.get() == 0 && effects.active.get() == 0 }
        compose.runOnUiThread { second.registry.currentState = Lifecycle.State.STARTED }
        compose.waitUntil { b.active.get() == 1 && effects.active.get() == 1 }
        compose.runOnIdle { shown.value = false }
        compose.waitUntil { a.active.get() == 0 && b.active.get() == 0 && tasks.active.get() == 0 && effects.active.get() == 0 }
    }

    @Test fun c03_uncooperativeOldSearchCannotReplaceNewQueryOnDevice() {
        val release = CompletableDeferred<Unit>()
        val entered = CompletableDeferred<Unit>()
        val rows = listOf(ContentItem(1, "Android 入门", "https://example.com/1"), ContentItem(2, "Kotlin 进阶", "https://example.com/2"))
        val store = ViewModelStore()
        val owner = object : ViewModelStoreOwner { override val viewModelStore = store }
        lateinit var model: ContentListViewModel
        compose.runOnUiThread {
            val factory = object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    @Suppress("UNCHECKED_CAST")
                    return ContentListViewModel(ContentRepository { rows }, filter = ContentFilter { items, query ->
                        if (query == "Android") withContext(NonCancellable) { entered.complete(Unit); release.await() }
                        items.filter { it.title.contains(query) }
                    }) as T
                }
            }
            model = ViewModelProvider(owner, factory)[ContentListViewModel::class.java]
        }
        try {
            compose.setContent { MaterialTheme {
                ContentListRoute(model.state, model.tasks, model.effects, model::onQueryChanged,
                    { model.refresh() }, { model.retry() }, {}, { _, _ -> })
            } }
            compose.waitUntil(15_000) { model.state.value.visibleItems.size == 2 }
            compose.onNodeWithTag("content-query").performTextReplacement("Android")
            compose.waitUntil(15_000) { entered.isCompleted }
            compose.onNodeWithTag("content-query").performTextReplacement("Kotlin")
            compose.waitUntil(15_000) { model.state.value.visibleQuery == "Kotlin" }
            compose.onNodeWithText("2 · Kotlin 进阶").assertExists()
            release.complete(Unit)
            compose.waitUntil(15_000) { model.tasks.value.activeByKey.isEmpty() }
            compose.onNodeWithText("2 · Kotlin 进阶").assertExists()
            assertEquals("Kotlin", model.state.value.visibleQuery)
            assertEquals(listOf(rows[1]), model.state.value.visibleItems)
            assertNull(model.state.value.searchError)
        } finally {
            release.complete(Unit)
            compose.runOnUiThread { store.clear() }
        }
    }
}
