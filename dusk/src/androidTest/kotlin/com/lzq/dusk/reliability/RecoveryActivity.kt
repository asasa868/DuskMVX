/**
 * @projectName com.lzq.dusk.reliability
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:42
 * @version 2.6.0
 * @description: 恢复场景的独立测试进程
 *
 * 驱动进程与页面分离，应用进程真实退出时测试仍可继续。
 */
package com.lzq.dusk.reliability

import android.content.Context
import androidx.activity.viewModels
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.lzq.dusk.compose.page.DuskPagedContent
import com.lzq.dusk.compose.page.rememberDuskPageState
import com.lzq.dusk.core.state.DuskViewModel
import com.lzq.dusk.core.state.PageListController
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import android.os.Process
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.compose.activity.DuskComposeActivity
import com.lzq.dusk.core.plugin.builtin.CorePlugin
import com.lzq.dusk.core.plugin.builtin.CrashPlugin
import com.lzq.dusk.telemetry.crash.DuskCrashReporter
import com.lzq.dusk.telemetry.plugin.TelemetryPlugin
import com.lzq.dusk.telemetry.event.DuskAnalyticsSink

class RecoveryActivity : DuskComposeActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        val app = newBase.applicationContext as android.app.Application
        DuskMVX.initialize(app) {
            install(CorePlugin) { processNameProvider = { it.packageName } }
            install(CrashPlugin) {
                enabled = true
                recoveryEnabled = true
            }
            install(TelemetryPlugin) {
                consent = true
                mainStallMillis = 200
                slowFrameMillis = 100
                sinks.add(DuskAnalyticsSink { event ->
                    if (event.name == "dusk.main.stall") stalls.intValue++
                    if (event.name == "dusk.frame.slow") frames.intValue++
                })
                crashReporter = object : DuskCrashReporter {
                    override fun report(throwable: Throwable, context: Map<String, String>) {
                        if (context["exceptionType"] == IllegalStateException::class.java.name) reports.intValue++
                    }
                }
            }
        }
        DuskMVX.activateDeferred()
    }

    private val model by viewModels<RecoveryModel>()

    @Composable
    override fun content() {
        Column(Modifier.safeDrawingPadding()) {
            val page by model.pages.state.collectAsState()
            val scroll by rememberDuskPageState("scroll", model.saved, LazyListState.Saver) { LazyListState() }
            val filter = rememberDuskPageState("filter", model.saved) { "全部" }
            val scrollPosition by remember(scroll) {
                derivedStateOf { "${scroll.firstVisibleItemIndex}/${scroll.firstVisibleItemScrollOffset}" }
            }
            val scope = rememberCoroutineScope()
            Text("pid=" + Process.myPid())
            Text("reports=" + reports.intValue)
            Button(onClick = {
                stalls.intValue = 0
                frames.intValue = 0
                window.decorView.postOnAnimation {
                    android.os.SystemClock.sleep(650)
                    window.decorView.invalidate()
                }
            }) { Text("阻塞一帧") }
            if (stalls.intValue > 0 && frames.intValue > 0) Text("收到两类告警")
            Button(onClick = { error("恢复测试") }) { Text("触发崩溃") }
            Button(onClick = { finishAndRemoveTask() }) { Text("结束测试") }
            Button(onClick = {
                filter.value = "收藏"
                scope.launch {
                    model.pages.loadMore()?.join()
                    snapshotFlow { scroll.layoutInfo.totalItemsCount }.first { it >= 40 }
                    scroll.scrollToItem(25, 7)
                }
            }) { Text("筛选并翻页") }
            Text("${filter.value}/${page.page}/$scrollPosition")
            DuskPagedContent(model.pages, Modifier.height(180.dp), scroll) { row ->
                Text(filter.value + row, Modifier.height(36.dp))
            }
        }
    }

    companion object {
        private val frames = mutableIntStateOf(0)
        private val stalls = mutableIntStateOf(0)
        private val reports = mutableIntStateOf(0)
    }
}

class RecoveryModel(val saved: SavedStateHandle) : DuskViewModel<Unit, Unit>(Unit, saved) {
    val pages = PageListController(scope = viewModelScope) { page, size ->
        List(size) { (page - 1) * size + it }
    }

    init {
        // region snippet:reliability.cursor
        pages.restoreThrough(saved["cursor"] ?: 1)
        viewModelScope.launch {
            pages.state.collect { if (it.page > 0) saved["cursor"] = it.page }
        }
        // endregion
    }
}
