/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 18:49
 * @version 2.1.0
 * @description: 安装包下载边界
 *
 * `core` 保持零网络客户端依赖，只声明下载契约；默认实现见 `network` 包的
 * `DuskOkHttpUpdateDownloader`，需要自定义行为时由宿主实现本接口替换。
 */
package com.lzq.dusk.core.update

import java.io.File

/**
 * 安装包下载边界。
 *
 * 实现必须把完整字节写入 [target]，并在失败或协程取消时删除未完成的 [target]，
 * 不得留下半截文件。[DuskUpdater] 会把 [target] 指向同目录的 `.part` 暂存文件，
 * 校验通过后再原子改名为正式安装包。
 */
fun interface DuskUpdateDownloader {
    /**
     * 下载 [url] 到 [target]。
     *
     * @param url 安装包地址；协议白名单由 [DuskUpdater] 在调用前强制执行。
     * @param target 下载目标文件，父目录由调用方保证存在。
     * @param onProgress 进度回调，参数为已下载字节数与总字节数（长度未知时为空）。
     * 可能在后台上执行，宿主需自行切换到主线程再更新界面。
     * @throws DuskUpdateException 下载失败时抛出，且不得留下半截文件。
     */
    suspend fun download(url: String, target: File, onProgress: (downloaded: Long, total: Long?) -> Unit)
}
