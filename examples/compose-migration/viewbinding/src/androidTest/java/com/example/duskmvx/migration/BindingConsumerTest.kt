package com.example.duskmvx.migration

import android.content.Intent
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.lzq.dusk.R
import com.lzq.dusk.content.ContentBindingActivity
import java.lang.ref.WeakReference
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** 传统视图直接点击控件、修改输入并核对模型与真实呈现。 */
class BindingConsumerTest {
    private val app get() = ApplicationProvider.getApplicationContext<MigrationApplication>()
    // 固定被测应用标识，避免类重载在包可见性查询失败时回退到测试包。
    private fun launchPage(): ActivityScenario<ContentBindingActivity> = ActivityScenario.launch(
        Intent(Intent.ACTION_MAIN).setClassName("com.example.duskmvx.migration.binding", ContentBindingActivity::class.java.name),
    )
    @Before fun reset() { app.requests.set(0); app.creations.set(0); app.failNext = false; app.gate = null; app.latestModel = null }
    private fun waitFor(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 15_000_000_000L
        while (!condition() && System.nanoTime() < deadline) Thread.sleep(20)
        assertTrue("等待受控页面状态超时", condition()); InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    }
    private fun loaded() = waitFor { app.latestModel?.state?.value?.visibleItems?.size == 2 }
    private fun ActivityScenario<ContentBindingActivity>.query(value: String) { onActivity { it.findViewById<EditText>(R.id.content_query).setText(value) } }

    @Test fun c01_c04_c17_c19_javaAndBindingRenderSearchClearWithoutNetwork() {
        launchPage().use { scenario ->
            loaded(); JavaPageProbe.verify(app.latestModel!!, app.latestModel!!)
            scenario.onActivity { activity ->
                val column = activity.findViewById<LinearLayout>(R.id.content_items)
                assertEquals(2, column.childCount); assertTrue((column.getChildAt(0) as Button).text.contains("101"))
            }
            scenario.query("Kotlin"); waitFor { app.latestModel!!.state.value.visibleQuery == "Kotlin" }
            scenario.onActivity { assertEquals(1, it.findViewById<LinearLayout>(R.id.content_items).childCount) }
            scenario.onActivity { it.findViewById<Button>(R.id.content_clear).performClick() }; loaded(); assertEquals(1, app.requests.get())
        }
    }

    @Test fun c07_errorRetryAndLaterFailureKeepRowsAndTime() {
        app.failNext = true
        launchPage().use { scenario ->
            waitFor { app.latestModel?.state?.value?.loadError != null }
            scenario.onActivity { assertTrue(it.findViewById<TextView>(R.id.content_error).text.contains("受控加载失败")); it.findViewById<Button>(R.id.content_retry).performClick() }
            loaded(); val time = app.latestModel!!.state.value.lastSuccessAt; app.failNext = true
            scenario.onActivity { it.findViewById<Button>(R.id.content_refresh).performClick() }; waitFor { app.latestModel!!.state.value.loadError != null }
            scenario.onActivity { assertEquals(2, it.findViewById<LinearLayout>(R.id.content_items).childCount) }
            assertEquals(time, app.latestModel!!.state.value.lastSuccessAt); assertEquals(3, app.requests.get())
        }
    }

    @Test fun c11_recreateRetainsModelAndQueryWithoutLoad() {
        launchPage().use { scenario ->
            loaded(); scenario.query("Kotlin"); waitFor { app.latestModel!!.state.value.visibleQuery == "Kotlin" }
            val model = app.latestModel; scenario.recreate(); assertSame(model, app.latestModel)
            scenario.onActivity { assertEquals("Kotlin", it.findViewById<EditText>(R.id.content_query).text.toString()) }
            assertEquals(1, app.requests.get()); assertEquals(1, app.creations.get())
        }
    }

    @Test fun c09_c10_c11_stoppedInFlightRequestSurvivesRecreateAndCloseCancelsIt() {
        val gate = CompletableDeferred<Unit>(); app.gate = gate
        val scenario = launchPage()
        waitFor { app.requests.get() == 1 }; val model = app.latestModel!!
        scenario.moveToState(Lifecycle.State.CREATED); assertFalse(model.tasks.value.activeByKey.isEmpty())
        scenario.moveToState(Lifecycle.State.RESUMED); scenario.recreate(); assertSame(model, app.latestModel); assertEquals(1, app.requests.get())
        scenario.close(); waitFor { model.tasks.value.activeByKey.isEmpty() }; gate.complete(Unit)
        assertFalse(model.state.value.hasLoaded); assertNull(model.state.value.loadError)
    }

    @Test fun r2_realCloseThenReenterResetsQueryAndFetchesAgain() {
        val first = launchPage(); loaded(); first.query("Kotlin")
        waitFor { app.latestModel!!.state.value.query == "Kotlin" }; val old = app.latestModel; first.close()
        launchPage().use { loaded(); assertNotSame(old, app.latestModel); assertEquals("", app.latestModel!!.state.value.query); assertEquals(2, app.requests.get()) }
    }

    @Test fun c16_hostOpensClickedItemOnceAcrossRendersAndResume() {
        NavigationEvidence().use { navigation ->
            launchPage().use { scenario ->
                loaded()
                scenario.onActivity { activity ->
                    val row = activity.findViewById<LinearLayout>(R.id.content_items).getChildAt(0)
                    assertEquals("content-item-101", row.tag)
                    assertTrue(row.performClick())
                }
                repeat(20) { index -> scenario.query(if (index % 2 == 0) "Android" else "Kotlin") }
                scenario.moveToState(Lifecycle.State.CREATED)
                scenario.moveToState(Lifecycle.State.RESUMED)
                assertEquals(listOf("https://example.com/101"), navigation.opened)
                assertEquals(1, app.requests.get())
            }
        }
    }

    @Test fun c09_stoppedPageKeepsRenderedStateAndResumeShowsLatest() {
        launchPage().use { scenario ->
            loaded()
            val model = app.latestModel!!
            waitFor { model.tasks.value.activeByKey.isEmpty() }
            var before = ""
            scenario.onActivity { before = it.findViewById<TextView>(R.id.content_status).text.toString() }
            scenario.moveToState(Lifecycle.State.CREATED)
            InstrumentationRegistry.getInstrumentation().runOnMainSync { model.onQueryChanged("Kotlin") }
            waitFor { model.state.value.visibleQuery == "Kotlin" && model.tasks.value.activeByKey.isEmpty() }
            scenario.onActivity {
                assertEquals(before, it.findViewById<TextView>(R.id.content_status).text.toString())
                assertEquals(2, it.findViewById<LinearLayout>(R.id.content_items).childCount)
            }
            scenario.moveToState(Lifecycle.State.RESUMED)
            waitFor {
                var count = 0
                scenario.onActivity { count = it.findViewById<LinearLayout>(R.id.content_items).childCount }
                count == 1
            }
            scenario.onActivity { assertTrue(it.findViewById<TextView>(R.id.content_status).text.contains("呈现查询：Kotlin")) }
            assertEquals(1, app.requests.get())
        }
    }

    @Test fun c18_destroyedActivityAndBindingAreNotRetainedByModel() {
        var activityRef: WeakReference<ContentBindingActivity>? = null
        var viewRef: WeakReference<android.view.View>? = null
        val scenario = launchPage(); loaded()
        val model = app.latestModel!!
        scenario.onActivity { activityRef = WeakReference(it); viewRef = WeakReference(it.findViewById(R.id.content_items)) }
        scenario.close()
        repeat(30) { if (activityRef!!.get() != null || viewRef!!.get() != null) { Runtime.getRuntime().gc(); System.runFinalization(); Thread.sleep(100) } }
        // 失败时同样保留堆证据，不能只留下“弱引用尚存”的结论。
        exportHeap(app, "binding-destroyed")
        assertNull("旧页面仍可达", activityRef!!.get()); assertNull("旧绑定视图仍可达", viewRef!!.get())
        assertTrue(model.tasks.value.activeByKey.isEmpty())
        assertTrue(model.tasks.value.activeByKey.isEmpty())
    }
}
