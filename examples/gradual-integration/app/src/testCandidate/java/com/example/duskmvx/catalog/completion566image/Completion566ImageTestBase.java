package com.example.duskmvx.catalog.completion566image;

import android.graphics.Bitmap;
import android.graphics.Color;
import com.lzq.dawn.DawnBridge;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import org.robolectric.RuntimeEnvironment;

/**
 * @projectName DuskMVX
 * @author DuskMVX
 * @date 2026-12-01 21:51:07
 * @version 1.0.0
 * @description 本包测试共用的位图夹具，只创建、编码、测量与回收位图，不做被测 API 断言。
 */
abstract class Completion566ImageTestBase {
    @Rule public TemporaryFolder root = new TemporaryFolder();

    private final List<Bitmap> owned = new ArrayList<>();

    @Before public void initializeDawnBridge() {
        DawnBridge.INSTANCE.init(RuntimeEnvironment.getApplication(), false);
    }

    /** 统一回收本测试登记的位图；同一实例被重复登记时由 isRecycled 判断安全跳过。 */
    @After public void recycleOwnedBitmaps() {
        for (Bitmap bitmap : owned) if (!bitmap.isRecycled()) bitmap.recycle();
    }

    /** 登记由本测试拥有的位图，测试结束后统一回收。 */
    protected Bitmap keep(Bitmap bitmap) {
        if (bitmap != null) owned.add(bitmap);
        return bitmap;
    }

    /** 生成指定尺寸与颜色的可变位图。 */
    protected Bitmap solid(int width, int height, int color) {
        Bitmap bitmap = keep(Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888));
        bitmap.eraseColor(color);
        return bitmap;
    }

    /** 生成 8x4 四象限位图：左上红、右上绿、左下蓝、右下黄。 */
    protected Bitmap quadrants() {
        Bitmap bitmap = solid(8, 4, Color.RED);
        for (int y = 0; y < 4; y++) for (int x = 4; x < 8; x++) bitmap.setPixel(x, y, Color.GREEN);
        for (int y = 2; y < 4; y++) for (int x = 0; x < 4; x++) bitmap.setPixel(x, y, Color.BLUE);
        for (int y = 2; y < 4; y++) for (int x = 4; x < 8; x++) bitmap.setPixel(x, y, Color.YELLOW);
        return bitmap;
    }

    /** 左半纯红、右半渐变的非恒色源图；左半用于稳定的解码颜色断言。 */
    protected Bitmap patternedJpegSource() {
        Bitmap bitmap = keep(Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888));
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            bitmap.setPixel(x, y, x < 8 ? Color.RED
                : Color.rgb((x * 16) & 255, (y * 16) & 255, ((x + y) * 8) & 255));
        }
        return bitmap;
    }

    /** 用平台 Bitmap.compress 生成独立参考 JPEG 字节，不经过任何 ImageUtils 重载。 */
    protected byte[] jpegReference(Bitmap bitmap, int quality) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output);
        return output.toByteArray();
    }

    /** 将位图编码为 PNG 字节。 */
    protected byte[] png(Bitmap bitmap) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output);
        return output.toByteArray();
    }

    /** 统计左上 20x20 区域内绿色主导像素数量；只做测量供测试方法断言，不在这里断言。 */
    protected int greenDominantPixels(Bitmap bitmap) {
        int changed = 0;
        for (int y = 0; y < 20; y++) for (int x = 0; x < 20; x++) {
            int pixel = bitmap.getPixel(x, y);
            if (Color.green(pixel) > Color.red(pixel) + 20 && Color.green(pixel) > Color.blue(pixel) + 20) changed++;
        }
        return changed;
    }
}
