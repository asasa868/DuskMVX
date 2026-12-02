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
 * @description toRound 与 toRoundCorner 六个精确重载的直接消费者草稿。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ImageRoundCompletion566Test extends Completion566ImageTestBase {

    @Test public void toRound_defaultDrawsCircleMaskAndKeepsSource() {
        Bitmap src = solid(16, 16, Color.WHITE);

        Bitmap result = keep(ImageUtils.INSTANCE.toRound(src));

        assertNotNull(result);
        assertEquals(16, result.getWidth());
        assertEquals(16, result.getHeight());
        assertEquals(0, Color.alpha(result.getPixel(0, 0)));
        assertEquals(0, Color.alpha(result.getPixel(15, 0)));
        assertEquals(0, Color.alpha(result.getPixel(0, 15)));
        assertEquals(0, Color.alpha(result.getPixel(15, 15)));
        assertEquals(Color.WHITE, result.getPixel(8, 8));
        assertFalse(src.isRecycled());
        assertNotSame(src, result);
    }

    @Test public void toRound_fourPixelGreenBorderDrawsExactRing() {
        Bitmap src = solid(32, 32, Color.WHITE);

        Bitmap result = keep(ImageUtils.INSTANCE.toRound(src, 4, Color.GREEN));

        assertNotNull(result);
        assertEquals(32, result.getWidth());
        assertEquals(32, result.getHeight());
        assertEquals(0, Color.alpha(result.getPixel(0, 0)));
        assertEquals(Color.WHITE, result.getPixel(16, 16));
        assertEquals(Color.GREEN, result.getPixel(16, 1));
        assertEquals(Color.GREEN, result.getPixel(16, 3));
        int topInner = result.getPixel(16, 4);
        assertEquals(255, Color.alpha(topInner));
        assertEquals(255, Color.green(topInner));
        assertEquals(255, Color.red(topInner), 8);
        assertEquals(255, Color.blue(topInner), 8);
        assertEquals(Color.WHITE, result.getPixel(16, 5));
        assertEquals(Color.GREEN, result.getPixel(1, 16));
        assertEquals(Color.GREEN, result.getPixel(3, 16));
        int leftInner = result.getPixel(4, 16);
        assertEquals(255, Color.alpha(leftInner));
        assertEquals(255, Color.green(leftInner));
        assertEquals(255, Color.red(leftInner), 8);
        assertEquals(255, Color.blue(leftInner), 8);
        assertEquals(Color.WHITE, result.getPixel(5, 16));
        assertEquals(Color.GREEN, result.getPixel(30, 16));
        assertEquals(Color.GREEN, result.getPixel(28, 16));
        int rightInner = result.getPixel(27, 16);
        assertEquals(255, Color.alpha(rightInner));
        assertEquals(255, Color.green(rightInner));
        assertEquals(255, Color.red(rightInner), 8);
        assertEquals(255, Color.blue(rightInner), 8);
        assertEquals(Color.WHITE, result.getPixel(26, 16));
        assertEquals(Color.GREEN, result.getPixel(16, 30));
        assertEquals(Color.GREEN, result.getPixel(16, 28));
        int bottomInner = result.getPixel(16, 27);
        assertEquals(255, Color.alpha(bottomInner));
        assertEquals(255, Color.green(bottomInner));
        assertEquals(255, Color.red(bottomInner), 8);
        assertEquals(255, Color.blue(bottomInner), 8);
        assertEquals(Color.WHITE, result.getPixel(16, 26));
        assertFalse(src.isRecycled());
        assertNotSame(src, result);
    }

    @Test public void toRound_fourPixelGreenBorderWithRecycleRecyclesSource() {
        Bitmap src = solid(32, 32, Color.WHITE);

        Bitmap result = keep(ImageUtils.INSTANCE.toRound(src, 4, Color.GREEN, true));

        assertNotNull(result);
        assertEquals(32, result.getWidth());
        assertEquals(32, result.getHeight());
        assertEquals(0, Color.alpha(result.getPixel(0, 0)));
        assertEquals(Color.WHITE, result.getPixel(16, 16));
        assertEquals(Color.GREEN, result.getPixel(16, 1));
        assertEquals(Color.GREEN, result.getPixel(16, 3));
        int topInner = result.getPixel(16, 4);
        assertEquals(255, Color.alpha(topInner));
        assertEquals(255, Color.green(topInner));
        assertEquals(255, Color.red(topInner), 8);
        assertEquals(255, Color.blue(topInner), 8);
        assertEquals(Color.WHITE, result.getPixel(16, 5));
        assertTrue(src.isRecycled());
        assertNotSame(src, result);
    }

    @Test public void toRound_recycleDrawsCircleMaskAndRecyclesSource() {
        Bitmap src = solid(16, 16, Color.WHITE);

        Bitmap result = keep(ImageUtils.INSTANCE.toRound(src, true));

        assertNotNull(result);
        assertEquals(16, result.getWidth());
        assertEquals(16, result.getHeight());
        assertEquals(0, Color.alpha(result.getPixel(0, 0)));
        assertEquals(0, Color.alpha(result.getPixel(15, 0)));
        assertEquals(Color.WHITE, result.getPixel(8, 8));
        assertTrue(src.isRecycled());
    }

    @Test public void toRoundCorner_defaultDrawsCornerMaskAndKeepsSource() {
        Bitmap src = solid(16, 16, Color.WHITE);

        Bitmap result = keep(ImageUtils.INSTANCE.toRoundCorner(src, 6f));

        assertNotNull(result);
        assertEquals(16, result.getWidth());
        assertEquals(16, result.getHeight());
        assertEquals(0, Color.alpha(result.getPixel(0, 0)));
        assertEquals(0, Color.alpha(result.getPixel(15, 0)));
        assertEquals(0, Color.alpha(result.getPixel(0, 15)));
        assertEquals(0, Color.alpha(result.getPixel(15, 15)));
        assertEquals(Color.WHITE, result.getPixel(8, 8));
        assertFalse(src.isRecycled());
        assertNotSame(src, result);
    }

    @Test public void toRoundCorner_recycleDrawsCornerMaskAndRecyclesSource() {
        Bitmap src = solid(16, 16, Color.WHITE);

        Bitmap result = keep(ImageUtils.INSTANCE.toRoundCorner(src, 6f, true));

        assertNotNull(result);
        assertEquals(16, result.getWidth());
        assertEquals(16, result.getHeight());
        assertEquals(0, Color.alpha(result.getPixel(0, 0)));
        assertEquals(0, Color.alpha(result.getPixel(15, 0)));
        assertEquals(Color.WHITE, result.getPixel(8, 8));
        assertTrue(src.isRecycled());
    }
}
