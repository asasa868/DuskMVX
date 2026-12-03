package com.example.duskmvx.plugins

import android.app.Activity
import android.app.Application
import android.content.res.Configuration
import android.os.Bundle
import android.widget.TextView
import com.lzq.dawn.*
import com.lzq.dawn.base.app.BaseApplicationLifecycle
import com.lzq.dawn.util.log.LogUtils
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.ServiceLoader
import java.util.concurrent.TimeUnit

/** 启动后实际校验插件、服务和日志；状态栏文字只是展示，验收取真实断言与输出。 */
class PluginExampleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val status = TextView(this).apply { text = "正在校验插件初始化" }
        setContentView(status)
        val token = intent.getStringExtra("evidenceToken") ?: "manual"
        Thread({
            val result = try {
                verifyRuntime(token).put("passed", true)
            } catch (failure: Throwable) {
                JSONObject().put("passed", false).put("error", failure.javaClass.simpleName + ":" + failure.message)
            }.put("token", token).put("variant", BuildConfig.FLAVOR + BuildConfig.BUILD_TYPE)
                .put("sdk", android.os.Build.VERSION.SDK_INT).put("pid", android.os.Process.myPid())
                .put("aarSha256", BuildConfig.CANDIDATE_AAR_SHA256)
            android.util.Log.i("DUSK_PLUGIN_R8", result.toString())
            runOnUiThread { status.text = if (result.optBoolean("passed")) "插件初始化校验通过" else "校验失败，请查看日志" }
        }, "plugin-example-verification").start()
    }

    private fun verifyRuntime(token: String): JSONObject {
        val checks = Checks()
        val host = application as PluginExampleApplication
        val configuration = exampleConfiguration()
        checks.expect(host.initializationResult == DawnInitializationResult.APPLIED, "首次完整应用")
        val initial = DuskMVX.snapshot()
        checks.expect(initial.bound && initial.source == DawnInitializationSource.EXPLICIT, "宿主与来源")
        checks.expect(initial.committedConfiguration == configuration, "已提交配置")
        checks.expect(initial.debugEnabled == BuildConfig.FRAMEWORK_DEBUG, "独立调试标志")
        checks.expect(initial.currentLogEnabled == configuration.logging?.enabled, "实际日志初值")
        checks.expect(DuskMVX.initialize(host, exampleConfiguration()) == DawnInitializationResult.ALREADY_APPLIED, "同值幂等")
        val different = DawnConfiguration.Builder().apply {
            install(Core) { debug = !BuildConfig.FRAMEWORK_DEBUG }
            if (BuildConfig.LOGGING_MODE != 0) install(Logging) { enabled = BuildConfig.LOGGING_MODE == 2 }
        }.build()
        checks.expect(DuskMVX.initialize(host, different) == DawnInitializationResult.CONFIGURATION_CONFLICT, "异配置冲突")
        checks.expect(DuskMVX.initialize(Application(), configuration) == DawnInitializationResult.HOST_CONFLICT, "异宿主冲突")
        checks.expect(DuskMVX.snapshot().committedConfiguration == configuration, "冲突保留旧配置")
        DawnBridge.init(host, !BuildConfig.FRAMEWORK_DEBUG)
        checks.expect(DuskMVX.snapshot().debugEnabled == BuildConfig.FRAMEWORK_DEBUG, "旧入口不覆盖显式配置")

        checks.expect(ExampleCallbacks.events.isEmpty(), "普通宿主未自动分发模块")
        val services = ServiceLoader.load(BaseApplicationLifecycle::class.java, BaseApplicationLifecycle::class.java.classLoader).toList()
        checks.expect(services.size == 2, "真实发现两个服务")
        val foreground = mutableListOf<String>()
        services.forEach { service ->
            service.attachBaseContext(host.baseContext)
            service.onCreate(host)
            service.onConfigurationChanged(Configuration(resources.configuration))
            service.onLowMemory(host)
            foreground += service.initForeground().map { it() }
            service.initBackground()
            service.onTerminate(host)
        }
        checks.expect(ExampleCallbacks.events == listOf("attach", "create", "configuration", "lowMemory", "foregroundRequested", "foregroundExecuted", "background", "terminate"), "八个实际回调及任务")
        checks.expect(foreground.count { it == "前台任务已完成" } == 1, "前台任务真实执行")
        checks.expect(DuskMVX.snapshot().committedConfiguration == configuration, "框架服务不覆盖插件配置")

        if (BuildConfig.LOGGING_MODE == 0) {
            checks.expect(DuskMVX.snapshot().currentLogEnabled == null, "未安装日志保持未知")
            val withLogging = DawnConfiguration.Builder().apply { install(Logging) }.build()
            checks.expect(DuskMVX.initialize(host, withLogging) == DawnInitializationResult.CONFIGURATION_CONFLICT, "后加日志插件冲突")
            checks.expect(DuskMVX.snapshot().currentLogEnabled == null, "冲突不准备日志")
        }

        val stable = DuskMVX.snapshot()
        val storage = listOfNotNull(filesDir, cacheDir, getExternalFilesDir(null), externalCacheDir)
        val filesBefore = fingerprints(storage)
        val callbacksBefore = ExampleCallbacks.events.toList()
        val handler = Thread.getDefaultUncaughtExceptionHandler()
        android.util.Log.i("DUSK_PLUGIN_R8", token + " SNAPSHOT_BEGIN")
        repeat(50) { checks.expect(DuskMVX.snapshot() == stable, "只读快照不变") }
        android.util.Log.i("DUSK_PLUGIN_R8", token + " SNAPSHOT_END")
        checks.expect(filesBefore == fingerprints(storage), "快照不创建或改写文件及目录")
        checks.expect(callbacksBefore == ExampleCallbacks.events, "快照不分发回调")
        checks.expect(handler === Thread.getDefaultUncaughtExceptionHandler(), "快照不安装崩溃处理器")
        val sanitized = stable.toString()
        checks.expect(!sanitized.contains(packageName) && !sanitized.contains(filesDir.path) && !sanitized.contains(host.javaClass.name), "快照脱敏")
        checks.expect(stable.processRole == DawnProcessRole.MAIN, "进程角色已缓存")
        val logging = if (BuildConfig.LOGGING_MODE == 0) JSONObject().put("notAccessed", true) else verifyLogging(token, checks, storage)
        checks.expect(DuskMVX.snapshot() == stable, "日志调用不改初始化快照")
        return JSONObject().put("checks", checks.names.size).put("checkNames", JSONArray(checks.names.distinct()))
            .put("serviceCount", services.size).put("callbackCount", ExampleCallbacks.events.size)
            .put("loggingInstalled", configuration.logging != null)
            .put("initialLogEnabled", initial.currentLogEnabled ?: JSONObject.NULL)
            .put("snapshotReads", 50).put("debugEnabled", initial.debugEnabled).put("logging", logging)
    }

    private fun verifyLogging(token: String, checks: Checks, storage: List<File>): JSONObject {
        val enabled = BuildConfig.LOGGING_MODE == 2
        checks.expect(DuskMVX.snapshot().currentLogEnabled == enabled, "安装应用实际总开关")
        val normal = LogProbe(token + "_NORMAL")
        val explicitFile = LogProbe(token + "_FILE")
        val before = fingerprints(storage)
        LogUtils.dTag("DUSK_PLUGIN_LOG", normal)
        LogUtils.file("DUSK_PLUGIN_LOG", explicitFile)
        checks.expect(normal.evaluations == if (enabled) 1 else 0, "普通日志格式化受总开关控制")
        checks.expect(explicitFile.evaluations == if (enabled) 1 else 0, "显式文件格式化受总开关控制")
        if (enabled) {
            awaitFile(explicitFile.marker)
            checks.expect(logContents().contains(explicitFile.marker), "开启时真实文件写入完成")
            checks.expect(!logContents().contains(normal.marker), "默认普通日志不额外写文件")
        } else {
            // 关闭时连消息格式化都没有发生，不能进入后续文件排队；另核对实际文件系统。
            checks.expect(before == fingerprints(storage), "关闭时普通及显式文件入口无文件副作用")
            checks.expect(LogUtils.logFiles.isEmpty(), "关闭时没有日志文件")
        }
        checks.expect(DuskMVX.initialize(application, exampleConfiguration()) == DawnInitializationResult.ALREADY_APPLIED, "日志调用后仍为幂等")
        checks.expect(DuskMVX.snapshot().currentLogEnabled == enabled, "幂等保持实际总开关")
        return JSONObject().put("normalEvaluations", normal.evaluations).put("fileEvaluations", explicitFile.evaluations)
            .put("fileMarkerPresent", enabled && logContents().contains(explicitFile.marker))
    }

    private fun awaitFile(marker: String) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12)
        while (!logContents().contains(marker)) {
            check(System.nanoTime() < deadline) { "等待真实文件标记超时" }
            Thread.sleep(25)
        }
    }

    private fun logContents(): String = LogUtils.logFiles.joinToString("\n") { it.readText() }

    private fun fingerprints(directories: List<File>): Map<String, String> = directories.flatMapIndexed { index, directory ->
        directory.walkTopDown().map { file ->
            (index.toString() + ":" + file.relativeTo(directory).path) to if (file.isDirectory) "directory" else
                MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { value -> "%02x".format(value) }
        }.toList()
    }.toMap()

    private class LogProbe(val marker: String) {
        var evaluations = 0
        override fun toString(): String { evaluations++; return marker }
    }

    private class Checks {
        val names = mutableListOf<String>()
        fun expect(condition: Boolean, label: String) { check(condition) { label }; names.add(label) }
    }
}
