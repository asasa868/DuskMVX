package com.example.duskmvx.catalog.completion566image;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Color;
import com.lzq.dawn.util.image.ImageUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/**
 * @projectName DuskMVX
 * @author DuskMVX
 * @date 2026-12-01 21:51:07
 * @version 1.0.0
 * @description addCircleBorder 与 addTextWatermark 四个精确重载的直接消费者草稿。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ImageBorderWatermarkCompletion566Test extends Completion566ImageTestBase {

    @Test public void addCircleBorder_defaultRecycleDrawsGreenRingOnNewBitmap() {
        Bitmap src = solid(16, 16, Color.WHITE);

        Bitmap result = keep(ImageUtils.INSTANCE.addCircleBorder(src, 4f, Color.GREEN));

        assertNotNull(result);
        assertEquals(16, result.getWidth());
        assertEquals(16, result.getHeight());
        assertEquals(Color.GREEN, result.getPixel(8, 1));
        assertEquals(Color.WHITE, result.getPixel(8, 8));
        assertEquals(Color.WHITE, result.getPixel(0, 0));
        assertFalse(src.isRecycled());
        assertNotSame(src, result);
        assertEquals(Color.WHITE, src.getPixel(8, 1));
    }

    @Test public void addCircleBorder_recycleDrawsOnSourceAndKeepsItAlive() {
        Bitmap src = solid(16, 16, Color.WHITE);

        Bitmap result = keep(ImageUtils.INSTANCE.addCircleBorder(src, 4f, Color.GREEN, true));

        assertNotNull(result);
        assertEquals(16, result.getWidth());
        assertEquals(16, result.getHeight());
        assertEquals(Color.GREEN, result.getPixel(8, 1));
        assertEquals(Color.WHITE, result.getPixel(8, 8));
        assertSame(src, result);
        assertFalse(src.isRecycled());
    }

    @Test public void addTextWatermark_floatSizeRecyclesSourceAndDrawsGreenGlyph() {
        Bitmap src = solid(32, 32, Color.WHITE);

        Bitmap result = keep(ImageUtils.INSTANCE.addTextWatermark(src, "M", 16f, Color.GREEN, 0f, 0f, true));

        assertNotNull(result);
        assertEquals(32, result.getWidth());
        assertEquals(32, result.getHeight());
        assertEquals(Color.WHITE, result.getPixel(31, 31));
        int changed = greenDominantPixels(result);
        assertTrue("文字区域应包含绿色字形像素", changed >= 4);
        assertTrue(src.isRecycled());
    }

    @Test public void addTextWatermark_intSizeKeepsSourceAndDrawsGreenGlyph() {
        Bitmap src = solid(32, 32, Color.WHITE);

        Bitmap result = keep(ImageUtils.INSTANCE.addTextWatermark(src, "M", 16, Color.GREEN, 0f, 0f));

        assertNotNull(result);
        assertEquals(32, result.getWidth());
        assertEquals(32, result.getHeight());
        assertEquals(Color.WHITE, result.getPixel(31, 31));
        int changed = greenDominantPixels(result);
        assertTrue("文字区域应包含绿色字形像素", changed >= 4);
        assertFalse(src.isRecycled());
        assertNotSame(src, result);
        assertEquals(Color.WHITE, src.getPixel(31, 31));
    }
}
