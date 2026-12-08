package com.example.duskmvx.wanandroid.core

import org.junit.Assert.*
import org.junit.Test

/** 页面提示覆盖无内容、筛选边界和有意义的恢复入口。 */
class WanEmptyContentTest {
    @Test fun collectionsAndHistoryGuideReadersToHome(){
        for(feed in listOf(Feed.COLLECTIONS,Feed.HISTORY)){val empty=emptyContent(feed);assertTrue(empty.goHome);assertEquals("去首页看看",empty.action)}
        assertEquals("还没有收藏",emptyContent(Feed.COLLECTIONS).title)
    }
    @Test fun filteringHasClearActionInsteadOfNetworkRetry(){
        val empty=emptyContent(Feed.TREE,true)
        assertEquals("没有匹配的章节",empty.title);assertEquals("清空筛选",empty.action);assertFalse(empty.goHome)
    }
    @Test fun everyFeedHasSpecificNonBlankGuidance(){
        for(feed in Feed.entries){val empty=emptyContent(feed);assertTrue(empty.title.isNotBlank());assertTrue(empty.description.isNotBlank());assertTrue(empty.action.isNotBlank());assertNotEquals("这里还没有内容",empty.title)}
        assertNotEquals(emptyContent(Feed.UNREAD),emptyContent(Feed.READ))
    }
}
