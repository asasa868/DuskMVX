package com.example.duskmvx.catalog.androidplatform;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import androidx.exifinterface.media.ExifInterface;
import com.example.duskmvx.gradual.R;
import com.lzq.dawn.DawnBridge;
import com.lzq.dawn.util.image.ImageType;
import com.lzq.dawn.util.image.ImageUtils;
import java.io.*;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/** 每个重载都有实际调用；像素期望来自固定四色图与明确的几何变换。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ImageCatalogTest {
    @Rule public TemporaryFolder root = new TemporaryFolder();
    private final List<Bitmap> owned = new ArrayList<>();
    private Bitmap src;
    private File fixture;
    private byte[] bytes;

    @Before public void prepareOwnedFixtures() throws Exception {
        DawnBridge.INSTANCE.init(RuntimeEnvironment.getApplication(), false);
        try (InputStream input = RuntimeEnvironment.getApplication().getAssets().open("catalog/android-platform/quadrants.png")) {
            bytes = input.readAllBytes();
        }
        fixture = root.newFile("source.png");
        Files.write(fixture.toPath(), bytes);
        src = keep(keep(BitmapFactory.decodeByteArray(bytes, 0, bytes.length)).copy(Bitmap.Config.ARGB_8888, true));
    }

    @After public void releaseOwnedBitmaps() {
        for (Bitmap bitmap : owned) if (!bitmap.isRecycled()) bitmap.recycle();
    }

    private Bitmap keep(Bitmap bitmap) {
        if (bitmap != null) owned.add(bitmap);
        return bitmap;
    }

    private Bitmap solid(int width, int height, int color) {
        Bitmap bitmap = keep(Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888));
        bitmap.eraseColor(color);
        return bitmap;
    }

    private Bitmap checked(Bitmap bitmap, int width, int height) {
        keep(bitmap);
        assertNotNull("正常图像必须可解码", bitmap);
        assertEquals(width, bitmap.getWidth());
        assertEquals(height, bitmap.getHeight());
        return bitmap;
    }

    private void quadrants(Bitmap bitmap, int width, int height) {
        checked(bitmap, width, height);
        assertEquals(Color.RED, bitmap.getPixel(0, 0));
        assertEquals(Color.GREEN, bitmap.getPixel(width - 1, 0));
        assertEquals(Color.BLUE, bitmap.getPixel(0, height - 1));
        assertEquals(Color.YELLOW, bitmap.getPixel(width - 1, height - 1));
    }

    private void encodedPng(byte[] encoded) {
        assertArrayEquals(new byte[]{(byte)137, 80, 78, 71, 13, 10, 26, 10}, java.util.Arrays.copyOf(encoded, 8));
        quadrants(BitmapFactory.decodeByteArray(encoded, 0, encoded.length), 8, 4);
    }

    private void jpeg(byte[] encoded, int width, int height) {
        assertEquals(255, encoded[0] & 255);
        assertEquals(216, encoded[1] & 255);
        Bitmap decoded = checked(BitmapFactory.decodeByteArray(encoded, 0, encoded.length), width, height);
        int color = decoded.getPixel(width / 2, height / 2);
        assertEquals(255, Color.red(color), 3);
        assertEquals(0, Color.green(color), 3);
        assertEquals(0, Color.blue(color), 3);
    }

    private void mask(Bitmap bitmap) {
        checked(bitmap, 16, 16);
        assertEquals(0, Color.alpha(bitmap.getPixel(0, 0)));
        assertEquals(Color.WHITE, bitmap.getPixel(8, 8));
    }

    private void whiteJustInsideFourPixelBorder(Bitmap bitmap, int x, int y) {
        int pixel = bitmap.getPixel(x, y);
        assertEquals(255, Color.alpha(pixel));
        assertEquals(255, Color.green(pixel));
        // 圆弧内边缘可能覆盖像素的一小部分，八级容差仍会拒绝五像素的绿色边线。
        assertEquals(255, Color.red(pixel), 8);
        assertEquals(255, Color.blue(pixel), 8);
    }

    private void coloredFourPixelBorder(Bitmap bitmap) {
        checked(bitmap, 32, 32);
        assertEquals(0, Color.alpha(bitmap.getPixel(0, 0)));
        assertEquals(Color.WHITE, bitmap.getPixel(16, 16));
        assertEquals(Color.GREEN, bitmap.getPixel(16, 1));
        assertEquals(Color.GREEN, bitmap.getPixel(16, 3));
        whiteJustInsideFourPixelBorder(bitmap, 16, 4);
        assertEquals(Color.WHITE, bitmap.getPixel(16, 5));
        assertEquals(Color.GREEN, bitmap.getPixel(1, 16));
        assertEquals(Color.GREEN, bitmap.getPixel(3, 16));
        whiteJustInsideFourPixelBorder(bitmap, 4, 16);
        assertEquals(Color.WHITE, bitmap.getPixel(5, 16));
        assertEquals(Color.GREEN, bitmap.getPixel(30, 16));
        assertEquals(Color.GREEN, bitmap.getPixel(28, 16));
        whiteJustInsideFourPixelBorder(bitmap, 27, 16);
        assertEquals(Color.WHITE, bitmap.getPixel(26, 16));
        assertEquals(Color.GREEN, bitmap.getPixel(16, 30));
        assertEquals(Color.GREEN, bitmap.getPixel(16, 28));
        whiteJustInsideFourPixelBorder(bitmap, 16, 27);
        assertEquals(Color.WHITE, bitmap.getPixel(16, 26));
    }

    private void transparentDefaultCircleBorder(Bitmap bitmap) {
        checked(bitmap, 32, 32);
        assertEquals(0, Color.alpha(bitmap.getPixel(0, 0)));
        assertEquals(Color.WHITE, bitmap.getPixel(16, 16));
        assertEquals(Color.WHITE, bitmap.getPixel(16, 1));
        assertEquals(Color.WHITE, bitmap.getPixel(16, 3));
        assertEquals(Color.WHITE, bitmap.getPixel(1, 16));
        assertEquals(Color.WHITE, bitmap.getPixel(3, 16));
        assertEquals(Color.WHITE, bitmap.getPixel(30, 16));
        assertEquals(Color.WHITE, bitmap.getPixel(16, 30));
    }

    private void transparentDefaultCornerBorder(Bitmap bitmap) {
        checked(bitmap, 32, 32);
        assertEquals(0, Color.alpha(bitmap.getPixel(0, 0)));
        assertEquals(Color.WHITE, bitmap.getPixel(16, 16));
        // 默认透明描边不会着色；四像素宽度使填充边界向内收进两像素。
        assertEquals(0, Color.alpha(bitmap.getPixel(16, 0)));
        assertEquals(0, Color.alpha(bitmap.getPixel(16, 1)));
        assertEquals(Color.WHITE, bitmap.getPixel(16, 2));
        assertEquals(Color.WHITE, bitmap.getPixel(16, 3));
        assertEquals(0, Color.alpha(bitmap.getPixel(1, 16)));
        assertEquals(Color.WHITE, bitmap.getPixel(2, 16));
    }

    private void asymmetricCornerRadii(Bitmap bitmap) {
        assertEquals("左上二像素半径保留此处边线", Color.GREEN, bitmap.getPixel(1, 2));
        assertEquals("右上十二像素半径裁去此处", 0, Color.alpha(bitmap.getPixel(28, 3)));
        assertEquals("右下八像素半径保留此处边线", Color.GREEN, bitmap.getPixel(28, 28));
        assertEquals("右下八像素半径裁去更靠外位置", 0, Color.alpha(bitmap.getPixel(30, 29)));
        assertEquals("左下零半径保留直角边线", Color.GREEN, bitmap.getPixel(0, 31));
    }

    private void border(Bitmap bitmap) {
        checked(bitmap, 16, 16);
        assertEquals(Color.GREEN, bitmap.getPixel(8, 1));
        assertEquals(Color.WHITE, bitmap.getPixel(8, 8));
    }

    private void watermark(Bitmap bitmap) {
        checked(bitmap, 32, 32);
        assertEquals(Color.WHITE, bitmap.getPixel(31, 31));
        int changed = 0;
        for (int y = 0; y < 20; y++) for (int x = 0; x < 20; x++) {
            int pixel = bitmap.getPixel(x, y);
            if (Color.green(pixel) > Color.red(pixel) + 20 && Color.green(pixel) > Color.blue(pixel) + 20) changed++;
        }
        assertTrue("文字区域应包含绿色字形像素", changed >= 4);
    }
    @Test public void addCircleBorder_c8087a8c() throws Exception {
        src = solid(16, 16, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.addCircleBorder(src, 4f, Color.GREEN); border(result); assertFalse(src.isRecycled()); assertNotSame(src, result);
    }

    @Test public void addCircleBorder_a6096cc6() throws Exception {
        src = solid(16, 16, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.addCircleBorder(src, 4f, Color.GREEN, true); border(result); assertFalse(src.isRecycled()); assertSame(src, result);
    }

    @Test public void addCornerBorder_d3a98f4a() throws Exception {
        src = solid(16, 16, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.addCornerBorder(src, 4f, Color.GREEN, 4f); border(result); assertFalse(src.isRecycled()); assertNotSame(src, result);
    }

    @Test public void addCornerBorder_f53dc664() throws Exception {
        src = solid(16, 16, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.addCornerBorder(src, 4f, Color.GREEN, 4f, true); border(result); assertFalse(src.isRecycled()); assertSame(src, result);
    }

    @Test public void addCornerBorder_43a50de3() throws Exception {
        src = solid(16, 16, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.addCornerBorder(src, 4f, Color.GREEN, new float[]{4f,4f,4f,4f,4f,4f,4f,4f}); border(result); assertFalse(src.isRecycled()); assertNotSame(src, result);
    }

    @Test public void addCornerBorder_f7ed8790() throws Exception {
        src = solid(16, 16, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.addCornerBorder(src, 4f, Color.GREEN, new float[]{4f,4f,4f,4f,4f,4f,4f,4f}, true); border(result); assertFalse(src.isRecycled()); assertSame(src, result);
    }

    @Test public void addImageWatermark_80e7c3b2() throws Exception {
        Bitmap stamp = solid(2, 2, Color.MAGENTA);
        Bitmap result = ImageUtils.INSTANCE.addImageWatermark(src, stamp, 1, 1, 255); checked(result, 8, 4); assertEquals(Color.MAGENTA, result.getPixel(1, 1)); assertEquals(Color.YELLOW, result.getPixel(7, 3)); assertFalse(stamp.isRecycled()); assertEquals(false, src.isRecycled());
    }

    @Test public void addImageWatermark_8f91a328() throws Exception {
        Bitmap stamp = solid(2, 2, Color.MAGENTA);
        Bitmap result = ImageUtils.INSTANCE.addImageWatermark(src, stamp, 1, 1, 255, true); checked(result, 8, 4); assertEquals(Color.MAGENTA, result.getPixel(1, 1)); assertEquals(Color.YELLOW, result.getPixel(7, 3)); assertFalse(stamp.isRecycled()); assertEquals(true, src.isRecycled());
    }

    @Test public void addReflection_1b74888d() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.addReflection(src, 2); checked(result, 8, 6); assertEquals(Color.RED, result.getPixel(0, 0)); assertEquals(84, Color.alpha(result.getPixel(7, 4)), 1); assertEquals(false, src.isRecycled());
    }

    @Test public void addReflection_06807873() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.addReflection(src, 2, true); checked(result, 8, 6); assertEquals(Color.RED, result.getPixel(0, 0)); assertEquals(84, Color.alpha(result.getPixel(7, 4)), 1); assertEquals(true, src.isRecycled());
    }

    @Test public void addTextWatermark_eb286637() throws Exception {
        src = solid(32, 32, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.addTextWatermark(src, "M", 16f, Color.GREEN, 0f, 0f, true); watermark(result); assertEquals(true, src.isRecycled());
    }

    @Test public void addTextWatermark_5f0796dd() throws Exception {
        src = solid(32, 32, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.addTextWatermark(src, "M", 16, Color.GREEN, 0f, 0f); watermark(result); assertEquals(false, src.isRecycled());
    }

    @Test public void bitmap2Bytes_0e18c5a6() throws Exception {
        
        byte[] result = ImageUtils.INSTANCE.bitmap2Bytes(src); encodedPng(result); assertFalse(src.isRecycled());
    }

    @Test public void bitmap2Bytes_0de357cb() throws Exception {
        
        byte[] result = ImageUtils.INSTANCE.bitmap2Bytes(src, Bitmap.CompressFormat.PNG, 100); encodedPng(result); assertFalse(src.isRecycled());
    }

    @Test public void bitmap2Drawable_5e4ea773() throws Exception {
        
        Drawable result = ImageUtils.INSTANCE.bitmap2Drawable(src); assertTrue(result instanceof BitmapDrawable); quadrants(((BitmapDrawable) result).getBitmap(), 8, 4);
    }

    @Test public void bytes2Bitmap_eb39e471() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.bytes2Bitmap(bytes); quadrants(result, 8, 4);
    }

    @Test public void bytes2Drawable_5b3c9301() throws Exception {
        
        Drawable result = ImageUtils.INSTANCE.bytes2Drawable(bytes); assertTrue(result instanceof BitmapDrawable); quadrants(((BitmapDrawable) result).getBitmap(), 8, 4);
    }

    @Test public void calculateInSampleSize_677174a1() throws Exception {
        BitmapFactory.Options options = new BitmapFactory.Options(); options.outWidth = 32; options.outHeight = 16;
        int result = ImageUtils.INSTANCE.calculateInSampleSize(options, 8, 4); assertEquals(4, result);
    }

    @Test public void clip_9edcb508() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.clip(src, 4, 0, 4, 2); checked(result, 4, 2); assertEquals(Color.GREEN, result.getPixel(0, 0)); assertEquals(false, src.isRecycled());
    }

    @Test public void clip_0a435789() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.clip(src, 4, 0, 4, 2, true); checked(result, 4, 2); assertEquals(Color.GREEN, result.getPixel(0, 0)); assertEquals(true, src.isRecycled());
    }

    @Test public void compressByQuality_fd8e082e() throws Exception {
        src = solid(8, 4, Color.RED);
        byte[] result = ImageUtils.INSTANCE.compressByQuality(src, 90); jpeg(result, 8, 4); assertEquals(false, src.isRecycled());
    }

    @Test public void compressByQuality_29ef7b12() throws Exception {
        src = solid(8, 4, Color.RED);
        byte[] result = ImageUtils.INSTANCE.compressByQuality(src, 90, true); jpeg(result, 8, 4); assertEquals(true, src.isRecycled());
    }

    @Test public void compressByQuality_6afff0d6() throws Exception {
        src = solid(8, 4, Color.RED);
        byte[] result = ImageUtils.INSTANCE.compressByQuality(src, 8192L); jpeg(result, 8, 4); assertTrue(result.length <= 8192); assertEquals(false, src.isRecycled());
    }

    @Test public void compressByQuality_c76e8852() throws Exception {
        src = solid(8, 4, Color.RED);
        byte[] result = ImageUtils.INSTANCE.compressByQuality(src, 8192L, true); jpeg(result, 8, 4); assertTrue(result.length <= 8192); assertEquals(true, src.isRecycled());
    }

    @Test public void compressBySampleSize_00fa4a4d() throws Exception {
        src = solid(8, 4, Color.RED);
        Bitmap result = ImageUtils.INSTANCE.compressBySampleSize(src, 2); checked(result, 4, 2); assertEquals(255, Color.red(result.getPixel(2, 1)), 3); assertEquals(0, Color.green(result.getPixel(2, 1)), 3); assertEquals(0, Color.blue(result.getPixel(2, 1)), 3); assertEquals(false, src.isRecycled());
    }

    @Test public void compressBySampleSize_73f559c7() throws Exception {
        src = solid(8, 4, Color.RED);
        Bitmap result = ImageUtils.INSTANCE.compressBySampleSize(src, 4, 2); checked(result, 4, 2); assertEquals(255, Color.red(result.getPixel(2, 1)), 3); assertEquals(0, Color.green(result.getPixel(2, 1)), 3); assertEquals(0, Color.blue(result.getPixel(2, 1)), 3); assertEquals(false, src.isRecycled());
    }

    @Test public void compressBySampleSize_1ecdd6cc() throws Exception {
        src = solid(8, 4, Color.RED);
        Bitmap result = ImageUtils.INSTANCE.compressBySampleSize(src, 4, 2, true); checked(result, 4, 2); assertEquals(255, Color.red(result.getPixel(2, 1)), 3); assertEquals(0, Color.green(result.getPixel(2, 1)), 3); assertEquals(0, Color.blue(result.getPixel(2, 1)), 3); assertEquals(true, src.isRecycled());
    }

    @Test public void compressBySampleSize_8f025bd3() throws Exception {
        src = solid(8, 4, Color.RED);
        Bitmap result = ImageUtils.INSTANCE.compressBySampleSize(src, 2, true); checked(result, 4, 2); assertEquals(255, Color.red(result.getPixel(2, 1)), 3); assertEquals(0, Color.green(result.getPixel(2, 1)), 3); assertEquals(0, Color.blue(result.getPixel(2, 1)), 3); assertEquals(true, src.isRecycled());
    }

    @Test public void compressByScale_888d6058() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.compressByScale(src, 0.5f, 0.5f); quadrants(result, 4, 2); assertEquals(false, src.isRecycled());
    }

    @Test public void compressByScale_fe581a1d() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.compressByScale(src, 0.5f, 0.5f, true); quadrants(result, 4, 2); assertEquals(true, src.isRecycled());
    }

    @Test public void compressByScale_b7a7cb34() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.compressByScale(src, 4, 2); quadrants(result, 4, 2); assertEquals(false, src.isRecycled());
    }

    @Test public void compressByScale_99de4b61() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.compressByScale(src, 4, 2, true); quadrants(result, 4, 2); assertEquals(true, src.isRecycled());
    }

    @Test public void drawColor_759aad67() throws Exception {
        src = solid(8, 4, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.drawColor(src, Color.BLUE); checked(result, 8, 4); assertEquals(Color.BLUE, result.getPixel(3, 2)); assertFalse(src.isRecycled()); assertNotSame(src, result); assertEquals(Color.WHITE, src.getPixel(3, 2));
    }

    @Test public void drawColor_58da93bc() throws Exception {
        src = solid(8, 4, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.drawColor(src, Color.BLUE, true); checked(result, 8, 4); assertEquals(Color.BLUE, result.getPixel(3, 2)); assertFalse(src.isRecycled()); assertSame(src, result);
    }

    @Test public void drawable2Bitmap_ec58004c() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.drawable2Bitmap(new BitmapDrawable(RuntimeEnvironment.getApplication().getResources(), src)); quadrants(result, 8, 4); assertFalse(src.isRecycled());
    }

    @Test public void drawable2Bytes_964f565d() throws Exception {
        
        byte[] result = ImageUtils.INSTANCE.drawable2Bytes(new BitmapDrawable(RuntimeEnvironment.getApplication().getResources(), src)); encodedPng(result); assertFalse(src.isRecycled());
    }

    @Test public void drawable2Bytes_0a1137a6() throws Exception {
        
        byte[] result = ImageUtils.INSTANCE.drawable2Bytes(new BitmapDrawable(RuntimeEnvironment.getApplication().getResources(), src), Bitmap.CompressFormat.PNG, 100); encodedPng(result); assertFalse(src.isRecycled());
    }

    @Test public void getBitmap_215cfb7f() throws Exception {
        
        quadrants(ImageUtils.INSTANCE.getBitmap(R.drawable.catalog_android_platform_quadrants), 8, 4);
    }

    @Test public void getBitmap_f12b44b6() throws Exception {
        
        quadrants(ImageUtils.INSTANCE.getBitmap(R.drawable.catalog_android_platform_quadrants, 4, 2), 4, 2);
    }

    @Test public void getBitmap_6a5c3d7d() throws Exception {
        
        quadrants(ImageUtils.INSTANCE.getBitmap(fixture), 8, 4);
    }

    @Test public void getBitmap_14be3891() throws Exception {
        
        quadrants(ImageUtils.INSTANCE.getBitmap(fixture, 4, 2), 4, 2);
    }

    @Test public void getBitmap_572d55e5() throws Exception {
        
        try (FileInputStream input = new FileInputStream(fixture)) { quadrants(ImageUtils.INSTANCE.getBitmap(input.getFD()), 8, 4); }
    }

    @Test public void getBitmap_3d2e7dad() throws Exception {
        
        try (FileInputStream input = new FileInputStream(fixture)) { quadrants(ImageUtils.INSTANCE.getBitmap(input.getFD(), 4, 2), 4, 2); }
    }

    @Test public void getBitmap_7a91e27e() throws Exception {
        
        try (InputStream input = new ByteArrayInputStream(bytes)) { quadrants(ImageUtils.INSTANCE.getBitmap(input), 8, 4); }
    }

    @Test public void getBitmap_13926052() throws Exception {
        
        try (InputStream input = new ByteArrayInputStream(bytes)) { quadrants(ImageUtils.INSTANCE.getBitmap(input, 4, 2), 4, 2); }
    }

    @Test public void getBitmap_79e3b205() throws Exception {
        
        quadrants(ImageUtils.INSTANCE.getBitmap(fixture.getPath()), 8, 4);
    }

    @Test public void getBitmap_a40c9fc1() throws Exception {
        
        quadrants(ImageUtils.INSTANCE.getBitmap(fixture.getPath(), 4, 2), 4, 2);
    }

    @Test public void getBitmap_2b63b2db() throws Exception {
        
        quadrants(ImageUtils.INSTANCE.getBitmap(bytes, 0), 8, 4);
    }

    @Test public void getBitmap_f8f0a3a6() throws Exception {
        
        quadrants(ImageUtils.INSTANCE.getBitmap(bytes, 0, 4, 2), 4, 2);
    }

    @Test public void getImageType_279efdd0() throws Exception {
        
        ImageType result = ImageUtils.INSTANCE.getImageType(fixture); assertEquals(ImageType.TYPE_PNG, result);
    }

    @Test public void getImageType_cf0031fb() throws Exception {
        
        ImageType result = ImageUtils.INSTANCE.getImageType(fixture.getPath()); assertEquals(ImageType.TYPE_PNG, result);
    }

    @Test public void getRotateDegree_1b55976e() throws Exception {
        File target = root.newFile("orientation.jpg"); try (OutputStream output = new FileOutputStream(target)) { src.compress(Bitmap.CompressFormat.JPEG, 100, output); } ExifInterface exif = new ExifInterface(target.getPath()); exif.setAttribute(ExifInterface.TAG_ORIENTATION, "6"); exif.saveAttributes();
        int result = ImageUtils.INSTANCE.getRotateDegree(target.getPath()); assertEquals(90, result);
    }

    @Test public void getSize_6e873ec8() throws Exception {
        
        int[] result = ImageUtils.INSTANCE.getSize(fixture); assertArrayEquals(new int[]{8, 4}, result);
    }

    @Test public void getSize_2c56df51() throws Exception {
        
        int[] result = ImageUtils.INSTANCE.getSize(fixture.getPath()); assertArrayEquals(new int[]{8, 4}, result);
    }

    @Test public void isImage_72d3012d() throws Exception {
        
        boolean result = ImageUtils.INSTANCE.isImage(fixture); assertTrue(result);
    }

    @Test public void isImage_2aff4127() throws Exception {
        
        boolean result = ImageUtils.INSTANCE.isImage(fixture.getPath()); assertTrue(result);
    }

    @Test public void rotate_91861082() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.rotate(src, 90, 0f, 0f); checked(result, 4, 8); assertEquals(Color.RED, result.getPixel(3, 0)); assertEquals(Color.YELLOW, result.getPixel(0, 7)); assertEquals(false, src.isRecycled());
    }

    @Test public void rotate_3360bc1f() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.rotate(src, 90, 0f, 0f, true); checked(result, 4, 8); assertEquals(Color.RED, result.getPixel(3, 0)); assertEquals(Color.YELLOW, result.getPixel(0, 7)); assertEquals(true, src.isRecycled());
    }

    @Test public void save_709a6054() throws Exception {
        File target = new File(root.getRoot(), "saved.png");
        boolean result = ImageUtils.INSTANCE.save(src, target, Bitmap.CompressFormat.PNG); assertTrue(result); quadrants(BitmapFactory.decodeFile(target.getPath()), 8, 4); assertEquals(false, src.isRecycled());
    }

    @Test public void save_ddb65439() throws Exception {
        File target = new File(root.getRoot(), "saved.png");
        boolean result = ImageUtils.INSTANCE.save(src, target, Bitmap.CompressFormat.PNG, 91); assertTrue(result); quadrants(BitmapFactory.decodeFile(target.getPath()), 8, 4); assertEquals(false, src.isRecycled());
    }

    @Test public void save_d553bed1() throws Exception {
        File target = new File(root.getRoot(), "saved.png");
        boolean result = ImageUtils.INSTANCE.save(src, target, Bitmap.CompressFormat.PNG, 91, true); assertTrue(result); quadrants(BitmapFactory.decodeFile(target.getPath()), 8, 4); assertEquals(true, src.isRecycled());
    }

    @Test public void save_d196aafe() throws Exception {
        File target = new File(root.getRoot(), "saved.png");
        boolean result = ImageUtils.INSTANCE.save(src, target, Bitmap.CompressFormat.PNG, true); assertTrue(result); quadrants(BitmapFactory.decodeFile(target.getPath()), 8, 4); assertEquals(true, src.isRecycled());
    }

    @Test public void save_281dcb24() throws Exception {
        File target = new File(root.getRoot(), "saved.png");
        boolean result = ImageUtils.INSTANCE.save(src, target.getPath(), Bitmap.CompressFormat.PNG); assertTrue(result); quadrants(BitmapFactory.decodeFile(target.getPath()), 8, 4); assertEquals(false, src.isRecycled());
    }

    @Test public void save_b56f385e() throws Exception {
        File target = new File(root.getRoot(), "saved.png");
        boolean result = ImageUtils.INSTANCE.save(src, target.getPath(), Bitmap.CompressFormat.PNG, 91); assertTrue(result); quadrants(BitmapFactory.decodeFile(target.getPath()), 8, 4); assertEquals(false, src.isRecycled());
    }

    @Test public void save_68bb0d87() throws Exception {
        File target = new File(root.getRoot(), "saved.png");
        boolean result = ImageUtils.INSTANCE.save(src, target.getPath(), Bitmap.CompressFormat.PNG, 91, true); assertTrue(result); quadrants(BitmapFactory.decodeFile(target.getPath()), 8, 4); assertEquals(true, src.isRecycled());
    }

    @Test public void save_cb977a3e() throws Exception {
        File target = new File(root.getRoot(), "saved.png");
        boolean result = ImageUtils.INSTANCE.save(src, target.getPath(), Bitmap.CompressFormat.PNG, true); assertTrue(result); quadrants(BitmapFactory.decodeFile(target.getPath()), 8, 4); assertEquals(true, src.isRecycled());
    }

    @Test public void scale_209abadd() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.scale(src, 0.5f, 0.5f); quadrants(result, 4, 2); assertEquals(false, src.isRecycled());
    }

    @Test public void scale_55dc4a16() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.scale(src, 0.5f, 0.5f, true); quadrants(result, 4, 2); assertEquals(true, src.isRecycled());
    }

    @Test public void scale_5a8d2b70() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.scale(src, 4, 2); quadrants(result, 4, 2); assertEquals(false, src.isRecycled());
    }

    @Test public void scale_4de9da65() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.scale(src, 4, 2, true); quadrants(result, 4, 2); assertEquals(true, src.isRecycled());
    }

    @Test public void skew_9d61c92b() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.skew(src, 1f, 0f); checked(result, 12, 4); assertEquals(Color.RED, result.getPixel(2, 1)); assertEquals(Color.YELLOW, result.getPixel(9, 3)); assertEquals(false, src.isRecycled());
    }

    @Test public void skew_5fa662bc() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.skew(src, 1f, 0f, 0f); checked(result, 12, 4); assertEquals(Color.RED, result.getPixel(2, 1)); assertEquals(Color.YELLOW, result.getPixel(9, 3)); assertEquals(false, src.isRecycled());
    }

    @Test public void skew_6d349f57() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.skew(src, 1f, 0f, 0f, 0f); checked(result, 12, 4); assertEquals(Color.RED, result.getPixel(2, 1)); assertEquals(Color.YELLOW, result.getPixel(9, 3)); assertEquals(false, src.isRecycled());
    }

    @Test public void skew_20c8d80f() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.skew(src, 1f, 0f, 0f, 0f, true); checked(result, 12, 4); assertEquals(Color.RED, result.getPixel(2, 1)); assertEquals(Color.YELLOW, result.getPixel(9, 3)); assertEquals(true, src.isRecycled());
    }

    @Test public void skew_db682952() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.skew(src, 1f, 0f, true); checked(result, 12, 4); assertEquals(Color.RED, result.getPixel(2, 1)); assertEquals(Color.YELLOW, result.getPixel(9, 3)); assertEquals(true, src.isRecycled());
    }

    @Test public void stackBlur_a110d9e6() throws Exception {
        src = solid(5, 5, Color.BLACK); src.setPixel(2, 2, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.stackBlur(src, 1); checked(result, 5, 5); assertEquals(Color.rgb(63, 63, 63), result.getPixel(2, 2)); assertEquals(Color.rgb(31, 31, 31), result.getPixel(1, 2)); assertEquals(Color.BLACK, result.getPixel(0, 0)); assertFalse(src.isRecycled()); assertNotSame(src, result); assertEquals(Color.WHITE, src.getPixel(2, 2)); assertEquals(Color.BLACK, src.getPixel(1, 2));
    }

    @Test public void stackBlur_38de7f5d() throws Exception {
        src = solid(5, 5, Color.BLACK); src.setPixel(2, 2, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.stackBlur(src, 1, true); checked(result, 5, 5); assertEquals(Color.rgb(63, 63, 63), result.getPixel(2, 2)); assertEquals(Color.rgb(31, 31, 31), result.getPixel(1, 2)); assertEquals(Color.BLACK, result.getPixel(0, 0)); assertFalse(src.isRecycled()); assertSame(src, result); assertEquals(Color.rgb(63, 63, 63), src.getPixel(2, 2));
    }

    @Test public void toAlpha_46900455() throws Exception {
        src.setPixel(0, 0, Color.argb(128, 255, 0, 0));
        Bitmap result = ImageUtils.INSTANCE.toAlpha(src); checked(result, 8, 4); assertEquals(Bitmap.Config.ALPHA_8, result.getConfig()); assertEquals(128, Color.alpha(result.getPixel(0, 0))); assertEquals(false, src.isRecycled());
    }

    @Test public void toAlpha_af69f9d7() throws Exception {
        src.setPixel(0, 0, Color.argb(128, 255, 0, 0));
        Bitmap result = ImageUtils.INSTANCE.toAlpha(src, true); checked(result, 8, 4); assertEquals(Bitmap.Config.ALPHA_8, result.getConfig()); assertEquals(128, Color.alpha(result.getPixel(0, 0))); assertEquals(true, src.isRecycled());
    }

    @Test public void toGray_ecb49b61() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.toGray(src); checked(result, 8, 4); int pixel = result.getPixel(0, 0); assertEquals(54, Color.red(pixel), 1); assertEquals(Color.red(pixel), Color.green(pixel)); assertEquals(Color.red(pixel), Color.blue(pixel)); assertEquals(false, src.isRecycled());
    }

    @Test public void toGray_376d6842() throws Exception {
        
        Bitmap result = ImageUtils.INSTANCE.toGray(src, true); checked(result, 8, 4); int pixel = result.getPixel(0, 0); assertEquals(54, Color.red(pixel), 1); assertEquals(Color.red(pixel), Color.green(pixel)); assertEquals(Color.red(pixel), Color.blue(pixel)); assertEquals(true, src.isRecycled());
    }

    @Test public void toRound_155998b8() throws Exception {
        src = solid(16, 16, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.toRound(src); mask(result); assertEquals(false, src.isRecycled());
    }

    @Test public void toRound_34c169bd() throws Exception {
        src = solid(32, 32, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.toRound(src, 4); transparentDefaultCircleBorder(result); assertNotSame(src, result); assertEquals(false, src.isRecycled()); assertEquals(Color.WHITE, src.getPixel(16, 1));
    }

    @Test public void toRound_2bcb47d0() throws Exception {
        src = solid(32, 32, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.toRound(src, 4, Color.GREEN); coloredFourPixelBorder(result); assertNotSame(src, result); assertEquals(false, src.isRecycled()); assertEquals(Color.WHITE, src.getPixel(16, 1));
    }

    @Test public void toRound_e0fda9e1() throws Exception {
        src = solid(32, 32, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.toRound(src, 4, Color.GREEN, true); coloredFourPixelBorder(result); assertNotSame(src, result); assertEquals(true, src.isRecycled());
    }

    @Test public void toRound_d9fbb589() throws Exception {
        src = solid(16, 16, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.toRound(src, true); mask(result); assertEquals(true, src.isRecycled());
    }

    @Test public void toRoundCorner_0e837a84() throws Exception {
        src = solid(16, 16, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.toRoundCorner(src, 6f); mask(result); assertEquals(false, src.isRecycled());
    }

    @Test public void toRoundCorner_0d29b9a6() throws Exception {
        src = solid(32, 32, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.toRoundCorner(src, 12f, 4f); transparentDefaultCornerBorder(result); assertNotSame(src, result); assertEquals(false, src.isRecycled()); assertEquals(Color.WHITE, src.getPixel(16, 1));
    }

    @Test public void toRoundCorner_74e8efdf() throws Exception {
        src = solid(32, 32, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.toRoundCorner(src, 12f, 4f, Color.GREEN); coloredFourPixelBorder(result); assertNotSame(src, result); assertEquals(false, src.isRecycled()); assertEquals(Color.WHITE, src.getPixel(16, 1));
    }

    @Test public void toRoundCorner_d02a0ea0() throws Exception {
        src = solid(32, 32, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.toRoundCorner(src, 12f, 4f, Color.GREEN, true); coloredFourPixelBorder(result); assertNotSame(src, result); assertEquals(true, src.isRecycled());
    }

    @Test public void toRoundCorner_989d26df() throws Exception {
        src = solid(16, 16, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.toRoundCorner(src, 6f, true); mask(result); assertEquals(true, src.isRecycled());
    }

    @Test public void toRoundCorner_4494b829() throws Exception {
        src = solid(32, 32, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.toRoundCorner(src, new float[]{2f,2f,12f,12f,8f,8f,0f,0f}, 4f, Color.GREEN); coloredFourPixelBorder(result); asymmetricCornerRadii(result); assertNotSame(src, result); assertEquals(false, src.isRecycled()); assertEquals(Color.WHITE, src.getPixel(16, 1));
    }

    @Test public void toRoundCorner_6cf1af59() throws Exception {
        src = solid(32, 32, Color.WHITE);
        Bitmap result = ImageUtils.INSTANCE.toRoundCorner(src, new float[]{2f,2f,12f,12f,8f,8f,0f,0f}, 4f, Color.GREEN, true); coloredFourPixelBorder(result); asymmetricCornerRadii(result); assertNotSame(src, result); assertEquals(true, src.isRecycled());
    }

    @Test public void nullAndEmptyConversionsKeepTheirDocumentedAbsence() {
        assertNull(ImageUtils.INSTANCE.bitmap2Bytes(null));
        assertNull(ImageUtils.INSTANCE.bytes2Bitmap(new byte[0]));
        assertNull(ImageUtils.INSTANCE.drawable2Bitmap(null));
        assertNull(ImageUtils.INSTANCE.getBitmap((File) null));
        assertNull(ImageUtils.INSTANCE.getBitmap((String) null));
        assertArrayEquals(new int[]{0, 0}, ImageUtils.INSTANCE.getSize((File) null));
        assertFalse(ImageUtils.INSTANCE.isImage((File) null));
        assertNull(ImageUtils.INSTANCE.getImageType((File) null));
    }

    @Test public void invalidGeometryAndQualityFailWithoutRecyclingTheSource() {
        assertThrows(IllegalArgumentException.class, () -> ImageUtils.INSTANCE.clip(src, 7, 0, 2, 2, true));
        assertFalse(src.isRecycled());
        assertThrows(IllegalArgumentException.class, () -> ImageUtils.INSTANCE.scale(src, 0, 2, true));
        assertFalse(src.isRecycled());
        assertThrows(IllegalArgumentException.class, () -> ImageUtils.INSTANCE.compressByQuality(src, 101, true));
        assertFalse(src.isRecycled());
        assertArrayEquals(new byte[0], ImageUtils.INSTANCE.compressByQuality(src, 0L, true));
        assertFalse(src.isRecycled());
    }

    @Test public void identityTransformsRespectMutableAndImmutableSourceOwnership() {
        assertSame(src, ImageUtils.INSTANCE.rotate(src, 0, 0f, 0f, true));
        assertFalse(src.isRecycled());
        Bitmap mutableResult = checked(ImageUtils.INSTANCE.scale(src, 8, 4, true), 8, 4);
        assertNotSame(src, mutableResult);
        quadrants(mutableResult, 8, 4);
        assertTrue(src.isRecycled());
        src = keep(BitmapFactory.decodeByteArray(bytes, 0, bytes.length));
        assertFalse(src.isMutable());
        Bitmap immutableResult = keep(ImageUtils.INSTANCE.scale(src, 8, 4, true));
        assertSame(src, immutableResult);
        quadrants(immutableResult, 8, 4);
        assertFalse(src.isRecycled());
    }

    @Test public void blurSpreadsAnImpulseWithKnownKernelWeights() {
        src = solid(5, 5, Color.BLACK);
        src.setPixel(2, 2, Color.WHITE);
        Bitmap result = checked(ImageUtils.INSTANCE.stackBlur(src, 1, false), 5, 5);
        assertEquals(Color.rgb(63, 63, 63), result.getPixel(2, 2));
        assertEquals(Color.rgb(31, 31, 31), result.getPixel(1, 2));
        assertEquals(Color.BLACK, result.getPixel(0, 0));
        assertEquals(Color.WHITE, src.getPixel(2, 2));
    }

    @Test public void sampledForwardOnlyStreamKeepsTheNormalDecodeExpectation() throws Exception {
        try (InputStream input = new FilterInputStream(new ByteArrayInputStream(bytes)) {
            @Override public boolean markSupported() { return false; }
            @Override public void reset() throws IOException { throw new IOException("不可复位的受控输入流"); }
        }) {
            quadrants(ImageUtils.INSTANCE.getBitmap(input, 4, 2), 4, 2);
        }
    }

    @Test public void missingPathsAndInvalidImageBytesKeepFailureResults() throws Exception {
        File missing = new File(root.getRoot(), "missing.png");
        assertNull(ImageUtils.INSTANCE.getBitmap(missing));
        assertFalse(ImageUtils.INSTANCE.isImage(missing));
        assertEquals(-1, ImageUtils.INSTANCE.getRotateDegree(missing.getPath()));
        // 文件打开失败会在进入原生解码前返回，选项的尺寸仍是初始零值。
        assertArrayEquals(new int[]{0, 0}, ImageUtils.INSTANCE.getSize(missing));
        File corrupt = root.newFile("not-image.bin");
        Files.write(corrupt.toPath(), new byte[]{1, 2, 3});
        assertArrayEquals(new int[]{-1, -1}, ImageUtils.INSTANCE.getSize(corrupt));
        assertNull(ImageUtils.INSTANCE.bytes2Bitmap(new byte[]{1, 2, 3}));
        assertFalse(ImageUtils.INSTANCE.save(src, (File) null, Bitmap.CompressFormat.PNG, 100, true));
        assertFalse(src.isRecycled());
    }

    @Test public void enumJPGHasExactExtension() { assertEquals("jpg", ImageType.TYPE_JPG.getValue()); }
    @Test public void enumPNGHasExactExtension() { assertEquals("png", ImageType.TYPE_PNG.getValue()); }
    @Test public void enumGIFHasExactExtension() { assertEquals("gif", ImageType.TYPE_GIF.getValue()); }
    @Test public void enumTIFFHasExactExtension() { assertEquals("tiff", ImageType.TYPE_TIFF.getValue()); }
    @Test public void enumBMPHasExactExtension() { assertEquals("bmp", ImageType.TYPE_BMP.getValue()); }
    @Test public void enumWEBPHasExactExtension() { assertEquals("webp", ImageType.TYPE_WEBP.getValue()); }
    @Test public void enumICOHasExactExtension() { assertEquals("ico", ImageType.TYPE_ICO.getValue()); }
    @Test public void enumUNKNOWNHasExactExtension() { assertEquals("unknown", ImageType.TYPE_UNKNOWN.getValue()); }
}
