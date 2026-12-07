package com.example.duskmvx.migration

import android.content.Intent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.main_compose.MainActivity
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** 直接运行真实页面和公开归档，不把静态截图充作生命周期证明。 */
class ComposeConsumerTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<MigrationApplication>()
    // 明确目标应用，生命周期断言仍由 ActivityScenario 管理。
    private fun launchPage(): ActivityScenario<MainActivity> = ActivityScenario.launch(
        Intent(Intent.ACTION_MAIN).setClassName("com.example.duskmvx.migration.compose", MainActivity::class.java.name),
    )
    @Before fun reset() { app.requests.set(0); app.creations.set(0); app.failNext = false; app.gate = null; app.latestModel = null }
    private fun loaded() { compose.waitUntil(15_000) { app.latestModel?.state?.value?.visibleItems?.size == 2 }; compose.waitForIdle() }

    @Test fun c01_c02_c04_c19_realPageTwentyInputsDoNotReload() {
        launchPage().use {
            loaded(); compose.onNodeWithText("101 · Android 生命周期").assertExists()
            repeat(20) { index -> compose.onNodeWithTag("content-query").performTextReplacement(if (index % 2 == 0) "Android" else "Kotlin"); compose.waitForIdle() }
            compose.waitUntil { app.latestModel!!.state.value.visibleQuery == "Kotlin" }
            compose.onNodeWithText("102 · Kotlin 任务策略").assertExists()
            assertEquals(1, app.requests.get()); assertEquals(1, app.creations.get())
            compose.onNodeWithTag("content-clear").performClick(); loaded(); assertEquals(1, app.requests.get())
        }
    }

    @Test fun c07_firstErrorRetryAndRefreshFailurePreserveData() {
        app.failNext = true
        launchPage().use {
            compose.waitUntil(15_000) { app.latestModel?.state?.value?.loadError != null }
            compose.onNodeWithTag("content-retry").performClick(); loaded()
            val time = app.latestModel!!.state.value.lastSuccessAt
            app.failNext = true; compose.onNodeWithTag("content-refresh").performClick()
            compose.waitUntil { app.latestModel!!.state.value.loadError != null }
            compose.onNodeWithText("101 · Android 生命周期").assertExists()
            assertEquals(time, app.latestModel!!.state.value.lastSuccessAt); assertEquals(3, app.requests.get())
        }
    }

    @Test fun c05_twentyRefreshClicksOnlyStartOneRequestUntilCompletion() {
        launchPage().use {
            loaded(); val gate = CompletableDeferred<Unit>(); app.gate = gate
            try {
                repeat(20) { compose.onNodeWithTag("content-refresh").performClick() }
                compose.waitUntil { app.requests.get() == 2 }; assertEquals(2, app.requests.get())
                gate.complete(Unit); compose.waitUntil { app.latestModel!!.tasks.value.activeByKey.isEmpty() }
                compose.onNodeWithTag("content-refresh").performClick(); compose.waitUntil { app.requests.get() == 3 }
            } finally { gate.complete(Unit); app.gate = null }
        }
    }

    @Test fun c18_destroyedComposeActivityIsNotRetainedByModel() {
        var reference: java.lang.ref.WeakReference<MainActivity>? = null
        val scenario = launchPage(); loaded(); val model = app.latestModel!!
        scenario.onActivity { reference = java.lang.ref.WeakReference(it) }; scenario.close()
        repeat(30) { if (reference!!.get() != null) { Runtime.getRuntime().gc(); System.runFinalization(); Thread.sleep(100) } }
        assertNull("旧组合页面仍可达", reference!!.get()); assertTrue(model.tasks.value.activeByKey.isEmpty())
        exportHeap(app, "compose-destroyed")
        assertTrue(model.tasks.value.activeByKey.isEmpty())
    }

    @Test fun c11_completedRequestRecreateKeepsIdentityQueryAndNoExtraLoad() {
        launchPage().use { scenario ->
            loaded(); compose.onNodeWithTag("content-query").performTextReplacement("Kotlin")
            compose.waitUntil { app.latestModel!!.state.value.visibleQuery == "Kotlin" }
            val model = app.latestModel; scenario.recreate(); compose.waitForIdle()
            assertSame(model, app.latestModel); assertEquals(1, app.requests.get()); assertEquals(1, app.creations.get())
            compose.onNodeWithText("102 · Kotlin 任务策略").assertExists()
            assertEquals("Kotlin", app.latestModel!!.state.value.query)
        }
    }

    @Test fun c10_c11_inFlightRequestSurvivesStopAndRecreateThenClearsOnClose() {
        val gate = CompletableDeferred<Unit>(); app.gate = gate
        val scenario = launchPage()
        try {
            compose.waitUntil(15_000) { app.requests.get() == 1 }; val model = app.latestModel!!
            scenario.moveToState(Lifecycle.State.CREATED)
            assertFalse(model.tasks.value.activeByKey.isEmpty())
            scenario.moveToState(Lifecycle.State.RESUMED); scenario.recreate()
            assertSame(model, app.latestModel); assertEquals(1, app.requests.get()); gate.complete(Unit); loaded()
            assertTrue(model.tasks.value.activeByKey.isEmpty())
        } finally { scenario.close(); gate.complete(Unit) }
    }

    @Test fun r2_realCloseThenReenterCreatesNewModelAndResetsQuery() {
        val first = launchPage()
        loaded(); compose.onNodeWithTag("content-query").performTextReplacement("Kotlin")
        compose.waitUntil { app.latestModel!!.state.value.query == "Kotlin" }; val old = app.latestModel; first.close()
        launchPage().use { loaded(); assertNotSame(old, app.latestModel); assertEquals("", app.latestModel!!.state.value.query); assertEquals(2, app.requests.get()) }
    }

    @Test fun c09_c13_backgroundRefreshReturnsLatestWithoutRestartingModel() {
        launchPage().use { scenario ->
            loaded(); val model = app.latestModel!!; scenario.moveToState(Lifecycle.State.CREATED)
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync { model.refresh() }
            compose.waitUntil(15_000) { model.state.value.sourceRevision == 2L && model.tasks.value.activeByKey.isEmpty() }
            scenario.moveToState(Lifecycle.State.RESUMED); loaded(); assertSame(model, app.latestModel); assertEquals(2, app.requests.get())
            compose.onNodeWithTag("content-status").assertExists()
        }
    }

    @Test fun c16_hostOpensClickedItemOnceAcrossRecompositionAndResume() {
        NavigationEvidence().use { navigation ->
            launchPage().use { scenario ->
                loaded()
                compose.onNodeWithTag("content-item-101").performClick()
                repeat(20) { index ->
                    compose.onNodeWithTag("content-query").performTextReplacement(if (index % 2 == 0) "Android" else "Kotlin")
                    compose.waitForIdle()
                }
                scenario.moveToState(Lifecycle.State.CREATED)
                scenario.moveToState(Lifecycle.State.RESUMED)
                compose.waitForIdle()
                assertEquals(listOf("https://example.com/101"), navigation.opened)
                assertEquals(1, app.requests.get())
            }
        }
    }
}
