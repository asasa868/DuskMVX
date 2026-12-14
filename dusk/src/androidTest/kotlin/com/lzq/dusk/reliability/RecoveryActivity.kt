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
import android.os.Process
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.compose.activity.DuskComposeActivity
import com.lzq.dusk.core.plugin.builtin.CorePlugin
import com.lzq.dusk.core.plugin.builtin.CrashPlugin
import com.lzq.dusk.telemetry.crash.DuskCrashReporter
import com.lzq.dusk.telemetry.plugin.TelemetryPlugin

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
                crashReporter = object : DuskCrashReporter {
                    override fun report(throwable: Throwable, context: Map<String, String>) {
                        if (context["exceptionType"] == IllegalStateException::class.java.name) reports.intValue++
                    }
                }
            }
        }
        DuskMVX.activateDeferred()
    }

    @Composable
    override fun content() {
        Column(Modifier.safeDrawingPadding()) {
            Text("pid=" + Process.myPid())
            Text("reports=" + reports.intValue)
            Button(onClick = { error("恢复测试") }) { Text("触发崩溃") }
            Button(onClick = { finishAndRemoveTask() }) { Text("结束测试") }
        }
    }

    companion object {
        private val reports = mutableIntStateOf(0)
    }
}
