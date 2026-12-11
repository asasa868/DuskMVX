/**
 * @projectName com.example.dusk.consumer22
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 23:10
 * @version 2.2.0
 * @description: 离线缓存示例模型
 *
 * 编译期生成序列化器，保留 Kotlin 非空与默认参数语义；
 * 缓存快照与网络响应共用同一模型，避免两套字段漂移。
 */
package com.example.dusk.consumer22

import kotlinx.serialization.Serializable

/** 文章详情，离线缓存与在线刷新共用。 */
@Serializable
data class Article(
    val id: Long,
    val title: String,
    val content: String,
)
