package com.lzq.dusk.content

import com.example.main_compose.content.ContentItem
import com.example.main_compose.content.ContentRepository
import com.lzq.dawn.network.bean.DawnHttpResult
import com.lzq.dusk.network.MainService

/** 复用既有横幅服务并复制实体，不改缓存页或网络协议。 */
class BannerContentRepository : ContentRepository {
    override suspend fun load(): List<ContentItem> =
        when (val response = MainService.getApiService().getBanner()) {
            is DawnHttpResult.Success -> response.data.sortedWith(compareBy({ it.order }, { it.id }))
                .map { ContentItem(it.id, it.title, it.url) }
            is DawnHttpResult.Failure -> throw IllegalStateException("${response.code}：${response.message}")
        }
}
