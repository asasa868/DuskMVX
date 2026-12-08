package com.example.duskmvx.wanandroid.core

/** 空内容提示由页面语义决定，恢复动作与网络失败重试分开。 */
data class EmptyContent(val title: String, val description: String, val action: String, val goHome: Boolean = false)

/** 为列表提供有含义的空状态，不把网络错误解释为没有内容。 */
fun emptyContent(feed: Feed, filtered: Boolean = false): EmptyContent = if(filtered) {
    EmptyContent("没有匹配的章节","换个名称试试，或清空筛选查看全部。","清空筛选")
}else when(feed) {
    Feed.COLLECTIONS -> EmptyContent("还没有收藏","阅读时点击收藏，把喜欢的文章留在这里。","去首页看看",true)
    Feed.USER_TOOLS -> EmptyContent("还没有收藏网站","点击右下角加号，保存常用网站。","刷新网站")
    Feed.TODOS -> EmptyContent("当前没有待办","调整筛选，或点击右下角加号记下新计划。","刷新待办")
    Feed.UNREAD -> EmptyContent("没有未读消息","新回复和社区通知会出现在这里。","查看新消息")
    Feed.READ -> EmptyContent("还没有已读消息","读过的站内消息会保留在这里。","刷新消息")
    Feed.HISTORY -> EmptyContent("还没有阅读记录","打开一篇文章，最近阅读会自动保存在这里。","去首页看看",true)
    Feed.SHARES -> EmptyContent("还没有分享文章","点击右下角加号，分享值得阅读的好内容。","去首页发现",true)
    Feed.PRIVATE -> EmptyContent("还没有私密文章","尚未公开的文章会保存在这里。","去首页看看",true)
    Feed.COINS -> EmptyContent("还没有积分记录","参与社区分享后，可以在这里查看积分明细。","去首页发现",true)
    Feed.RANKING -> EmptyContent("排行榜暂时没有记录","稍后刷新，看看社区的新贡献。","刷新排行")
    Feed.SEARCH -> EmptyContent("没有找到相关文章","换个关键词，试试热门搜索或最近搜索。","换个关键词")
    Feed.MAVEN_SEARCH -> EmptyContent("没有找到构件","检查分组名称，或使用 group:artifact 缩小范围。","重新查询")
    Feed.COMMENTS -> EmptyContent("还没有评论","这篇问答暂时没有讨论，稍后再来看看。","刷新评论")
    Feed.TREE,Feed.PROJECT_TREE,Feed.TUTORIALS,Feed.HARMONY,Feed.COLUMNS,Feed.ROUTES -> EmptyContent("暂时没有"+feed.title+"内容","章节更新后会出现在这里。","刷新"+feed.title)
    Feed.NAV,Feed.FRIENDS,Feed.TOOLS,Feed.MAVEN -> EmptyContent("暂时没有"+feed.title,"稍后重新加载，发现更多实用入口。","重新加载")
    else -> EmptyContent("暂时没有"+feed.title,"新的文章发布后会出现在这里。","刷新文章")
}
