/**
 * @projectName com.example.duskmvx.wanandroid.ui.modules.common
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:01
 * @version 2.10.0
 * @description: 业务页面共用的滚动容器与操作状态
 *
 * 统一标题语义、触控面积和异步操作防重入，取消信号交还宿主。
 */
package com.example.duskmvx.wanandroid.ui.modules.common

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.token.DuskSpacing
import com.lzq.dusk.ui.token.DuskDensity
import kotlinx.coroutines.*

@Composable
internal fun ModulePage(title: String, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState()).padding(DuskDensity.page),
        verticalArrangement = Arrangement.spacedBy(DuskSpacing.md),
    ) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        content()
    }
}

@Composable
internal fun Action(label: String, enabled: Boolean = true, primary: Boolean = false, click: () -> Unit) {
    DuskButton(
        label, click, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled,
        variant = if (primary) DuskButtonVariant.PRIMARY else DuskButtonVariant.SECONDARY,
    )
}

internal class Operation(private val scope: CoroutineScope) {
    var busy by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    fun start(block: suspend () -> Boolean) {
        if (busy) return
        busy = true
        failed = false
        scope.launch {
            try {
                failed = !block()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                failed = true
            } finally {
                busy = false
            }
        }
    }
}

@Composable
internal fun rememberOperation(): Operation {
    val scope = rememberCoroutineScope()
    return remember(scope) { Operation(scope) }
}

@Composable
internal fun Notice(text: String) {
    Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}
