/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 18:46
 * @version 2.1.0
 * @description: 应用内更新来源契约
 *
 * 框架不内置任何分发渠道，宿主自行对接自有接口、应用市场或灰度服务；
 * 该接口只负责「查」，不负责下载、校验与安装。
 */
package com.lzq.dusk.core.update

/**
 * 远端更新来源。
 *
 * 实现方只返回「相对当前版本可用的更新」，不得在此执行下载或安装动作。
 */
fun interface DuskUpdateSource {
    /**
     * 查询相对 [currentVersionCode] 是否存在可用更新。
     *
     * @param currentVersionCode 宿主当前版本号。
     * @return 可用更新信息；没有更新时返回空值。
     */
    suspend fun check(currentVersionCode: Long): DuskUpdateInfo?
}
