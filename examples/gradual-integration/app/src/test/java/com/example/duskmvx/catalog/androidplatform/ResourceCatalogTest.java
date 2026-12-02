package com.example.duskmvx.catalog.androidplatform;

import android.app.Application;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import com.example.duskmvx.gradual.R;
import com.lzq.dawn.DawnBridge;
import com.lzq.dawn.util.resource.ResourceUtils;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnsupportedCharsetException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/** 资源来自实际打包文件，逐行读取保留正常期望以暴露继承的文件尾缺陷。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ResourceCatalogTest {
    @Rule public TemporaryFolder root = new TemporaryFolder();
    private static final String TEXT = "第一行\nsecond\n";
    private static final String ASSET = "catalog/android-platform/two-lines.txt";

    @Before public void initializePublicBridge() { DawnBridge.INSTANCE.init(RuntimeEnvironment.getApplication(), false); }
    @Test public void copyFileFromAssets_6135d6d4() throws Exception {
        File target = new File(root.getRoot(), "assets-copy");
        assertTrue(ResourceUtils.INSTANCE.copyFileFromAssets("catalog/android-platform", target.getPath()));
        assertArrayEquals(TEXT.getBytes(StandardCharsets.UTF_8), Files.readAllBytes(new File(target, "two-lines.txt").toPath()));
        assertArrayEquals(TEXT.getBytes(StandardCharsets.UTF_16LE), Files.readAllBytes(new File(target, "two-lines-utf16le.txt").toPath()));
        byte[] expected;
        try (InputStream input = RuntimeEnvironment.getApplication().getAssets().open("catalog/android-platform/quadrants.png")) { expected = input.readAllBytes(); }
        assertArrayEquals(expected, Files.readAllBytes(new File(target, "quadrants.png").toPath()));
        assertFalse(ResourceUtils.INSTANCE.copyFileFromAssets("catalog/android-platform/missing", new File(root.getRoot(), "missing").getPath()));
    }

    @Test public void copyFileFromRaw_cc686712() throws Exception {
        File target = new File(root.getRoot(), "raw-copy.txt"); assertTrue(ResourceUtils.INSTANCE.copyFileFromRaw(R.raw.catalog_android_platform_lines, target.getPath())); assertArrayEquals(TEXT.getBytes(StandardCharsets.UTF_8), Files.readAllBytes(target.toPath()));
    }

    @Test public void getAnimIdByName_76e909d2() throws Exception {
        int result = ResourceUtils.INSTANCE.getAnimIdByName("catalog_android_platform_anim"); assertEquals(R.anim.catalog_android_platform_anim, result); assertEquals(0, ResourceUtils.INSTANCE.getAnimIdByName("catalog_android_platform_missing"));
    }

    @Test public void getColorIdByName_a64d3745() throws Exception {
        int result = ResourceUtils.INSTANCE.getColorIdByName("catalog_android_platform_color"); assertEquals(R.color.catalog_android_platform_color, result); assertEquals(0, ResourceUtils.INSTANCE.getColorIdByName("catalog_android_platform_missing"));
    }

    @Test public void getDimenIdByName_1387c0a4() throws Exception {
        int result = ResourceUtils.INSTANCE.getDimenIdByName("catalog_android_platform_dimen"); assertEquals(R.dimen.catalog_android_platform_dimen, result); assertEquals(0, ResourceUtils.INSTANCE.getDimenIdByName("catalog_android_platform_missing"));
    }

    @Test public void getDrawable_7c32fd96() throws Exception {
        Bitmap bitmap = ((BitmapDrawable) ResourceUtils.INSTANCE.getDrawable(R.drawable.catalog_android_platform_quadrants)).getBitmap();
        try {
            assertEquals(8, bitmap.getWidth()); assertEquals(4, bitmap.getHeight());
            assertEquals(Color.RED, bitmap.getPixel(0, 0));
            assertEquals(Color.YELLOW, bitmap.getPixel(7, 3));
        } finally { bitmap.recycle(); }
    }

    @Test public void getDrawableIdByName_7863ec8c() throws Exception {
        int result = ResourceUtils.INSTANCE.getDrawableIdByName("catalog_android_platform_quadrants"); assertEquals(R.drawable.catalog_android_platform_quadrants, result); assertEquals(0, ResourceUtils.INSTANCE.getDrawableIdByName("catalog_android_platform_missing"));
    }

    @Test public void getIdByName_d7817505() throws Exception {
        int result = ResourceUtils.INSTANCE.getIdByName("catalog_android_platform_view"); assertEquals(R.id.catalog_android_platform_view, result); assertEquals(0, ResourceUtils.INSTANCE.getIdByName("catalog_android_platform_missing"));
    }

    @Test public void getLayoutIdByName_c0211400() throws Exception {
        int result = ResourceUtils.INSTANCE.getLayoutIdByName("catalog_android_platform_layout"); assertEquals(R.layout.catalog_android_platform_layout, result); assertEquals(0, ResourceUtils.INSTANCE.getLayoutIdByName("catalog_android_platform_missing"));
    }

    @Test public void getMenuIdByName_d315cef2() throws Exception {
        int result = ResourceUtils.INSTANCE.getMenuIdByName("catalog_android_platform_menu"); assertEquals(R.menu.catalog_android_platform_menu, result); assertEquals(0, ResourceUtils.INSTANCE.getMenuIdByName("catalog_android_platform_missing"));
    }

    @Test public void getMipmapIdByName_ef26d30e() throws Exception {
        int result = ResourceUtils.INSTANCE.getMipmapIdByName("catalog_android_platform_quadrants"); assertEquals(R.mipmap.catalog_android_platform_quadrants, result); assertEquals(0, ResourceUtils.INSTANCE.getMipmapIdByName("catalog_android_platform_missing"));
    }

    @Test public void getStringIdByName_59aaa028() throws Exception {
        int result = ResourceUtils.INSTANCE.getStringIdByName("catalog_android_platform_text"); assertEquals(R.string.catalog_android_platform_text, result); assertEquals(0, ResourceUtils.INSTANCE.getStringIdByName("catalog_android_platform_missing"));
    }

    @Test public void getStyleIdByName_cc38fb72() throws Exception {
        int result = ResourceUtils.INSTANCE.getStyleIdByName("catalog_android_platform_style"); assertEquals(R.style.catalog_android_platform_style, result); assertEquals(0, ResourceUtils.INSTANCE.getStyleIdByName("catalog_android_platform_missing"));
    }

    @Test public void readAssets2List_7b603c54() throws Exception {
        java.util.List<String> result = ResourceUtils.INSTANCE.readAssets2List(ASSET); assertEquals(Arrays.asList("第一行", "second"), result);
    }

    @Test public void readAssets2List_13a8bfc5() throws Exception {
        java.util.List<String> result = ResourceUtils.INSTANCE.readAssets2List(ASSET, "UTF-8"); assertEquals(Arrays.asList("第一行", "second"), result);
    }

    @Test public void readAssets2String_2964d1c0() throws Exception {
        String result = ResourceUtils.INSTANCE.readAssets2String(ASSET); assertEquals(TEXT, result);
    }

    @Test public void readAssets2String_f8bf3df9() throws Exception {
        String result = ResourceUtils.INSTANCE.readAssets2String(ASSET, "UTF-8"); assertEquals(TEXT, result); assertEquals(TEXT, ResourceUtils.INSTANCE.readAssets2String("catalog/android-platform/two-lines-utf16le.txt", "UTF-16LE"));
    }

    @Test public void readRaw2List_35618da1() throws Exception {
        java.util.List<String> result = ResourceUtils.INSTANCE.readRaw2List(R.raw.catalog_android_platform_lines); assertEquals(Arrays.asList("第一行", "second"), result);
    }

    @Test public void readRaw2List_b3465f85() throws Exception {
        java.util.List<String> result = ResourceUtils.INSTANCE.readRaw2List(R.raw.catalog_android_platform_lines, "UTF-8"); assertEquals(Arrays.asList("第一行", "second"), result);
    }

    @Test public void readRaw2String_9ca50fb1() throws Exception {
        String result = ResourceUtils.INSTANCE.readRaw2String(R.raw.catalog_android_platform_lines); assertEquals(TEXT, result);
    }

    @Test public void readRaw2String_582f576c() throws Exception {
        String result = ResourceUtils.INSTANCE.readRaw2String(R.raw.catalog_android_platform_lines, "UTF-8"); assertEquals(TEXT, result);
    }

    @Test public void missingAssetsReturnEmptyValuesAndMissingRawResourcesThrow() {
        assertEquals("", ResourceUtils.INSTANCE.readAssets2String("catalog/android-platform/missing", "UTF-8"));
        assertEquals(Collections.emptyList(), ResourceUtils.INSTANCE.readAssets2List("catalog/android-platform/missing", "UTF-8"));
        assertThrows(Resources.NotFoundException.class, () -> ResourceUtils.INSTANCE.readRaw2String(0, "UTF-8"));
        assertThrows(Resources.NotFoundException.class, () -> ResourceUtils.INSTANCE.copyFileFromRaw(0, new File(root.getRoot(), "missing.txt").getPath()));
        assertThrows(Resources.NotFoundException.class, () -> ResourceUtils.INSTANCE.getDrawable(0));
    }

    @Test public void unsupportedCharsetKeepsItsExplicitFailureBoundary() {
        assertThrows(UnsupportedCharsetException.class, () -> ResourceUtils.INSTANCE.readAssets2String(ASSET, "catalog-unsupported-charset"));
        assertThrows(UnsupportedCharsetException.class, () -> ResourceUtils.INSTANCE.readRaw2String(R.raw.catalog_android_platform_lines, "catalog-unsupported-charset"));
    }
}
