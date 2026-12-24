/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/16 18:55
 * @version 2.9.0
 * @description: 阅读示例的布局边界与操作语义验证
 *
 * 使用固定内容隔离网络，覆盖窄屏、大字号、反向布局、错误恢复和禁用边界。
 */
package com.example.duskmvx.wanandroid

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.duskmvx.wanandroid.core.Article
import com.example.duskmvx.wanandroid.core.Feed
import com.example.duskmvx.wanandroid.core.FeedState
import com.example.duskmvx.wanandroid.core.WanFailure
import com.example.duskmvx.wanandroid.core.emptyContent
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskIconButton
import com.lzq.dusk.ui.theme.DuskTheme
import com.lzq.dusk.ui.token.LocalDuskReducedMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** 不依赖真实请求，直接验证视觉组件对外提供的布局与语义。 */
class WanRedesignLayoutDeviceTest {
    @get:Rule(order=0) val guard=DeviceGuardRule()
    @get:Rule(order=1) val compose=createComposeRule()

    @Test fun navigationRetainsSelectedStateAndEveryDestination() {
        var calls=0
        show {
            var selected by remember {mutableIntStateOf(0)}
            WanBottomNavigation(labels,selected,{selected=it;calls++}) {Icon(Icons.Rounded.Home,null)}
        }

        labels.indices.forEach { index ->
            compose.onNodeWithTag(WanTestTags.NAV+index).assertHasClickAction().performClick().assertIsSelected().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        }
        compose.runOnIdle {assertEquals(labels.size,calls)}
    }

    @Test fun navigationLabelsFitNarrowRtlWithLargeFontsInDarkMode() {
        show(dark=true,rtl=true,scale=1.6f) {WanBottomNavigation(labels,2,{}) {Icon(Icons.Rounded.Home,null)}}

        labels.forEachIndexed {index,label ->
            compose.onNodeWithTag(WanTestTags.NAV+index).assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
            assertTextFits(label)
        }
        compose.onNodeWithTag(WanTestTags.NAV+2).assertIsSelected()
        val first=compose.onNodeWithTag(WanTestTags.NAV+0).fetchSemanticsNode().boundsInRoot
        val last=compose.onNodeWithTag(WanTestTags.NAV+4).fetchSemanticsNode().boundsInRoot
        assertTrue("反向布局中首页应位于末项右侧",first.left>last.left)
    }

    @Test fun articleTitleWrapsAndFavoriteDoesNotOpenArticle() {
        val title="把值得阅读的内容留给自己：在窄屏和大字号下也应完整显示文章标题"
        val article=Article(912,title,"https://example.com/article",author="社区读者",niceDate="今天")
        var opened=0
        var favorites=0
        show(scale=1.6f) {
            var selected by remember {mutableStateOf(false)}
            ArticleCard(article,{opened++},{favorites++;selected=!selected},selected=selected,noImages=true)
        }

        assertTextFits(title)
        compose.onNodeWithTag(WanTestTags.FAVORITE+article.id).assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick().assertIsOn()
        compose.runOnIdle {assertEquals(1,favorites);assertEquals(0,opened)}
        compose.onNodeWithTag(WanTestTags.ARTICLE+article.id).performClick()
        compose.runOnIdle {assertEquals(1,opened)}
    }

    @Test fun collapsedGroupRemovesHiddenEntryFromSemantics() {
        show {ExpandGroup("阅读分组") {DuskButton("阅读入口",{})}}

        compose.onNodeWithText("阅读入口").assertExists()
        compose.onNodeWithText("阅读分组").performClick()
        compose.onNodeWithText("阅读入口").assertDoesNotExist()
        compose.onNodeWithText("阅读分组").performClick()
        compose.onNodeWithText("阅读入口").assertHasClickAction()
    }

    @Test fun failedFeedKeepsVisibleRetryAction() {
        var retries=0
        show {
            DuskFeedStatus(FeedState(error=WanFailure.Business(-1,"连接失败，请稍后再试")),{retries++},{},empty=emptyContent(Feed.HOME),emptyAction={})
        }

        compose.onNodeWithText("连接失败，请稍后再试").assertExists()
        compose.onNodeWithTag(WanTestTags.RETRY).performScrollTo().assertHasClickAction().performClick()
        compose.onNodeWithTag(WanTestTags.CANCEL).assertDoesNotExist()
        compose.runOnIdle {assertEquals(1,retries)}
    }

    @Test fun disabledSettingKeepsDescriptionAndCannotChange() {
        var changed=false
        show(scale=1.6f) {SettingSwitchV2("离线阅读","断网时显示上次缓存的正文",true,"layout-offline",false) {changed=true}}

        assertTextFits("断网时显示上次缓存的正文")
        compose.onNodeWithTag(WanTestTags.SETTINGS+"layout-offline").assertIsOn().assertIsNotEnabled().assertHeightIsAtLeast(48.dp).assertWidthIsEqualTo(56.dp).performTouchInput {click()}
        compose.runOnIdle {assertFalse(changed)}
    }

    @Test fun readerNavigationSeparatesLongTitleFromActions() {
        val title="在更大的字号下依然从容阅读，保留完整标题与每一个操作"
        show(rtl=true,scale=1.6f) {
            WanNavigationBar(title,navigation={DuskIconButton(Icons.AutoMirrored.Rounded.ArrowBack,"返回",{},Modifier.testTag(WanTestTags.BACK))},actions={
                DuskIconButton(Icons.Rounded.Bookmark,"收藏文章",{},Modifier.testTag("layout-favorite"))
                DuskIconButton(Icons.Rounded.Share,"分享",{},Modifier.testTag("layout-share"))
                DuskIconButton(Icons.Rounded.MoreVert,"更多阅读选项",{},Modifier.testTag("layout-more"))
            })
        }

        assertTextFits(title)
        listOf(WanTestTags.BACK,"layout-favorite","layout-share","layout-more").forEach {tag ->
            compose.onNodeWithTag(tag).assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).assertHasClickAction()
        }
        val titleBounds=compose.onNodeWithText(title,useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
        val shareBounds=compose.onNodeWithTag("layout-share").fetchSemanticsNode().boundsInRoot
        assertTrue("阅读操作应放在标题下方",shareBounds.top>=titleBounds.bottom)
    }

    private fun show(dark: Boolean=false, rtl: Boolean=false, scale: Float=1f, content: @Composable () -> Unit) {
        compose.setContent {
            val density=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density,scale),LocalLayoutDirection provides if(rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,LocalDuskReducedMotion provides true) {
                DuskTheme(dark) {
                    Box(Modifier.width(320.dp)) {Column(Modifier.verticalScroll(rememberScrollState())) {content()}}
                }
            }
        }
    }

    private fun assertTextFits(text: String) {
        val results=mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text,useUnmergedTree=true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { val _ = it(results) }
        assertTrue("应能读取文字排版结果",results.isNotEmpty())
        assertFalse("文字不应裁切或溢出：$text；"+results.joinToString {"size=${it.size}, lines=${it.lineCount}, width=${it.didOverflowWidth}, height=${it.didOverflowHeight}, paragraph=${it.multiParagraph.width}x${it.multiParagraph.height}, constraints=${it.layoutInput.constraints}"},results.any {it.hasVisualOverflow})
    }

    private val labels=listOf("首页","体系","公众号","导航","我的")
}
