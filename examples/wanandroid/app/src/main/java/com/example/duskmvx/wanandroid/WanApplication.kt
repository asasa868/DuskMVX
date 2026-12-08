package com.example.duskmvx.wanandroid

import android.app.Application
import com.example.duskmvx.wanandroid.core.*
import com.lzq.dawn.Core
import com.lzq.dawn.DuskMVX
import com.lzq.dawn.Logging
import com.lzq.dawn.util.log.LogUtils

/** 保留宿主应用，通过公开插件入口初始化；日志只在调试包启用。 */
class WanApplication : Application() {
    val storage by lazy { WanStorage(getSharedPreferences("reader-settings",MODE_PRIVATE)) }
    val cookies by lazy { PersistentCookieJar(getSharedPreferences("reader-session",MODE_PRIVATE)) }
    private var base="https://wanandroid.com/"
    private var currentClient: WanClient? = null
    val client: WanClient get() = currentClient ?: WanClient(WanService(base,cookies).getApiService(),storage).also { currentClient=it }
    /** 调试启动参数只覆盖当前进程服务地址，发布构建完全忽略。 */
    fun configureBaseUrl(value: String?) {
        if(BuildConfig.DEBUG && !value.isNullOrBlank() && safeWebUrl(value)) {
            val target=value.trimEnd('/')+"/"
            if(target!=base) { base=target; currentClient=null }
        }
    }
    override fun onCreate() {
        super.onCreate()
        DuskMVX.initialize(this) {
            install(Core) { debug = BuildConfig.DEBUG }
            install(Logging) { enabled = BuildConfig.DEBUG }
        }
        LogUtils.i("暮光阅读初始化完成")
    }
}
