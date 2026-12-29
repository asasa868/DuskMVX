/**
 * @projectName com.lzq.dusk.debug.observe
 * @author Lzq
 * @date Created by Lzq on 2026/12/24 14:05
 * @version 2.11.0
 * @description 运行观测面板布局回归：RTL 下数值与单位顺序、大字号首屏指标卡、标题随内容滚动
 *
 * 按实拍机型 360×806dp（xhdpi）配置画布并用真实字体度量验证排布；只使用合成快照，
 * 合成的键名与值不进入任何日志或导出。
 */
package com.lzq.dusk.debug.observe

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.debug.panel.RuntimePanelContent
import com.lzq.dusk.debug.plugin.DebugConfig
import com.lzq.dusk.debug.plugin.DebugRuntime
import com.lzq.dusk.storage.plugin.LocalDataLoadState
import com.lzq.dusk.storage.plugin.RuntimeLocalDataSnapshot
import com.lzq.dusk.storage.plugin.RuntimeStoreEntry
import com.lzq.dusk.storage.plugin.RuntimeStoreSnapshot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h806dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RuntimePanelLayoutRenderingTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** 实拍机型 360×806dp，扣除状态栏 40dp 与底部手势区 28dp 后的可用高度。 */
    private val hostHeight = 738.dp

    @After fun reset() { DebugRuntime.reset(); DuskContainer.reset() }

    private fun installDebug() {
        DebugRuntime.install(DuskContainer.current().apply { isDebug = true }, DebugConfig().apply { enabled = true })
    }

    /** 样本充足时的常规性能快照：600 帧、卡顿 3 帧、58.5 FPS。 */
    private fun healthySample() = PerformanceWindowSnapshot(
        available = true, consented = true, active = true, windowMillis = 10_000L,
        frames = 600L, jank = 3L, fps = 58.5, slowFrameCount = 2L, mainStallCount = 1L,
        startupMillis = 1200L, fullyDrawnMillis = 2300L,
    )

    /** 两个有帧的采样桶，让趋势卡画出图例与参考线说明。 */
    private val trendBuckets = listOf(
        PerformanceBucketSnapshot(0L, 500L, 30L, 0L, 16.7, 20.0, 60.0),
        PerformanceBucketSnapshot(500L, 500L, 29L, 1L, 17.3, 45.0, 58.0),
    )

    private fun loader(
        localData: suspend () -> RuntimeLocalDataSnapshot = {
            RuntimeLocalDataSnapshot(LocalDataLoadState.AVAILABLE, emptyList(), emptyList())
        },
    ) = RuntimeSnapshotLoader(
        compose.activity,
        RuntimeDataSources(performance = { healthySample().copy(buckets = trendBuckets) }, localData = localData),
    )


    /** 指定文本的首字符必须排在末字符左侧，确认段落没有把数字与单位调换。 */
    private fun assertReadsLeftToRight(text: String) {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { val _ = it(results) }
        val layout = requireNotNull(results.singleOrNull()) { "「$text」应有文本布局结果" }
        assertTrue(
            "「$text」应从左到右阅读，实际首字符在 ${layout.getBoundingBox(0).left}，末字符在 ${layout.getBoundingBox(text.length - 1).left}",
            layout.getBoundingBox(0).left < layout.getBoundingBox(text.length - 1).left,
        )
    }

    private fun assertLeftOf(left: SemanticsNodeInteraction, right: SemanticsNodeInteraction) {
        val leftBounds = left.getBoundsInRoot()
        val rightBounds = right.getBoundsInRoot()
        assertTrue("RTL 下应左侧的文本排在右侧文本的左边：$leftBounds / $rightBounds", leftBounds.right <= rightBounds.left)
    }

    private fun scrollToContent(text: String) {
        compose.onNodeWithTag("runtime-content").performScrollToNode(hasText(text, substring = true))
    }

    private fun text(value: String) = compose.onNodeWithText(value)

    /** 同名文本按界面顺序取第几处，例如「慢帧」与「主线程阻塞」的单位都是「次」。 */
    private fun text(value: String, index: Int) = compose.onAllNodesWithText(value)[index]

    @Test fun rtlKeepsValueBeforeUnitAndNumbersReadLeftToRight() {
        installDebug()
        val loader = loader()
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme { RuntimePanelContent(suppliedLoader = loader) }
            }
        }

        // 四张带单位的指标卡：数值与单位是两个文本节点，数值在左、单位在右。
        assertLeftOf(text("58.5"), text("FPS"))
        assertLeftOf(text("3"), text("帧"))
        assertLeftOf(text("2"), text("次", 0))
        assertLeftOf(text("1"), text("次", 1))
        // 数值与单位同在一个字符串里：段落方向同样固定为从左到右，不排成「ms 1.2」。
        assertReadsLeftToRight("1.2 s")
        assertReadsLeftToRight("10 s")
        assertReadsLeftToRight("2.3 s")
        // 中文夹数字的说明同样按书写顺序阅读，数字不会被甩到句尾。
        assertReadsLeftToRight("共 600 帧 · 卡顿率 0.5%")
        scrollToContent("60 Hz 参考 16.7 ms")
        assertReadsLeftToRight("60 Hz 参考 16.7 ms")
    }

    @Test fun largeFontFirstScreenShowsTwoMetricCardsWhileHeaderScrollsAway() {
        installDebug()
        val loader = loader()
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2.0f)) {
                MaterialTheme {
                    Box(Modifier.fillMaxWidth().height(hostHeight)) { RuntimePanelContent(suppliedLoader = loader) }
                }
            }
        }

        compose.onNodeWithText("运行观测").assertIsDisplayed()
        compose.onNodeWithTag("runtime-tab-PERFORMANCE").assertIsDisplayed()
        compose.onNodeWithTag("runtime-pause").assertIsDisplayed()

        // 不滚动时第二张指标卡完整落在列表可视范围内。
        val viewportBottom = compose.onNodeWithTag("runtime-content").getBoundsInRoot().bottom
        val secondLabel = compose.onNodeWithText("卡顿帧").getBoundsInRoot()
        val secondNote = compose.onNodeWithText("共 600 帧 · 卡顿率 0.5%").getBoundsInRoot()
        assertTrue(
            "2.0 字号首屏应完整显示两张指标卡：第二张说明底部 $secondNote，列表可视底部 $viewportBottom",
            secondLabel.top < secondNote.bottom && secondNote.bottom <= viewportBottom,
        )
        compose.onNodeWithText("帧率").assertIsDisplayed()
        compose.onNodeWithText("卡顿帧").assertIsDisplayed()

        // 标题与说明随内容滚走，分区标签与操作按钮保持可见。
        compose.onNodeWithTag("runtime-content").performScrollToNode(hasText("帧耗时趋势"))
        compose.onNodeWithText("运行观测").assertDoesNotExist()
        compose.onNodeWithTag("runtime-tab-CACHE").assertIsDisplayed()
        compose.onNodeWithTag("runtime-pause").assertIsDisplayed()
        compose.onNodeWithTag("runtime-refresh").assertIsDisplayed()
    }

    @Test fun rtlLargeFontKeepsFirstMaskedEntryAndRevealOnFirstScreen() {
        installDebug()
        val entries = (0 until 100).map { RuntimeStoreEntry("fixture-key-$it", "synthetic-private-value-$it", "String") }
        val loader = loader(localData = {
            RuntimeLocalDataSnapshot(
                LocalDataLoadState.AVAILABLE,
                emptyList(),
                listOf(RuntimeStoreSnapshot("synthetic-runtime", LocalDataLoadState.AVAILABLE, entries)),
            )
        })
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(density.density, 1.8f),
            ) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    Box(Modifier.fillMaxWidth().height(hostHeight)) { RuntimePanelContent(suppliedLoader = loader) }
                }
            }
        }

        compose.onNodeWithTag("runtime-tab-LOCAL_DATA").performClick()
        compose.onNodeWithText("fixture-key-0", substring = true).assertIsDisplayed()
        compose.onNodeWithText("synthetic-private-value-0", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("runtime-reveal").assertIsDisplayed()
        assertEquals(1, compose.onAllNodesWithText("运行观测").fetchSemanticsNodes().size)
    }
}
