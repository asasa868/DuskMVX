package com.example.duskmvx.catalog.completion566image;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Environment;
import com.lzq.dawn.util.image.ImageUtils;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.After;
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
 * @description save2Album 八个精确重载在 API 28 旧版外部存储分支上的消费者草稿；API 29+ MediaStore 分支保留给 AlbumControlledDeviceTest 在受控设备上验证。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ImageAlbumCompletion566Test extends Completion566ImageTestBase {

    private final List<File> albumFiles = new ArrayList<>();

    @After public void deleteAlbumFiles() {
        for (File file : albumFiles) if (file != null && file.exists()) file.delete();
    }

    private File dcim() {
        return Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM);
    }

    @Test public void save2Album_formatDefaultsToPngQuality100InPackageDirectory() throws Exception {
        int color = Color.rgb(11, 22, 33);
        Bitmap src = solid(8, 4, color);

        File result = ImageUtils.INSTANCE.save2Album(src, Bitmap.CompressFormat.PNG);
        albumFiles.add(result);

        assertNotNull(result);
        assertTrue(result.isFile());
        File expectedParent = new File(dcim(), "com.example.duskmvx.gradual").getCanonicalFile();
        assertEquals(expectedParent, result.getParentFile().getCanonicalFile());
        assertTrue(result.getName().matches("[0-9]+_100\\.PNG"));
        Bitmap decoded = keep(BitmapFactory.decodeFile(result.getAbsolutePath()));
        assertNotNull(decoded);
        assertEquals(8, decoded.getWidth());
        assertEquals(4, decoded.getHeight());
        assertEquals(color, decoded.getPixel(0, 0));
        assertEquals(color, decoded.getPixel(7, 3));
        assertFalse(src.isRecycled());
    }

    @Test public void save2Album_formatWithQualityUsesExactQualitySuffix() throws Exception {
        int color = Color.rgb(44, 55, 66);
        Bitmap src = solid(8, 4, color);

        File result = ImageUtils.INSTANCE.save2Album(src, Bitmap.CompressFormat.PNG, 81);
        albumFiles.add(result);

        assertNotNull(result);
        assertTrue(result.isFile());
        File expectedParent = new File(dcim(), "com.example.duskmvx.gradual").getCanonicalFile();
        assertEquals(expectedParent, result.getParentFile().getCanonicalFile());
        assertTrue(result.getName().matches("[0-9]+_81\\.PNG"));
        Bitmap decoded = keep(BitmapFactory.decodeFile(result.getAbsolutePath()));
        assertNotNull(decoded);
        assertEquals(8, decoded.getWidth());
        assertEquals(4, decoded.getHeight());
        assertEquals(color, decoded.getPixel(0, 0));
        assertEquals(color, decoded.getPixel(7, 3));
        assertFalse(src.isRecycled());
    }

    @Test public void save2Album_formatWithRecycleRecyclesSourceAndUsesDefaultQuality() throws Exception {
        int color = Color.rgb(77, 88, 99);
        Bitmap src = solid(8, 4, color);

        File result = ImageUtils.INSTANCE.save2Album(src, Bitmap.CompressFormat.PNG, true);
        albumFiles.add(result);

        assertNotNull(result);
        assertTrue(result.isFile());
        File expectedParent = new File(dcim(), "com.example.duskmvx.gradual").getCanonicalFile();
        assertEquals(expectedParent, result.getParentFile().getCanonicalFile());
        assertTrue(result.getName().matches("[0-9]+_100\\.PNG"));
        Bitmap decoded = keep(BitmapFactory.decodeFile(result.getAbsolutePath()));
        assertNotNull(decoded);
        assertEquals(8, decoded.getWidth());
        assertEquals(4, decoded.getHeight());
        assertEquals(color, decoded.getPixel(0, 0));
        assertTrue(src.isRecycled());
    }

    @Test public void save2Album_formatWithQualityAndRecycleUsesExactQualitySuffix() throws Exception {
        int color = Color.rgb(101, 111, 121);
        Bitmap src = solid(8, 4, color);

        File result = ImageUtils.INSTANCE.save2Album(src, Bitmap.CompressFormat.PNG, 81, true);
        albumFiles.add(result);

        assertNotNull(result);
        assertTrue(result.isFile());
        File expectedParent = new File(dcim(), "com.example.duskmvx.gradual").getCanonicalFile();
        assertEquals(expectedParent, result.getParentFile().getCanonicalFile());
        assertTrue(result.getName().matches("[0-9]+_81\\.PNG"));
        Bitmap decoded = keep(BitmapFactory.decodeFile(result.getAbsolutePath()));
        assertNotNull(decoded);
        assertEquals(8, decoded.getWidth());
        assertEquals(4, decoded.getHeight());
        assertEquals(color, decoded.getPixel(0, 0));
        assertTrue(src.isRecycled());
    }

    @Test public void save2Album_directoryDefaultsToPngQuality100InExactDirectory() throws Exception {
        int color = Color.rgb(131, 141, 151);
        Bitmap src = solid(8, 4, color);
        String directory = "completion566image_" + UUID.randomUUID().toString().replace("-", "");

        File result = ImageUtils.INSTANCE.save2Album(src, directory, Bitmap.CompressFormat.PNG);
        albumFiles.add(result);

        assertNotNull(result);
        assertTrue(result.isFile());
        File expectedParent = new File(dcim(), directory).getCanonicalFile();
        assertEquals(expectedParent, result.getParentFile().getCanonicalFile());
        assertTrue(result.getName().matches("[0-9]+_100\\.PNG"));
        Bitmap decoded = keep(BitmapFactory.decodeFile(result.getAbsolutePath()));
        assertNotNull(decoded);
        assertEquals(8, decoded.getWidth());
        assertEquals(4, decoded.getHeight());
        assertEquals(color, decoded.getPixel(0, 0));
        assertEquals(color, decoded.getPixel(7, 3));
        assertFalse(src.isRecycled());
    }

    @Test public void save2Album_directoryWithQualityUsesExactDirectoryAndSuffix() throws Exception {
        int color = Color.rgb(161, 171, 181);
        Bitmap src = solid(8, 4, color);
        String directory = "completion566image_" + UUID.randomUUID().toString().replace("-", "");

        File result = ImageUtils.INSTANCE.save2Album(src, directory, Bitmap.CompressFormat.PNG, 81);
        albumFiles.add(result);

        assertNotNull(result);
        assertTrue(result.isFile());
        File expectedParent = new File(dcim(), directory).getCanonicalFile();
        assertEquals(expectedParent, result.getParentFile().getCanonicalFile());
        assertTrue(result.getName().matches("[0-9]+_81\\.PNG"));
        Bitmap decoded = keep(BitmapFactory.decodeFile(result.getAbsolutePath()));
        assertNotNull(decoded);
        assertEquals(8, decoded.getWidth());
        assertEquals(4, decoded.getHeight());
        assertEquals(color, decoded.getPixel(0, 0));
        assertFalse(src.isRecycled());
    }

    @Test public void save2Album_directoryWithRecycleRecyclesSourceAndUsesDefaultQuality() throws Exception {
        int color = Color.rgb(191, 201, 211);
        Bitmap src = solid(8, 4, color);
        String directory = "completion566image_" + UUID.randomUUID().toString().replace("-", "");

        File result = ImageUtils.INSTANCE.save2Album(src, directory, Bitmap.CompressFormat.PNG, true);
        albumFiles.add(result);

        assertNotNull(result);
        assertTrue(result.isFile());
        File expectedParent = new File(dcim(), directory).getCanonicalFile();
        assertEquals(expectedParent, result.getParentFile().getCanonicalFile());
        assertTrue(result.getName().matches("[0-9]+_100\\.PNG"));
        Bitmap decoded = keep(BitmapFactory.decodeFile(result.getAbsolutePath()));
        assertNotNull(decoded);
        assertEquals(8, decoded.getWidth());
        assertEquals(4, decoded.getHeight());
        assertEquals(color, decoded.getPixel(0, 0));
        assertTrue(src.isRecycled());
    }

    @Test public void save2Album_directoryWithQualityAndRecycleUsesExactDirectoryAndSuffix() throws Exception {
        int color = Color.rgb(221, 231, 241);
        Bitmap src = solid(8, 4, color);
        String directory = "completion566image_" + UUID.randomUUID().toString().replace("-", "");

        File result = ImageUtils.INSTANCE.save2Album(src, directory, Bitmap.CompressFormat.PNG, 81, true);
        albumFiles.add(result);

        assertNotNull(result);
        assertTrue(result.isFile());
        File expectedParent = new File(dcim(), directory).getCanonicalFile();
        assertEquals(expectedParent, result.getParentFile().getCanonicalFile());
        assertTrue(result.getName().matches("[0-9]+_81\\.PNG"));
        Bitmap decoded = keep(BitmapFactory.decodeFile(result.getAbsolutePath()));
        assertNotNull(decoded);
        assertEquals(8, decoded.getWidth());
        assertEquals(4, decoded.getHeight());
        assertEquals(color, decoded.getPixel(0, 0));
        assertTrue(src.isRecycled());
    }
}
