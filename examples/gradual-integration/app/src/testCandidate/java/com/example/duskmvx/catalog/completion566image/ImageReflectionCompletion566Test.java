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
 * @date 2026-12-01 22:21:11
 * @version 1.0.0
 * @description addReflection 两个精确重载的翻转行序、逐行 RGB 与渐变 alpha 消费者草稿。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ImageReflectionCompletion566Test extends Completion566ImageTestBase {

    /**
     * 8x4 源图：第 0 行红、第 1 行绿；第 2 行左青右品红；第 3 行左黄右蓝。
     * 底部两行逐行不同且每行左右不同，能同时暴露“不翻转”和“只扩画布”。
     */
    private Bitmap reflectionSource() {
        Bitmap src = solid(8, 4, Color.RED);
        for (int x = 0; x < 8; x++) {
            src.setPixel(x, 1, Color.GREEN);
            src.setPixel(x, 2, x < 4 ? Color.CYAN : Color.MAGENTA);
            src.setPixel(x, 3, x < 4 ? Color.YELLOW : Color.BLUE);
        }
        return src;
    }

    @Test public void addReflection_defaultDrawsFlippedBottomRowsWithGradientAlpha() {
        Bitmap src = reflectionSource();
        assertEquals(Color.CYAN, src.getPixel(0, 2));
        assertEquals(Color.MAGENTA, src.getPixel(7, 2));
        assertEquals(Color.YELLOW, src.getPixel(0, 3));
        assertEquals(Color.BLUE, src.getPixel(7, 3));

        Bitmap result = keep(ImageUtils.INSTANCE.addReflection(src, 2));

        assertNotNull(result);
        assertEquals(8, result.getWidth());
        assertEquals(6, result.getHeight());
        assertEquals(Color.RED, result.getPixel(0, 0));
        assertEquals(Color.GREEN, result.getPixel(7, 1));
        assertEquals(Color.YELLOW & 0x00FFFFFF, result.getPixel(0, 4) & 0x00FFFFFF);
        assertEquals(Color.BLUE & 0x00FFFFFF, result.getPixel(7, 4) & 0x00FFFFFF);
        assertEquals(Color.CYAN & 0x00FFFFFF, result.getPixel(0, 5) & 0x00FFFFFF);
        assertEquals(Color.MAGENTA & 0x00FFFFFF, result.getPixel(7, 5) & 0x00FFFFFF);
        assertEquals(84, Color.alpha(result.getPixel(0, 4)), 1);
        assertEquals(84, Color.alpha(result.getPixel(7, 4)), 1);
        assertEquals(28, Color.alpha(result.getPixel(0, 5)), 1);
        assertEquals(28, Color.alpha(result.getPixel(7, 5)), 1);
        assertFalse(src.isRecycled());
        assertNotSame(src, result);
        assertEquals(Color.YELLOW, src.getPixel(0, 3));
    }

    @Test public void addReflection_recycleDrawsSameFlippedContentAndRecyclesSource() {
        Bitmap src = reflectionSource();

        Bitmap result = keep(ImageUtils.INSTANCE.addReflection(src, 2, true));

        assertNotNull(result);
        assertEquals(8, result.getWidth());
        assertEquals(6, result.getHeight());
        assertEquals(Color.YELLOW & 0x00FFFFFF, result.getPixel(0, 4) & 0x00FFFFFF);
        assertEquals(Color.BLUE & 0x00FFFFFF, result.getPixel(7, 4) & 0x00FFFFFF);
        assertEquals(Color.CYAN & 0x00FFFFFF, result.getPixel(0, 5) & 0x00FFFFFF);
        assertEquals(Color.MAGENTA & 0x00FFFFFF, result.getPixel(7, 5) & 0x00FFFFFF);
        assertEquals(84, Color.alpha(result.getPixel(0, 4)), 1);
        assertEquals(28, Color.alpha(result.getPixel(0, 5)), 1);
        assertTrue(src.isRecycled());
    }
}
