/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 22:20
 * @version 2.1.0
 * @description: 应用内更新快捷入口
 *
 * 把「默认下载器 + 默认暂存目录 + 容器时钟」装配好，宿主只需提供更新来源；
 * 门面不发起任何请求，也不持有页面或客户端实例。
 */
package com.lzq.dusk

import androidx.annotation.AnyThread
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.update.DuskUpdateSource
import com.lzq.dusk.core.update.DuskUpdater
import com.lzq.dusk.network.http.DuskOkHttpUpdateDownloader

/** 应用内更新门面。 */
object DuskUpdate {
    /**
     * 创建使用默认下载器与默认暂存目录的更新编排器。
     *
     * 下载器默认复用网络插件的 `OkHttpClient`（认证、代理与 TLS 配置保持一致），
     * 安装包暂存在 `cacheDir/dusk-update`，与库清单中的 FileProvider 声明一致。
     *
     * @param source 更新来源，由宿主对接自有接口、应用市场或灰度服务。
     * @return 装配好的更新编排器。
     * @throws IllegalStateException 框架尚未初始化，无法取得应用上下文。
     */
    @AnyThread
    fun updater(source: DuskUpdateSource): DuskUpdater {
        val application = DuskContainer.current().application
            ?: throw IllegalStateException(
                DuskErrorText.resolveKey("dusk_error_framework_not_initialized"),
            )
        return DuskUpdater(
            context = application,
            source = source,
            downloader = DuskOkHttpUpdateDownloader(),
        )
    }
}
