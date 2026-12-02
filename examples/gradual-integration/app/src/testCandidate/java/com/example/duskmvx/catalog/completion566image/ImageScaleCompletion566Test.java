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
 * @description scale 与 compressByScale 七个精确重载的直接消费者草稿。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ImageScaleCompletion566Test extends Completion566ImageTestBase {

    @Test public void scale_floatRatiosProduceExactQuadrants() {
        Bitmap src = quadrants();

        Bitmap result = keep(ImageUtils.INSTANCE.scale(src, 0.5f, 0.5f));

        assertNotNull(result);
        assertEquals(4, result.getWidth());
        assertEquals(2, result.getHeight());
        assertEquals(Color.RED, result.getPixel(0, 0));
        assertEquals(Color.GREEN, result.getPixel(3, 0));
        assertEquals(Color.BLUE, result.getPixel(0, 1));
        assertEquals(Color.YELLOW, result.getPixel(3, 1));
        assertFalse(src.isRecycled());
        assertNotSame(src, result);
    }

    @Test public void scale_floatRatiosWithRecycleProduceExactQuadrantsAndRecycleSource() {
        Bitmap src = quadrants();

        Bitmap result = keep(ImageUtils.INSTANCE.scale(src, 0.5f, 0.5f, true));

        assertNotNull(result);
        assertEquals(4, result.getWidth());
        assertEquals(2, result.getHeight());
        assertEquals(Color.RED, result.getPixel(0, 0));
        assertEquals(Color.GREEN, result.getPixel(3, 0));
        assertEquals(Color.BLUE, result.getPixel(0, 1));
        assertEquals(Color.YELLOW, result.getPixel(3, 1));
        assertTrue(src.isRecycled());
    }

    @Test public void scale_targetSizeProducesExactQuadrants() {
        Bitmap src = quadrants();

        Bitmap result = keep(ImageUtils.INSTANCE.scale(src, 4, 2));

        assertNotNull(result);
        assertEquals(4, result.getWidth());
        assertEquals(2, result.getHeight());
        assertEquals(Color.RED, result.getPixel(0, 0));
        assertEquals(Color.GREEN, result.getPixel(3, 0));
        assertEquals(Color.BLUE, result.getPixel(0, 1));
        assertEquals(Color.YELLOW, result.getPixel(3, 1));
        assertFalse(src.isRecycled());
        assertNotSame(src, result);
    }

    @Test public void compressByScale_floatRatiosProduceExactQuadrants() {
        Bitmap src = quadrants();

        Bitmap result = keep(ImageUtils.INSTANCE.compressByScale(src, 0.5f, 0.5f));

        assertNotNull(result);
        assertEquals(4, result.getWidth());
        assertEquals(2, result.getHeight());
        assertEquals(Color.RED, result.getPixel(0, 0));
        assertEquals(Color.GREEN, result.getPixel(3, 0));
        assertEquals(Color.BLUE, result.getPixel(0, 1));
        assertEquals(Color.YELLOW, result.getPixel(3, 1));
        assertFalse(src.isRecycled());
    }

    @Test public void compressByScale_floatRatiosWithRecycleProduceExactQuadrantsAndRecycleSource() {
        Bitmap src = quadrants();

        Bitmap result = keep(ImageUtils.INSTANCE.compressByScale(src, 0.5f, 0.5f, true));

        assertNotNull(result);
        assertEquals(4, result.getWidth());
        assertEquals(2, result.getHeight());
        assertEquals(Color.RED, result.getPixel(0, 0));
        assertEquals(Color.GREEN, result.getPixel(3, 0));
        assertEquals(Color.BLUE, result.getPixel(0, 1));
        assertEquals(Color.YELLOW, result.getPixel(3, 1));
        assertTrue(src.isRecycled());
    }

    @Test public void compressByScale_targetSizeProducesExactQuadrants() {
        Bitmap src = quadrants();

        Bitmap result = keep(ImageUtils.INSTANCE.compressByScale(src, 4, 2));

        assertNotNull(result);
        assertEquals(4, result.getWidth());
        assertEquals(2, result.getHeight());
        assertEquals(Color.RED, result.getPixel(0, 0));
        assertEquals(Color.GREEN, result.getPixel(3, 0));
        assertEquals(Color.BLUE, result.getPixel(0, 1));
        assertEquals(Color.YELLOW, result.getPixel(3, 1));
        assertFalse(src.isRecycled());
    }

    @Test public void compressByScale_targetSizeWithRecycleProducesExactQuadrantsAndRecycleSource() {
        Bitmap src = quadrants();

        Bitmap result = keep(ImageUtils.INSTANCE.compressByScale(src, 4, 2, true));

        assertNotNull(result);
        assertEquals(4, result.getWidth());
        assertEquals(2, result.getHeight());
        assertEquals(Color.RED, result.getPixel(0, 0));
        assertEquals(Color.GREEN, result.getPixel(3, 0));
        assertEquals(Color.BLUE, result.getPixel(0, 1));
        assertEquals(Color.YELLOW, result.getPixel(3, 1));
        assertTrue(src.isRecycled());
    }
}
