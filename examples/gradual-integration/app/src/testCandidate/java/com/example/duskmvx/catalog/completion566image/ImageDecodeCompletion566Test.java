package com.example.duskmvx.catalog.completion566image;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Color;
import com.example.duskmvx.gradual.R;
import com.lzq.dawn.util.image.ImageUtils;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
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
 * @description getBitmap 十个精确重载的直接消费者草稿。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ImageDecodeCompletion566Test extends Completion566ImageTestBase {

    private File pngFile() throws IOException {
        File file = root.newFile("completion566.png");
        Files.write(file.toPath(), png(quadrants()));
        return file;
    }

    @Test public void getBitmap_resourceIdDecodesExactQuadrants() {
        Bitmap result = keep(ImageUtils.INSTANCE.getBitmap(R.drawable.catalog_android_platform_quadrants));

        assertNotNull(result);
        assertEquals(8, result.getWidth());
        assertEquals(4, result.getHeight());
        assertEquals(Color.RED, result.getPixel(0, 0));
        assertEquals(Color.GREEN, result.getPixel(7, 0));
        assertEquals(Color.BLUE, result.getPixel(0, 3));
        assertEquals(Color.YELLOW, result.getPixel(7, 3));
    }

    @Test public void getBitmap_resourceIdWithBoundsSamplesToExactQuadrants() {
        Bitmap result = keep(ImageUtils.INSTANCE.getBitmap(R.drawable.catalog_android_platform_quadrants, 4, 2));

        assertNotNull(result);
        assertEquals(4, result.getWidth());
        assertEquals(2, result.getHeight());
        assertEquals(Color.RED, result.getPixel(0, 0));
        assertEquals(Color.GREEN, result.getPixel(3, 0));
        assertEquals(Color.BLUE, result.getPixel(0, 1));
        assertEquals(Color.YELLOW, result.getPixel(3, 1));
    }

    @Test public void getBitmap_fileWithBoundsSamplesToExactQuadrants() throws Exception {
        File fixture = pngFile();

        Bitmap result = keep(ImageUtils.INSTANCE.getBitmap(fixture, 4, 2));

        assertNotNull(result);
        assertEquals(4, result.getWidth());
        assertEquals(2, result.getHeight());
        assertEquals(Color.RED, result.getPixel(0, 0));
        assertEquals(Color.GREEN, result.getPixel(3, 0));
        assertEquals(Color.BLUE, result.getPixel(0, 1));
        assertEquals(Color.YELLOW, result.getPixel(3, 1));
        assertNull(ImageUtils.INSTANCE.getBitmap((File) null, 4, 2));
    }

    @Test public void getBitmap_fileDescriptorDecodesExactQuadrants() throws Exception {
        try (FileInputStream input = new FileInputStream(pngFile())) {
            Bitmap result = keep(ImageUtils.INSTANCE.getBitmap(input.getFD()));

            assertNotNull(result);
            assertEquals(8, result.getWidth());
            assertEquals(4, result.getHeight());
            assertEquals(Color.RED, result.getPixel(0, 0));
            assertEquals(Color.GREEN, result.getPixel(7, 0));
            assertEquals(Color.BLUE, result.getPixel(0, 3));
            assertEquals(Color.YELLOW, result.getPixel(7, 3));
        }
    }

    @Test public void getBitmap_fileDescriptorWithBoundsSamplesToExactQuadrants() throws Exception {
        try (FileInputStream input = new FileInputStream(pngFile())) {
            Bitmap result = keep(ImageUtils.INSTANCE.getBitmap(input.getFD(), 4, 2));

            assertNotNull(result);
            assertEquals(4, result.getWidth());
            assertEquals(2, result.getHeight());
            assertEquals(Color.RED, result.getPixel(0, 0));
            assertEquals(Color.GREEN, result.getPixel(3, 0));
            assertEquals(Color.BLUE, result.getPixel(0, 1));
            assertEquals(Color.YELLOW, result.getPixel(3, 1));
        }
    }

    @Test public void getBitmap_inputStreamDecodesExactQuadrants() throws Exception {
        try (InputStream input = new ByteArrayInputStream(png(quadrants()))) {
            Bitmap result = keep(ImageUtils.INSTANCE.getBitmap(input));

            assertNotNull(result);
            assertEquals(8, result.getWidth());
            assertEquals(4, result.getHeight());
            assertEquals(Color.RED, result.getPixel(0, 0));
            assertEquals(Color.GREEN, result.getPixel(7, 0));
            assertEquals(Color.BLUE, result.getPixel(0, 3));
            assertEquals(Color.YELLOW, result.getPixel(7, 3));
        }
    }

    @Test public void getBitmap_forwardOnlyInputStreamWithBoundsSamplesToExactQuadrants() throws Exception {
        try (InputStream input = new FilterInputStream(new ByteArrayInputStream(png(quadrants()))) {
            @Override public boolean markSupported() {
                return false;
            }

            @Override public void reset() throws IOException {
                throw new IOException("不可复位的受控输入流");
            }
        }) {
            Bitmap result = keep(ImageUtils.INSTANCE.getBitmap(input, 4, 2));

            assertNotNull(result);
            assertEquals(4, result.getWidth());
            assertEquals(2, result.getHeight());
            assertEquals(Color.RED, result.getPixel(0, 0));
            assertEquals(Color.GREEN, result.getPixel(3, 0));
            assertEquals(Color.BLUE, result.getPixel(0, 1));
            assertEquals(Color.YELLOW, result.getPixel(3, 1));
        }
        assertNull(ImageUtils.INSTANCE.getBitmap((InputStream) null, 4, 2));
        assertNull(ImageUtils.INSTANCE.getBitmap(new ByteArrayInputStream(new byte[0]), 4, 2));
    }

    @Test public void getBitmap_stringPathWithBoundsSamplesToExactQuadrants() throws Exception {
        File fixture = pngFile();

        Bitmap result = keep(ImageUtils.INSTANCE.getBitmap(fixture.getPath(), 4, 2));

        assertNotNull(result);
        assertEquals(4, result.getWidth());
        assertEquals(2, result.getHeight());
        assertEquals(Color.RED, result.getPixel(0, 0));
        assertEquals(Color.GREEN, result.getPixel(3, 0));
        assertEquals(Color.BLUE, result.getPixel(0, 1));
        assertEquals(Color.YELLOW, result.getPixel(3, 1));
    }

    @Test public void getBitmap_byteArrayDecodesExactQuadrants() {
        byte[] bytes = png(quadrants());

        Bitmap result = keep(ImageUtils.INSTANCE.getBitmap(bytes, 0));

        assertNotNull(result);
        assertEquals(8, result.getWidth());
        assertEquals(4, result.getHeight());
        assertEquals(Color.RED, result.getPixel(0, 0));
        assertEquals(Color.GREEN, result.getPixel(7, 0));
        assertEquals(Color.BLUE, result.getPixel(0, 3));
        assertEquals(Color.YELLOW, result.getPixel(7, 3));
        assertNull(ImageUtils.INSTANCE.getBitmap(new byte[0], 0));
    }

    @Test public void getBitmap_byteArrayWithBoundsSamplesToExactQuadrants() {
        byte[] bytes = png(quadrants());

        Bitmap result = keep(ImageUtils.INSTANCE.getBitmap(bytes, 0, 4, 2));

        assertNotNull(result);
        assertEquals(4, result.getWidth());
        assertEquals(2, result.getHeight());
        assertEquals(Color.RED, result.getPixel(0, 0));
        assertEquals(Color.GREEN, result.getPixel(3, 0));
        assertEquals(Color.BLUE, result.getPixel(0, 1));
        assertEquals(Color.YELLOW, result.getPixel(3, 1));
        assertNull(ImageUtils.INSTANCE.getBitmap(new byte[0], 0, 4, 2));
    }
}
