package com.example.duskmvx.catalog.completion566image;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import com.lzq.dawn.util.image.ImageUtils;
import java.util.Arrays;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/**
 * @projectName DuskMVX
 * @author DuskMVX
 * @date 2026-12-01 21:51:07
 * @version 1.0.0
 * @description bitmap2Bytes / bitmap2Drawable / bytes2Drawable / drawable2Bitmap / drawable2Bytes / compressByQuality 的精确重载消费者草稿。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ImageConversionCompletion566Test extends Completion566ImageTestBase {

    private static final byte[] PNG_SIGNATURE = {(byte) 137, 80, 78, 71, 13, 10, 26, 10};

    @Test public void bitmap2Bytes_withPngFormatEncodesExactQuadrants() {
        Bitmap src = quadrants();

        byte[] result = ImageUtils.INSTANCE.bitmap2Bytes(src, Bitmap.CompressFormat.PNG, 100);

        assertNotNull(result);
        assertArrayEquals(PNG_SIGNATURE, Arrays.copyOf(result, 8));
        Bitmap decoded = keep(BitmapFactory.decodeByteArray(result, 0, result.length));
        assertNotNull(decoded);
        assertEquals(8, decoded.getWidth());
        assertEquals(4, decoded.getHeight());
        assertEquals(Color.RED, decoded.getPixel(0, 0));
        assertEquals(Color.GREEN, decoded.getPixel(7, 0));
        assertEquals(Color.BLUE, decoded.getPixel(0, 3));
        assertEquals(Color.YELLOW, decoded.getPixel(7, 3));
        assertFalse(src.isRecycled());
        assertNull(ImageUtils.INSTANCE.bitmap2Bytes(null, Bitmap.CompressFormat.PNG, 100));
    }

    @Test public void bitmap2Drawable_wrapsExactSourcePixels() {
        Bitmap src = quadrants();

        Drawable result = ImageUtils.INSTANCE.bitmap2Drawable(src);

        assertNotNull(result);
        assertTrue(result instanceof BitmapDrawable);
        Bitmap embedded = keep(((BitmapDrawable) result).getBitmap());
        assertEquals(8, embedded.getWidth());
        assertEquals(4, embedded.getHeight());
        assertEquals(Color.RED, embedded.getPixel(0, 0));
        assertEquals(Color.GREEN, embedded.getPixel(7, 0));
        assertEquals(Color.BLUE, embedded.getPixel(0, 3));
        assertEquals(Color.YELLOW, embedded.getPixel(7, 3));
        assertFalse(src.isRecycled());
        assertNull(ImageUtils.INSTANCE.bitmap2Drawable(null));
    }

    @Test public void bytes2Drawable_decodesExactQuadrants() {
        byte[] bytes = png(quadrants());

        Drawable result = ImageUtils.INSTANCE.bytes2Drawable(bytes);

        assertNotNull(result);
        assertTrue(result instanceof BitmapDrawable);
        Bitmap embedded = keep(((BitmapDrawable) result).getBitmap());
        assertEquals(8, embedded.getWidth());
        assertEquals(4, embedded.getHeight());
        assertEquals(Color.RED, embedded.getPixel(0, 0));
        assertEquals(Color.GREEN, embedded.getPixel(7, 0));
        assertEquals(Color.BLUE, embedded.getPixel(0, 3));
        assertEquals(Color.YELLOW, embedded.getPixel(7, 3));
        assertNull(ImageUtils.INSTANCE.bytes2Drawable(new byte[0]));
    }

    @Test public void drawable2Bitmap_returnsUnderlyingBitmapWithExactPixels() {
        Bitmap src = quadrants();
        BitmapDrawable drawable = new BitmapDrawable(RuntimeEnvironment.getApplication().getResources(), src);

        Bitmap result = keep(ImageUtils.INSTANCE.drawable2Bitmap(drawable));

        assertNotNull(result);
        assertSame(src, result);
        assertEquals(8, result.getWidth());
        assertEquals(4, result.getHeight());
        assertEquals(Color.RED, result.getPixel(0, 0));
        assertEquals(Color.GREEN, result.getPixel(7, 0));
        assertEquals(Color.BLUE, result.getPixel(0, 3));
        assertEquals(Color.YELLOW, result.getPixel(7, 3));
        assertFalse(src.isRecycled());
        assertNull(ImageUtils.INSTANCE.drawable2Bitmap(null));
    }

    @Test public void drawable2Bytes_defaultPngEncodesExactQuadrants() {
        Bitmap src = quadrants();
        BitmapDrawable drawable = new BitmapDrawable(RuntimeEnvironment.getApplication().getResources(), src);

        byte[] result = ImageUtils.INSTANCE.drawable2Bytes(drawable);

        assertNotNull(result);
        assertArrayEquals(PNG_SIGNATURE, Arrays.copyOf(result, 8));
        Bitmap decoded = keep(BitmapFactory.decodeByteArray(result, 0, result.length));
        assertNotNull(decoded);
        assertEquals(8, decoded.getWidth());
        assertEquals(4, decoded.getHeight());
        assertEquals(Color.RED, decoded.getPixel(0, 0));
        assertEquals(Color.GREEN, decoded.getPixel(7, 0));
        assertEquals(Color.BLUE, decoded.getPixel(0, 3));
        assertEquals(Color.YELLOW, decoded.getPixel(7, 3));
        assertFalse(src.isRecycled());
        assertNull(ImageUtils.INSTANCE.drawable2Bytes(null));
    }

    @Test public void drawable2Bytes_withPngFormatEncodesExactQuadrants() {
        Bitmap src = quadrants();
        BitmapDrawable drawable = new BitmapDrawable(RuntimeEnvironment.getApplication().getResources(), src);

        byte[] result = ImageUtils.INSTANCE.drawable2Bytes(drawable, Bitmap.CompressFormat.PNG, 100);

        assertNotNull(result);
        assertArrayEquals(PNG_SIGNATURE, Arrays.copyOf(result, 8));
        Bitmap decoded = keep(BitmapFactory.decodeByteArray(result, 0, result.length));
        assertNotNull(decoded);
        assertEquals(8, decoded.getWidth());
        assertEquals(4, decoded.getHeight());
        assertEquals(Color.RED, decoded.getPixel(0, 0));
        assertEquals(Color.GREEN, decoded.getPixel(7, 0));
        assertEquals(Color.BLUE, decoded.getPixel(0, 3));
        assertEquals(Color.YELLOW, decoded.getPixel(7, 3));
        assertFalse(src.isRecycled());
        assertNull(ImageUtils.INSTANCE.drawable2Bytes(null, Bitmap.CompressFormat.PNG, 100));
    }

    @Test public void compressByQuality_intQualityMatchesPlatformReferenceAndKeepsSource() {
        Bitmap src = patternedJpegSource();
        int quality = 90;
        byte[] reference = jpegReference(src, quality);
        byte[] lowerQuality = jpegReference(src, 60);

        byte[] result = ImageUtils.INSTANCE.compressByQuality(src, quality);

        assertNotNull(result);
        assertArrayEquals(reference, result);
        assertFalse("90 与 60 的独立平台参考编码必须可观察不同", Arrays.equals(reference, lowerQuality));
        assertEquals(255, result[0] & 255);
        assertEquals(216, result[1] & 255);
        Bitmap decoded = keep(BitmapFactory.decodeByteArray(result, 0, result.length));
        assertNotNull(decoded);
        assertEquals(16, decoded.getWidth());
        assertEquals(16, decoded.getHeight());
        int pixel = decoded.getPixel(2, 8);
        assertEquals(255, Color.red(pixel), 6);
        assertEquals(0, Color.green(pixel), 6);
        assertEquals(0, Color.blue(pixel), 6);
        assertFalse(src.isRecycled());
    }

    @Test public void compressByQuality_intQualityWithRecycleMatchesPlatformReferenceAndRecyclesSource() {
        Bitmap src = patternedJpegSource();
        int quality = 90;
        byte[] reference = jpegReference(src, quality);
        byte[] lowerQuality = jpegReference(src, 60);

        byte[] result = ImageUtils.INSTANCE.compressByQuality(src, quality, true);

        assertNotNull(result);
        assertArrayEquals(reference, result);
        assertFalse("90 与 60 的独立平台参考编码必须可观察不同", Arrays.equals(reference, lowerQuality));
        assertEquals(255, result[0] & 255);
        assertEquals(216, result[1] & 255);
        Bitmap decoded = keep(BitmapFactory.decodeByteArray(result, 0, result.length));
        assertNotNull(decoded);
        assertEquals(16, decoded.getWidth());
        assertEquals(16, decoded.getHeight());
        int pixel = decoded.getPixel(2, 8);
        assertEquals(255, Color.red(pixel), 6);
        assertEquals(0, Color.green(pixel), 6);
        assertEquals(0, Color.blue(pixel), 6);
        assertTrue(src.isRecycled());
        Bitmap invalid = solid(2, 2, Color.RED);
        assertThrows(IllegalArgumentException.class, () -> ImageUtils.INSTANCE.compressByQuality(invalid, 101, true));
        assertFalse(invalid.isRecycled());
    }
}
