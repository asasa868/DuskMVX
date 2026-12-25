/**
 * @projectName com.example.dusk.consumer22
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 23:22
 * @version 2.2.0
 * @description: 应用内更新示例
 *
 * 框架只提供「查询 → 下载 → 三重校验 → FileProvider 安装」链路，
 * 不绑定分发渠道、不自动弹窗；是否提示与何时提示由宿主决定。
 */
package com.example.dusk.consumer22

import android.app.Application
import com.lzq.dusk.DuskUpdate
import com.lzq.dusk.core.update.DuskUpdateInfo
import com.lzq.dusk.core.update.DuskUpdateSource
import com.lzq.dusk.core.update.DuskUpdater
import com.lzq.dusk.network.http.DuskOkHttpUpdateDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File

// region snippet:update.source
/** 无参形态：更新来源返回固定清单；真实项目替换为自有接口，无更新时返回 null。 */
val fixedUpdateSource = DuskUpdateSource { currentVersionCode ->
    if (currentVersionCode >= 2L) {
        null
    } else {
        DuskUpdateInfo(
            versionCode = 2L,
            versionName = "1.1.0",
            apkUrl = "https://example.com/dusk/app-1.1.0.apk",
            sha256 = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
            sizeBytes = 8_388_608L,
            changelog = "修复离线阅读在弱网下的刷新失败",
        )
    }
}
// endregion

// region snippet:update.flow
/**
 * 查询 → 下载 → 校验 → 安装。
 *
 * `DuskUpdate.updater` 已装配 OkHttp 下载器与 `cacheDir/dusk-update` 暂存目录；
 * 只有 SHA-256、包名与 versionCode 三重校验都通过，`install` 才会拉起系统安装器。
 * 宿主需在自身清单声明 `REQUEST_INSTALL_PACKAGES` 并引导用户开启「安装未知来源应用」。
 */
suspend fun checkAndInstall(currentVersionCode: Long, onProgress: (Long, Long?) -> Unit) {
    val updater = DuskUpdate.updater(fixedUpdateSource)
    val info = updater.check(currentVersionCode) ?: return
    val apk = updater.download(info, onProgress)
    // 安装前会同步复验整个安装包，切到后台执行。
    withContext(Dispatchers.IO) { updater.install(apk) }
}
// endregion

// region snippet:update.custom
/** 有参形态：换下载器或暂存目录时直接构造 `DuskUpdater`，下载器为必填项。 */
fun customUpdater(
    application: Application,
    source: DuskUpdateSource,
    clientProvider: () -> OkHttpClient,
): DuskUpdater = DuskUpdater(
    context = application,
    source = source,
    downloader = DuskOkHttpUpdateDownloader(clientProvider = clientProvider),
    directory = File(application.cacheDir, "dusk-update-manual"),
)
// endregion
