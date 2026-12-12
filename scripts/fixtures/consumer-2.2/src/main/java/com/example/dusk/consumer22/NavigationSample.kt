/**
 * @projectName com.example.dusk.consumer22
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 21:10
 * @version 2.2.0
 * @description: 导航能力示例
 *
 * 覆盖 2.2 新增的强类型路由、分栏承载、深链、守卫链、H5 一等目的地、
 * 后端路由配置与页面指令解析；所有片段都是可编译的真实消费代码。
 */
package com.example.dusk.consumer22

import android.net.Uri
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.lzq.dusk.navigation.DuskNavigation
import com.lzq.dusk.navigation.config.DuskRouteConfigOrigin
import com.lzq.dusk.navigation.config.DuskRouteConfigSource
import com.lzq.dusk.navigation.controller.DuskNavController
import com.lzq.dusk.navigation.deeplink.DuskDeepLink
import com.lzq.dusk.navigation.guard.DuskNavGuard
import com.lzq.dusk.navigation.guard.DuskNavGuardResult
import com.lzq.dusk.navigation.h5.DuskH5Destination
import com.lzq.dusk.navigation.h5.DuskH5Route
import com.lzq.dusk.navigation.host.DuskNavHost
import com.lzq.dusk.navigation.payload.DuskRoutePayload
import com.lzq.dusk.navigation.payload.DuskRoutePayloadDecoder
import com.lzq.dusk.navigation.payload.DuskRouteRegistry
import com.lzq.dusk.navigation.payload.DuskRouteResolution
import com.lzq.dusk.navigation.route.DuskRoute
import com.lzq.dusk.navigation.route.DuskRouteResult
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

// region snippet:navigation.routes
/** 首页路由：无字段的数据对象同样可序列化。 */
@Serializable
data object HomeRoute : DuskRoute

/** 文章详情路由：字段必须可序列化，进程重建后返回栈才能恢复。 */
@Serializable
data class ArticleRoute(val id: String) : DuskRoute

/** 设置页路由。 */
@Serializable
data object SettingsRoute : DuskRoute
// endregion

// region snippet:navigation.host
/**
 * 最小导航装配：列表页与详情页共用同一个场景键，宽屏自动并排，窄屏保持单栏。
 * `DuskNavHost` 默认已附加列表-详情策略，这里显式传入键名便于两页配对。
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun ConsumerNavHost(controller: DuskNavController) {
    DuskNavHost(controller = controller) {
        entry<HomeRoute>(metadata = ListDetailSceneStrategy.listPane(sceneKey = "reader")) {
            Text("文章列表")
        }
        entry<ArticleRoute>(metadata = ListDetailSceneStrategy.detailPane(sceneKey = "reader")) { route ->
            Text("文章 ${route.id}")
        }
        entry<SettingsRoute> {
            Text("设置")
        }
        entry<DuskH5Route> { route ->
            // H5 页与原生页同为返回栈条目：白名单、域外策略与 JSBridge 都由容器统一处理。
            DuskH5Destination(route = route, controller = controller)
        }
    }
}
// endregion

// region snippet:navigation.result
/** 接收上一页回传：载荷类型由调用方传入序列化器，框架不做反射。 */
@Composable
fun ObserveSearchResult(controller: DuskNavController, onKeyword: (String) -> Unit) {
    LaunchedEffect(controller) {
        controller.results(String.serializer()).collect { keyword -> onKeyword(keyword) }
    }
}

/** 结束当前页并回传一个字符串载荷。 */
fun finishWithKeyword(controller: DuskNavController, keyword: String) {
    val payload = Json.encodeToString(String.serializer(), keyword)
    controller.finish(DuskRouteResult(key = "search", payload = payload))
}
// endregion

// region snippet:navigation.guard
/** 登录守卫：挂起函数里可以做任意 IO，拒绝时按重定向或取消处理。 */
class LoginGuard(private val signedIn: () -> Boolean) : DuskNavGuard {
    override suspend fun intercept(target: DuskRoute, from: DuskRoute?): DuskNavGuardResult =
        if (signedIn()) DuskNavGuardResult.Proceed else DuskNavGuardResult.Redirect(SettingsRoute)
}
// endregion

// region snippet:navigation.deep-link
/** 声明 `dusk://article/{id}`：只按 scheme、host 与命名段匹配，不编译正则。 */
val articleDeepLink = DuskDeepLink(scheme = "dusk", host = "article", pathPattern = "/{id}") { params ->
    params["id"]?.let(::ArticleRoute)
}

/** 外部入口：Activity 的 `onCreate` / `onNewIntent` 把 URI 交给框架，命中后才经守卫链入栈。 */
fun dispatchDeepLink(uri: Uri): Boolean = DuskNavigation.handleDeepLink(uri)
// endregion

// region snippet:navigation.h5-route
/** 原生 → H5：地址必须命中白名单主机，否则按域外策略拒绝或转系统浏览器。 */
fun openHelp(controller: DuskNavController, url: String) {
    controller.navigate(DuskH5Route(url = url, title = "帮助"))
}
// endregion

// region snippet:navigation.route-config
/** 远端配置来源：失败返回空值或抛异常，框架自动回退持久化缓存与内置默认值。 */
fun remoteRouteConfigSource(load: suspend () -> String?): DuskRouteConfigSource =
    DuskRouteConfigSource { load() }

/** 当前生效配置来源：REMOTE / CACHE / DEFAULT，可在设置页做诊断展示。 */
fun routeConfigOrigin(): DuskRouteConfigOrigin = DuskNavigation.routeConfigState().value.origin
// endregion

// region snippet:navigation.route-config-json
/** 远端下发的配置示例：一条启用规则、一条禁用规则，未知页面回首页。 */
val sampleRouteConfigJson: String = """
    {
      "version": 2,
      "routes": [
        {
          "id": "article",
          "enabled": true,
          "minAppVersion": "2.2.0",
          "deepLinks": [{ "scheme": "dusk", "host": "article", "path": "/{id}" }],
          "h5Hosts": ["help.example.com"]
        },
        { "id": "search", "enabled": false }
      ],
      "fallback": { "type": "home" }
    }
""".trimIndent()
// endregion

// region snippet:navigation.payload
/** 页面注册表：序列化器形态覆盖常规页面，手写函数形态留给自有参数结构。 */
fun registerPages(registry: DuskRouteRegistry) {
    registry.register("article", ArticleRoute.serializer())
    registry.register("help") { params ->
        DuskH5Route(url = params?.get("url")?.jsonPrimitive?.content.orEmpty())
    }
}

/** 有参、无参与未知页面都收敛到同一个解析入口，不在宿主侧分叉。 */
fun resolvePageCommand(raw: String): DuskRouteResolution = DuskNavigation.resolve(raw)
// endregion

// region snippet:navigation.payload-decoder
/** 自有协议逃生口：把任意字段结构收敛成 `{"page","params"}` 契约。 */
class InternalPayloadDecoder : DuskRoutePayloadDecoder {
    override fun decode(raw: String): DuskRoutePayload {
        val legacy = Json.parseToJsonElement(raw).jsonObject
        return DuskRoutePayload(
            page = legacy["target"]?.jsonPrimitive?.content.orEmpty(),
            params = legacy["args"] as? JsonObject,
        )
    }
}
// endregion
