/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 18:45
 * @version 2.1.0
 * @description: 应用内更新信息
 *
 * 只描述「有新版本」这一事实与安装包定位信息，不绑定任何分发渠道、签名或灰度策略；
 * 是否提示、何时提示、是否强制更新全部由宿主决定。
 */
package com.lzq.dusk.core.update

/**
 * 一次可用更新的不可变描述。
 *
 * @param versionCode 新版本的程序版本号，应大于宿主当前版本号。
 * @param versionName 新版本的展示版本名，仅用于界面展示。
 * @param apkUrl 安装包下载地址，必须使用 https。
 * @param sha256 安装包完整内容的 SHA-256 十六进制摘要，下载后强制校验。
 * @param sizeBytes 安装包字节数；非空时下载完成后会额外核对实际大小。
 * @param changelog 更新说明，可为空。
 */
data class DuskUpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val sizeBytes: Long? = null,
    val changelog: String? = null,
)
