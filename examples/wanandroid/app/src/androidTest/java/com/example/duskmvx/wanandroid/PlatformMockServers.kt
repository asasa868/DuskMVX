/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12
 * @version 2.2.0
 * @description: 设备用例使用的本地受控服务
 *
 * H5 帮助页固定占用 18080 端口，因为导航插件的白名单在安装期冻结；
 * 后端路由配置使用随机端口，由用例把地址写入示例私有偏好。
 */
package com.example.duskmvx.wanandroid

import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest

/** 帮助页服务：按 query 触发 JSBridge 的导航或结果回传。 */
class HelpHtmlServer : AutoCloseable {
    val server = MockWebServer()

    init {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = MockResponse()
                .setHeader("Content-Type", "text/html; charset=utf-8")
                .setBody(HELP_HTML)
        }
        server.start(WanLinks.HELP_PORT)
    }

    /** 指定动作的帮助页地址。 */
    fun url(action: String): String = server.url("/help?action=$action").toString()

    override fun close() = server.shutdown()

    private companion object {
        /** 页面加载后自动发一条桥消息：navigate 回原生文章，finish 返回上一页。 */
        val HELP_HTML = """
            <!doctype html>
            <html><head><meta charset="utf-8"><title>暮光帮助</title></head>
            <body>
            <h1>暮光帮助</h1>
            <p>该页面由受控服务提供，仅用于设备回归。</p>
            <script>
              function send(type, payload) {
                if (window.DuskNative) {
                  DuskNative.postMessage(JSON.stringify({type: type, payload: JSON.stringify(payload)}));
                }
              }
              setTimeout(function () {
                var action = new URLSearchParams(location.search).get('action');
                if (action === 'finish') {
                  send('dusk.finish', {key: 'help', payload: 'done'});
                } else {
                  send('dusk.navigate', {page: 'article', params: {id: '3'}});
                }
              }, 600);
            </script>
            </body></html>
        """.trimIndent()
    }
}

/** 后端路由配置服务：返回一份含启用/禁用规则与兜底的配置。 */
class RouteConfigServer : AutoCloseable {
    val server = MockWebServer()

    init {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = MockResponse()
                .setHeader("Content-Type", "application/json; charset=utf-8")
                .setBody(CONFIG_JSON)
        }
        server.start()
    }

    /** 配置地址。 */
    val url: String get() = server.url("/route-config.json").toString()

    override fun close() = server.shutdown()

    companion object {
        /** 一条启用规则（带配置深链）与一条禁用规则。 */
        const val CONFIG_JSON: String = """
            {
              "version": 2,
              "routes": [
                {"id": "article", "enabled": true, "minAppVersion": "2.0.0", "deepLinks": [{"scheme": "dusk", "host": "cfg", "path": "/{id}"}]},
                {"id": "search", "enabled": false},
                {"id": "about", "minAppVersion": "99.0.0"}
              ],
              "fallback": {"type": "home"}
            }
        """
    }
}
