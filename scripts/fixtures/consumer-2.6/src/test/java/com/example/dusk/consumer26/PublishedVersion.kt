/**
 * @projectName com.example.dusk.consumer26
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14
 * @version 2.6.0
 * @description: 渠道版本与运行时常量的对照规则
 */
package com.example.dusk.consumer26

/**
 * 渠道版本与制品内版本常量的对照。
 *
 * JitPack 允许以提交哈希作为版本号，此时制品内的 [com.lzq.dusk.core.util.DuskVersion.CURRENT]
 * 仍是开发版本号，两者不应相等；普通版本（候选仓库、Maven Central、正式标签）必须一致。
 */
internal object PublishedVersion {
    private val commitHashVersion = Regex("^[0-9a-f]{7,40}$")

    /** 返回消费版本对应的制品内版本常量。 */
    fun runtimeVersion(consumerVersion: String, developmentVersion: String): String =
        if (commitHashVersion.matches(consumerVersion)) developmentVersion else consumerVersion
}
