/**
 * @projectName com.lzq.dusk.ui.component.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 16:40
 * @version 2.8.0
 * @description: 画廊加载及手势测试
 *
 * 覆盖读屏、重试、切页和偏移约束。
 */
package com.lzq.dusk.ui.component.media

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.lzq.dusk.core.image.DuskImageSource
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w420dp-h800dp")
class DuskGalleryTest {
    @get:Rule val compose = createComposeRule()

    @Test fun retryZoomAndNavigate() {
        var fail = true
        val loader = DuskImageSource { _, _, _, _ ->
            if (fail) error("模拟加载失败")
            Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
        }
        compose.setContent { DuskGallery(listOf(DuskGalleryImage("1", "山"), DuskGalleryImage("2", "海")), loader) }
        compose.onNodeWithText("图片加载失败").assertIsDisplayed()
        fail = false
        compose.onNodeWithText("重试").performClick()
        compose.onNodeWithContentDescription("山").assertIsDisplayed().performTouchInput { doubleClick() }
        compose.onNodeWithText("还原").assertHasClickAction().performClick()
        compose.onNodeWithContentDescription("下一张").assertHasClickAction().performClick()
        compose.onNodeWithContentDescription("海").assertIsDisplayed()
        compose.onNodeWithText("保存").assertIsEnabled().assertHasClickAction()
        compose.onNodeWithText("分享").assertHasClickAction()
    }

    @Test fun empty() {
        compose.setContent { DuskImageViewer(null, DuskImageSource { _, _, _, _ -> error("不应加载") }) }
        compose.onNodeWithText("暂无图片").assertIsDisplayed()
    }

    @Test fun boundZoomAndDrag() {
        val state = GalleryTransform(IntSize(100, 100), IntSize(100, 50))
        state.transform(Offset(50f, 50f), 10f, Offset(999f, -999f))
        assertEquals(5f, state.scale)
        assertEquals(Offset(200f, -75f), state.offset)
        state.toggle()
        assertEquals(Offset.Zero, state.offset)
    }
}
