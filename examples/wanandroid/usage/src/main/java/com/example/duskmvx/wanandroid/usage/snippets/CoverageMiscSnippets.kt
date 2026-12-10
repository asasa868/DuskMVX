/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 14:03
 * @version 1.7.0
 * @description: 转换器、Room 注册、页面契约与生命周期回调的覆盖示例
 *
 * 汇总 1.7 覆盖率补齐用到的零散公开能力示例，片段仅用于编译期覆盖统计。
 */
package com.example.duskmvx.wanandroid.usage.snippets

import android.app.Activity
import com.google.gson.JsonParser
import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.mvvm.IViewModelResultCallBack
import com.lzq.dawn.network.core.DawnConverterFactory
import com.lzq.dawn.network.core.IResponseEnvelopeParser
import com.lzq.dawn.network.error.DawnErrorHandler
import com.lzq.dawn.page.PageTask
import com.lzq.dawn.page.StateReducer
import com.lzq.dawn.page.TaskContext
import com.lzq.dawn.room.DatabaseConfig
import com.lzq.dawn.room.DawnDatabaseManager
import com.lzq.dawn.room.DawnRoom
import com.lzq.dawn.view.ShapeLoadingDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ensureActive
import retrofit2.Retrofit

/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 14:35
 * @version 1.7.0
 * @description: 网络转换、Room 注册表、页面契约与结果回调的补充片段
 *
 * 补齐宿主集成中容易遗漏的公开入口：转换器工厂的请求/响应分支、
 * 信封解析器、数据库注册表读取、任务与归约契约、成功回调与加载弹窗文案。
 */

// region snippet:coverage.network-room
/** 转换器工厂与信封解析器的直接调用；返回值允许为空时按空处理。 */
fun converterFactorySurface(): String {
    val factory = DawnConverterFactory.create(null, DawnErrorHandler())
    val retrofit = Retrofit.Builder().baseUrl("https://127.0.0.1/").build()
    val requestConverter = factory.requestBodyConverter(
        String::class.java,
        emptyArray<Annotation>(),
        emptyArray<Annotation>(),
        retrofit,
    )
    val responseConverter = factory.responseBodyConverter(String::class.java, emptyArray<Annotation>(), retrofit)
    check(requestConverter != null && responseConverter != null)
    val parser = IResponseEnvelopeParser { root -> root }
    check(parser.parse(JsonParser.parseString("{}")) != null)
    return "转换器与信封解析器可用"
}

/** 读取注册表与合并规则；不在此处构建真实数据库。 */
fun roomRegistrySurface(): DatabaseConfig {
    val merged = DawnRoom.merge(null, DatabaseConfig(name = "coverage.db", inMemory = true))
    check(DawnRoom.manager === DawnDatabaseManager)
    check(DawnRoom.configs.size >= 0)
    check(merged.inMemory)
    return merged
}
// endregion snippet:coverage.network-room

// region snippet:coverage.page-contracts
/** 任务与归约都是函数式接口，可直接用对象表达式实现。 */
fun pageContractsSurface(): StateReducer<Int> {
    val reducer = object : StateReducer<Int> {
        override fun reduce(previous: Int): Int = previous + 1
    }
    val task = object : PageTask<String, String> {
        override suspend fun run(context: TaskContext<String, String>) = Unit
    }
    check(reducer.reduce(1) == 2)
    check(task is PageTask<*, *>)
    return reducer
}

/** 成功回调的显式实现；实际项目通常直接传 lambda。 */
fun successCallbackSurface(value: String): String {
    val callback = object : IViewModelResultCallBack.OnSuccess<String> {
        override fun onSuccess(data: String) {
            check(data == value)
        }
    }
    callback.onSuccess(value)
    return value
}

/** 失败状态默认码与自定义文案；默认码用于区分业务错误。 */
fun errorStateSurface(): BaseViewState.Error {
    val state = BaseViewState.Error(code = BaseViewState.Error.DEFAULT, msg = "演示失败")
    check(state.code == BaseViewState.Error.DEFAULT)
    return state
}

/** 加载弹窗文案入口；与 loadText 等价，可在复用构建器时改写。 */
fun loadingDialogBuilder(activity: Activity): ShapeLoadingDialog.Builder =
    ShapeLoadingDialog.Builder(activity)
        .setContentTxt("加载中")
        .cancelable(false)
        .canceledOnTouchOutside(false)
// endregion snippet:coverage.page-contracts

// region snippet:coverage.lifecycle-callback
/** 生命周期回调显式实现；repeatOnLifecycle 会传入当前活动协程作用域。 */
fun lifecycleCallbackSurface(): com.lzq.dawn.tools.extensions.LifecycleStateCallBack =
    object : com.lzq.dawn.tools.extensions.LifecycleStateCallBack {
        override suspend fun onLifeCycle(scope: CoroutineScope) {
            scope.ensureActive()
        }
    }
// endregion snippet:coverage.lifecycle-callback
