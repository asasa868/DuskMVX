/**
 * @projectName com.lzq.dusk.compose.overlay
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:42
 * @version 2.6.0
 * @description: 上次崩溃恢复界面
 *
 * 宿主明确开启后才替换首屏，用户选择发送时调用既有诊断接口。
 */
package com.lzq.dusk.compose.overlay

import androidx.annotation.UiThread
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lzq.dusk.R
import com.lzq.dusk.core.di.DuskContainer

/** 在业务内容之前显示恢复操作，非框架活动也可直接复用。 */
@UiThread
@Composable
fun DuskCrashRecoveryHost(content: @Composable () -> Unit) {
    val container = DuskContainer.current()
    val recovery = container.crashRecovery
    val value = recovery?.pending?.collectAsState()?.value
    if (recovery == null || value == null) {
        content()
        return
    }
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(stringResource(R.string.dusk_recovery_message))
        Button(onClick = {
            recovery.finish(value) { fields ->
                container.crashRecoveryReporter?.invoke(fields)
            }
        }) { Text(stringResource(R.string.dusk_recovery_report)) }
        TextButton(onClick = { recovery.finish(value, null) }) { Text(stringResource(R.string.dusk_recovery_skip)) }
    }
}
