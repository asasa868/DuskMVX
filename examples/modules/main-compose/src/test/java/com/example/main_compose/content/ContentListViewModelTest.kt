package com.example.main_compose.content

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 验收来自页面契约，所有网络、时钟和竞争都由测试控制。 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ContentListViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val stores = mutableListOf<ViewModelStore>()
    private val rows = listOf(ContentItem(1, "Android 入门", "https://example.com/1"), ContentItem(2, "Kotlin 进阶", "https://example.com/2"))

    @Before fun prepare() { Dispatchers.setMain(dispatcher) }
    @After fun clean() { stores.forEach { it.clear() }; Dispatchers.resetMain() }

    private fun model(repository: ContentRepository) = model(repository, null)

    private fun model(repository: ContentRepository, filter: ContentFilter?): ContentListViewModel {
        val store = ViewModelStore().also { stores += it }
        val owner = object : ViewModelStoreOwner { override val viewModelStore = store }
        val factory = object : ViewModelProvider.Factory {
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return (if (filter == null) ContentListViewModel(repository, dispatcher, clock = { 123L })
                    else ContentListViewModel(repository, dispatcher, filter, { 123L })) as T
            }
        }
        return ViewModelProvider(owner, factory)[ContentListViewModel::class.java]
    }

    @Test fun c01_firstLoadHasRealIdsAndOneRequest() = runTest(dispatcher) {
        var calls = 0
        val model = model { calls++; rows }
        advanceUntilIdle()
        assertEquals(1, calls)
        assertEquals(rows, model.state.value.visibleItems)
        assertTrue(model.state.value.hasLoaded)
        assertEquals(123L, model.state.value.lastSuccessAt)
        assertTrue(model.tasks.value.activeByKey.isEmpty())
    }

    @Test fun c03_uncooperativeOldSearchCannotOverwriteNewQuery() = runTest(dispatcher) {
        val release = CompletableDeferred<Unit>()
        val entered = CompletableDeferred<Unit>()
        val model = model(ContentRepository { rows }, ContentFilter { items, query ->
            if (query == "Android") withContext(NonCancellable) { entered.complete(Unit); release.await() }
            items.filter { it.title.contains(query) }
        })
        advanceUntilIdle()
        model.onQueryChanged("Android"); runCurrent(); assertTrue(entered.isCompleted)
        model.onQueryChanged("Kotlin"); runCurrent()
        assertEquals(listOf(rows[1]), model.state.value.visibleItems)
        release.complete(Unit); advanceUntilIdle()
        assertEquals("Kotlin", model.state.value.visibleQuery)
        assertEquals(listOf(rows[1]), model.state.value.visibleItems)
        assertNull(model.state.value.searchError)
    }

    @Test fun c04_localSearchClearAndIdenticalInputDoNotFetch() = runTest(dispatcher) {
        var calls = 0; var filters = 0
        val model = model(ContentRepository { calls++; rows }, ContentFilter { items, query -> filters++; items.filter { it.title.contains(query, true) } })
        advanceUntilIdle(); model.onQueryChanged("kOtLiN"); advanceUntilIdle()
        assertEquals(listOf(rows[1]), model.state.value.visibleItems)
        val before = filters; model.onQueryChanged("kOtLiN"); advanceUntilIdle(); assertEquals(before, filters)
        model.onQueryChanged(""); advanceUntilIdle()
        assertEquals(rows, model.state.value.visibleItems); assertEquals(1, calls)
    }

    @Test fun c05_refreshAndRetryAreIgnoredWhileRunningWithIndependentHandle() = runTest(dispatcher) {
        val release = CompletableDeferred<Unit>(); var calls = 0
        val model = model { calls++; release.await(); rows }
        runCurrent()
        val ignored = model.refresh(); assertFalse(ignored.accepted); ignored.cancel()
        assertFalse(model.retry().accepted); runCurrent(); assertEquals(1, calls)
        assertEquals(1, model.tasks.value.activeByKey[ContentListViewModel.REFRESH_KEY])
        release.complete(Unit); advanceUntilIdle()
        assertTrue(model.refresh().accepted); advanceUntilIdle(); assertEquals(2, calls)
    }

    @Test fun c06_oldSourceSearchCannotOverwriteRefreshAndRefreshUsesCurrentQuery() = runTest(dispatcher) {
        val oldSearch = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        val fresh = listOf(ContentItem(3, "Kotlin 新内容", "https://example.com/3")); var calls = 0
        val model = model(ContentRepository { if (++calls == 1) rows else fresh }, ContentFilter { items, query ->
            if (items == rows && query == "Kotlin") withContext(NonCancellable) { oldSearch.complete(Unit); release.await() }
            items.filter { it.title.contains(query) }
        })
        advanceUntilIdle(); model.onQueryChanged("Kotlin"); runCurrent(); assertTrue(oldSearch.isCompleted)
        model.refresh(); runCurrent(); assertEquals(fresh, model.state.value.visibleItems)
        release.complete(Unit); advanceUntilIdle()
        assertEquals(fresh, model.state.value.visibleItems)
        assertEquals(2L, model.state.value.visibleRevision); assertEquals("Kotlin", model.state.value.visibleQuery)
    }

    @Test fun c06_inputDuringRefreshWinsOverQueryAtRefreshStart() = runTest(dispatcher) {
        var calls = 0; val release = CompletableDeferred<Unit>()
        val model = model { if (++calls > 1) release.await(); rows }
        advanceUntilIdle(); model.onQueryChanged("Android"); advanceUntilIdle()
        model.refresh(); runCurrent(); model.onQueryChanged("Kotlin"); runCurrent()
        release.complete(Unit); advanceUntilIdle()
        assertEquals("Kotlin", model.state.value.visibleQuery); assertEquals(listOf(rows[1]), model.state.value.visibleItems)
    }

    @Test fun c07_firstFailureRetriesAndLaterFailureRetainsContentAndTime() = runTest(dispatcher) {
        var calls = 0
        val model = model { if (++calls != 2) error("受控网络失败"); rows }
        advanceUntilIdle(); assertFalse(model.state.value.hasLoaded); assertNotNull(model.state.value.loadError)
        model.retry(); advanceUntilIdle(); val before = model.state.value
        assertTrue(before.hasLoaded); assertNull(before.loadError)
        model.refresh(); advanceUntilIdle()
        assertEquals(before.visibleItems, model.state.value.visibleItems)
        assertEquals(before.lastSuccessAt, model.state.value.lastSuccessAt); assertNotNull(model.state.value.loadError)
    }

    @Test fun c08_emptyAndNoMatchRemainSuccessfulStates() = runTest(dispatcher) {
        val empty = model { emptyList() }; advanceUntilIdle()
        assertTrue(empty.state.value.hasLoaded); assertTrue(empty.state.value.visibleItems.isEmpty()); assertNull(empty.state.value.loadError)
        val model = model { rows }; advanceUntilIdle(); model.onQueryChanged("不存在"); advanceUntilIdle()
        assertTrue(model.state.value.sourceItems.isNotEmpty()); assertTrue(model.state.value.visibleItems.isEmpty())
        assertEquals("不存在", model.state.value.visibleQuery); assertNull(model.state.value.searchError)
    }

    @Test fun c08_filterFailureRetriesLocallyAndDoesNotFetch() = runTest(dispatcher) {
        var calls = 0; var fail = false
        val model = model(ContentRepository { calls++; rows }, ContentFilter { items, _ -> if (fail) error("受控筛选失败"); items })
        advanceUntilIdle(); fail = true; model.onQueryChanged("Kotlin"); advanceUntilIdle()
        assertNotNull(model.state.value.searchError); assertEquals(rows, model.state.value.visibleItems)
        fail = false; model.retry(); advanceUntilIdle()
        assertNull(model.state.value.searchError); assertEquals(1, calls); assertEquals("Kotlin", model.state.value.visibleQuery)
    }

    @Test fun c06_staleSearchFailureCannotAttachToNewRevision() = runTest(dispatcher) {
        val release = CompletableDeferred<Unit>(); var calls = 0
        val model = model(ContentRepository { calls++; rows }, ContentFilter { items, query ->
            if (query == "旧") withContext(NonCancellable) { release.await(); error("旧筛选失败") }
            items
        })
        advanceUntilIdle(); model.onQueryChanged("旧"); runCurrent(); model.onQueryChanged("新"); model.refresh(); runCurrent()
        release.complete(Unit); advanceUntilIdle()
        assertNull(model.state.value.searchError); assertEquals("新", model.state.value.visibleQuery); assertEquals(2L, model.state.value.visibleRevision)
    }

    @Test fun c10_clearingOwnerCancelsTasksAndClearsKeysWithoutFailure() = runTest(dispatcher) {
        val release = CompletableDeferred<Unit>()
        val model = model { release.await(); rows }; runCurrent()
        assertFalse(model.tasks.value.activeByKey.isEmpty())
        stores.last().clear(); runCurrent(); release.complete(Unit); advanceUntilIdle()
        assertTrue(model.tasks.value.activeByKey.isEmpty()); assertFalse(model.state.value.hasLoaded); assertNull(model.state.value.loadError)
    }

    @Test fun r2_newOwnerResetsQueryAndLoadsAgainAfterRealClose() = runTest(dispatcher) {
        var calls = 0; val repository = ContentRepository { calls++; rows }
        val first = model(repository); advanceUntilIdle(); first.onQueryChanged("Kotlin"); advanceUntilIdle()
        stores.last().clear(); runCurrent()
        val second = model(repository); advanceUntilIdle()
        assertNotSame(first, second); assertEquals("", second.state.value.query); assertEquals(rows, second.state.value.visibleItems); assertEquals(2, calls)
    }

    @Test fun c13_effectsAreNotReplayedAfterNoSubscriberRefresh() = runTest(dispatcher) {
        val model = model { rows }; advanceUntilIdle()
        val effects = mutableListOf<ContentListEffect>()
        val subscription = backgroundScope.launch(dispatcher) { model.effects.collect { effects += it } }
        runCurrent(); assertTrue(effects.isEmpty())
        model.refresh(); runCurrent(); assertEquals(1, effects.size)
        subscription.cancel(); runCurrent(); model.refresh(); advanceUntilIdle()
        val second = backgroundScope.launch(dispatcher) { model.effects.collect { effects += it } }
        runCurrent(); assertEquals(1, effects.size); second.cancel()
    }

    @Test fun c17_twoOwnersUseSameBusinessWithoutSharingMutableState() = runTest(dispatcher) {
        val a = model { rows }; val b = model { rows }; advanceUntilIdle()
        a.onQueryChanged("Kotlin"); b.onQueryChanged("Kotlin"); advanceUntilIdle()
        assertNotSame(a, b); assertEquals(a.state.value, b.state.value)
        a.onQueryChanged("Android"); advanceUntilIdle(); assertEquals("Kotlin", b.state.value.query)
    }

    @Test fun c15_stopDuringBlockedEffectReleasesSenderAndDoesNotReplayOnRestart() = runTest(dispatcher) {
        val model = model { rows }; advanceUntilIdle()
        val owner = object : LifecycleOwner {
            val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle get() = registry
        }
        val handling = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>(); var delivered = 0
        owner.registry.currentState = Lifecycle.State.STARTED
        val collector = backgroundScope.launch(dispatcher) {
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.effects.collect { delivered++; handling.complete(Unit); release.await() }
            }
        }
        runCurrent(); model.refresh(); runCurrent(); assertTrue(handling.isCompleted); assertEquals(1, delivered)
        val waiting = model.refresh(); runCurrent(); assertTrue(waiting.accepted); assertFalse(waiting.job.isCompleted)
        owner.registry.currentState = Lifecycle.State.CREATED; runCurrent()
        assertTrue(waiting.job.isCompleted); assertTrue(model.tasks.value.activeByKey.isEmpty())
        release.complete(Unit); owner.registry.currentState = Lifecycle.State.STARTED; runCurrent()
        assertEquals(1, delivered); collector.cancel(); owner.registry.currentState = Lifecycle.State.DESTROYED
    }

    @Test fun c01_copiesSourceAndVisibleListsInsteadOfBorrowingMutableData() = runTest(dispatcher) {
        val source = rows.toMutableList(); val model = model { source }; advanceUntilIdle(); source.clear()
        assertEquals(rows, model.state.value.sourceItems); assertEquals(rows, model.state.value.visibleItems)
        assertThrows(UnsupportedOperationException::class.java) { (model.state.value.visibleItems as MutableList).clear() }
    }
}
