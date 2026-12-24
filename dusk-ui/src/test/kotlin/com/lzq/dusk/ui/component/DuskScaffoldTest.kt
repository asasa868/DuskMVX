/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 18:10
 * @version 2.5.0
 * @description: 骨架组测试
 *
 * 覆盖顶部栏导航回调与图标描述、底部导航选中/禁用、标签页切换与选中语义、下拉刷新容器渲染。
 */
package com.lzq.dusk.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.lzq.dusk.ui.component.scaffold.DuskBottomBar
import com.lzq.dusk.ui.component.scaffold.DuskBottomBarItem
import com.lzq.dusk.ui.component.scaffold.DuskPullRefresh
import com.lzq.dusk.ui.component.scaffold.DuskTabRow
import com.lzq.dusk.ui.component.scaffold.DuskTopAppBar
import com.lzq.dusk.ui.icon.DuskIcons
import com.lzq.dusk.ui.theme.DuskTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskScaffoldTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun topAppBarTitleAndNavigationClick() {
        var backs = 0
        compose.setContent {
            DuskTheme {
                DuskTopAppBar(
                    title = "页面标题",
                    navigationIcon = DuskIcons.ArrowBack,
                    navigationContentDescription = "返回",
                    onNavigationClick = { backs++ },
                )
            }
        }

        compose.onNodeWithText("页面标题").assertExists()
        compose.onNodeWithContentDescription("返回").performClick()

        assertEquals(1, backs)
    }

    @Test
    fun bottomBarInvokesSelectedItemOnly() {
        var home = 0
        var settings = 0
        compose.setContent {
            DuskTheme {
                DuskBottomBar(
                    items = listOf(
                        DuskBottomBarItem("首页", DuskIcons.Search, selected = true, onClick = { home++ }),
                        DuskBottomBarItem(
                            "设置",
                            DuskIcons.MoreVert,
                            selected = false,
                            onClick = { settings++ },
                            enabled = false,
                        ),
                    ),
                )
            }
        }

        compose.onNodeWithText("首页").performClick()
        compose.onNodeWithText("设置").performClick()

        assertEquals("选中项必须可点", 1, home)
        assertEquals("禁用项不得回调", 0, settings)
    }

    @Test
    fun bottomBarKeepsPageContentVisibleInsideBoundedColumn() {
        compose.setContent {
            DuskTheme {
                Column(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f)) {
                        Text("正文内容")
                    }
                    DuskBottomBar(
                        items = listOf(
                            DuskBottomBarItem("首页", DuskIcons.Search, selected = true, onClick = {}),
                        ),
                    )
                }
            }
        }

        compose.onNodeWithText("正文内容").assertIsDisplayed()
        compose.onNodeWithText("首页").assertIsDisplayed()
    }

    @Test
    fun tabRowSwitchesSelection() {
        var selected = 0
        compose.setContent {
            DuskTheme {
                DuskTabRow(
                    tabs = listOf("推荐", "消息"),
                    selectedIndex = 0,
                    onSelect = { selected = it },
                )
            }
        }

        compose.onNodeWithText("推荐").assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
        compose.onNodeWithText("消息").performClick()

        assertEquals(1, selected)
    }

    @Test
    fun pullRefreshRendersScrollableContent() {
        compose.setContent {
            DuskTheme {
                DuskPullRefresh(isRefreshing = false, onRefresh = {}) {
                    Column {
                        Text("列表内容")
                    }
                }
            }
        }

        compose.onNodeWithText("列表内容").assertExists()
    }

    @Test
    fun pullRefreshHostsLazyList() {
        compose.setContent {
            DuskTheme {
                DuskPullRefresh(isRefreshing = false, onRefresh = {}, enabled = false) {
                    LazyColumn {
                        items(3) { index -> Text("条目 $index") }
                    }
                }
            }
        }

        compose.onNodeWithText("条目 0").assertExists()
    }
}
