/**
 * @projectName com.lzq.dusk.ui.component.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:44
 * @version 2.6.0
 * @description: 图片上传与九宫格
 *
 * 宿主负责选图与传输，组件负责禁重、异常反馈和取消传播。
 */
package com.lzq.dusk.ui.component.media

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import android.net.Uri
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.token.DuskSpacing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** 上传中禁用按钮，离开组合后取消正在执行的任务。 */
@Composable
fun DuskUpload(source: Uri?, label: String, transfer: suspend (Uri) -> Unit, onError: (Exception) -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val report by rememberUpdatedState(onError)
    DuskButton(label, onClick = {
        if (source != null && !busy) {
            busy = true
            scope.launch {
                try {
                    transfer(source)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    report(failure)
                } finally {
                    busy = false
                }
            }
        }
    }, modifier = modifier, enabled = source != null, loading = busy)
}

/** 仅展示前九项，末行补空位保持等宽，图片内容和描述由宿主提供。 */
@Composable
fun <T> DuskImageGrid(items: List<T>, modifier: Modifier = Modifier, image: @Composable BoxScope.(T) -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DuskSpacing.xs)) {
        items.take(9).chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DuskSpacing.xs)) {
                row.forEach { item -> Box(Modifier.weight(1f).aspectRatio(1f)) { image(item) } }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
