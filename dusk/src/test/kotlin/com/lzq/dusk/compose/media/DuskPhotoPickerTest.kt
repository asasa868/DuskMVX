/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:55
 * @version 2.2.0
 * @description: Photo Picker 参数映射测试
 *
 * 覆盖单选/多选契约选择、媒体类型映射、空结果与多选上限截断；不涉及任何存储权限。
 */
package com.lzq.dusk.compose.media

import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskPhotoPickerTest {
    @Test
    fun singleSelectionUsesSingleContract() {
        val plan = DuskPhotoPickerPlan.of(1, DuskMediaType.Image)

        assertFalse(plan.multiple)
        assertEquals(1, plan.maxItems)
        assertSame(ActivityResultContracts.PickVisualMedia.ImageOnly, plan.request.mediaType)
    }

    @Test
    fun nonPositiveLimitFallsBackToSingleSelection() {
        listOf(0, -3).forEach { limit ->
            val plan = DuskPhotoPickerPlan.of(limit, DuskMediaType.ImageAndVideo)

            assertFalse(plan.multiple)
            assertEquals(1, plan.maxItems)
        }
    }

    @Test
    fun multipleSelectionKeepsRequestedLimitAndMediaType() {
        val plan = DuskPhotoPickerPlan.of(5, DuskMediaType.Video)

        assertTrue(plan.multiple)
        assertEquals(5, plan.maxItems)
        assertSame(ActivityResultContracts.PickVisualMedia.VideoOnly, plan.request.mediaType)
    }

    @Test
    fun mediaTypesMapToSystemVisualMediaTypes() {
        assertSame(
            ActivityResultContracts.PickVisualMedia.ImageOnly,
            DuskMediaType.Image.toVisualMediaType(),
        )
        assertSame(
            ActivityResultContracts.PickVisualMedia.VideoOnly,
            DuskMediaType.Video.toVisualMediaType(),
        )
        assertSame(
            ActivityResultContracts.PickVisualMedia.ImageAndVideo,
            DuskMediaType.ImageAndVideo.toVisualMediaType(),
        )
    }

    @Test
    fun emptyResultsBecomeEmptyLists() {
        assertTrue(singlePickResult(null).isEmpty())
        assertEquals(listOf("content://media/1".toUri()), singlePickResult("content://media/1".toUri()))
        assertTrue(multiplePickResult(emptyList(), 3).isEmpty())
    }

    @Test
    fun multipleResultsAreTruncatedToLimit() {
        val uris = (1..5).map { "content://media/$it".toUri() }

        assertEquals(uris.take(3), multiplePickResult(uris, 3))
        assertEquals(uris, multiplePickResult(uris, 9))
    }

    @Test
    fun embeddedPickerIsNotAvailableBeforeStableRelease() {
        assertFalse(DuskEmbeddedPhotoPickerSupport.IS_AVAILABLE)
        assertEquals("1.0.0-beta01", DuskEmbeddedPhotoPickerSupport.EVALUATED_VERSION)
    }

    private fun String.toUri(): Uri = Uri.parse(this)
}
