package com.example.duskmvx.catalog.androidplatform;

import android.app.Application;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.lzq.dawn.DawnBridge;
import com.lzq.dawn.util.image.ImageUtils;
import java.io.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** 仅经主代理显式参数运行；按新增标识、包归属、唯一像素逐条认领并删除自己的记录。 */
@RunWith(AndroidJUnit4.class)
public class AlbumControlledDeviceTest {
    private interface AlbumCall { File run(Bitmap bitmap, String directory); }

    @Before public void requireExplicitControlledRun() {
        Assume.assumeTrue("相册副作用必须由主代理显式安排",
            "true".equals(InstrumentationRegistry.getArguments().getString("catalogAndroidPlatformAlbum")));
        Assume.assumeTrue("本类为媒体库分支，旧版存储分支仍待专用设备", Build.VERSION.SDK_INT >= 29);
        Assume.assumeTrue("需要已挂载的受控外部媒体卷",
            Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState()));
    }

    @Test public void albumFormatDefaultQuality() throws Exception {
        controlled(false, false, (bitmap, directory) -> ImageUtils.INSTANCE.save2Album(bitmap, Bitmap.CompressFormat.PNG));
    }

    @Test public void albumFormatExplicitQuality() throws Exception {
        controlled(false, false, (bitmap, directory) -> ImageUtils.INSTANCE.save2Album(bitmap, Bitmap.CompressFormat.PNG, 81));
    }

    @Test public void albumFormatRecycle() throws Exception {
        controlled(false, true, (bitmap, directory) -> ImageUtils.INSTANCE.save2Album(bitmap, Bitmap.CompressFormat.PNG, true));
    }

    @Test public void albumFormatQualityRecycle() throws Exception {
        controlled(false, true, (bitmap, directory) -> ImageUtils.INSTANCE.save2Album(bitmap, Bitmap.CompressFormat.PNG, 81, true));
    }

    @Test public void albumDirectoryJavaDefaultQuality() throws Exception {
        controlled(true, false, (bitmap, directory) -> ImageUtils.INSTANCE.save2Album(bitmap, directory, Bitmap.CompressFormat.PNG));
    }

    @Test public void albumDirectoryJavaExplicitQuality() throws Exception {
        controlled(true, false, (bitmap, directory) -> ImageUtils.INSTANCE.save2Album(bitmap, directory, Bitmap.CompressFormat.PNG, 81));
    }

    @Test public void albumDirectoryRecycle() throws Exception {
        controlled(true, true, (bitmap, directory) -> ImageUtils.INSTANCE.save2Album(bitmap, directory, Bitmap.CompressFormat.PNG, true));
    }

    @Test public void albumDirectoryQualityRecycle() throws Exception {
        controlled(true, true, (bitmap, directory) -> ImageUtils.INSTANCE.save2Album(bitmap, directory, Bitmap.CompressFormat.PNG, 81, true));
    }

    private void controlled(boolean explicitDirectory, boolean recycle, AlbumCall call) throws Exception {
        Application app = ApplicationProvider.getApplicationContext();
        DawnBridge.INSTANCE.init(app, false);
        ContentResolver resolver = app.getContentResolver();
        String token = UUID.randomUUID().toString().replace("-", "");
        String directory = explicitDirectory ? "catalog_android_platform_" + token : app.getPackageName();
        String relative = Environment.DIRECTORY_DCIM + "/" + directory + "/";
        int marker = Color.rgb(Integer.parseInt(token.substring(0, 2), 16),
            Integer.parseInt(token.substring(2, 4), 16), Integer.parseInt(token.substring(4, 6), 16));
        Set<Long> before = ids(resolver, relative);
        Bitmap bitmap = Bitmap.createBitmap(13, 7, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(marker);
        Set<Uri> owned = new LinkedHashSet<>();
        long start = System.currentTimeMillis();
        Throwable pending = null;
        try {
            File result = call.run(bitmap, directory);
            long end = System.currentTimeMillis();
            owned.addAll(findOwned(resolver, relative, before, start, end, marker, app.getPackageName()));
            assertEquals("每次调用只能新增一个本组图像记录", 1, owned.size());
            assertNotNull("成功保存应返回对应文件", result);
            Uri uri = owned.iterator().next();
            try (Cursor cursor = resolver.query(uri, new String[]{MediaStore.Images.Media.DATA, MediaStore.Images.Media.IS_PENDING}, null, null, null)) {
                assertNotNull(cursor); assertTrue(cursor.moveToFirst());
                assertEquals(new File(cursor.getString(0)).getCanonicalPath(), result.getCanonicalPath());
                assertEquals(0, cursor.getInt(1));
            }
            assertEquals("回收参数必须兑现，公开版本的媒体库分支若忽略则保留失败", recycle, bitmap.isRecycled());
        } catch (Throwable problem) {
            pending = problem;
            throw problem;
        } finally {
            try {
                owned.addAll(findOwned(resolver, relative, before, start, System.currentTimeMillis(), marker, app.getPackageName()));
                for (Uri uri : owned) {
                    assertEquals("只删除已按唯一像素和包名认领的单条记录", 1, resolver.delete(uri, null, null));
                    try (Cursor cursor = resolver.query(uri, new String[]{MediaStore.Images.Media._ID}, null, null, null)) {
                        assertTrue(cursor == null || cursor.getCount() == 0);
                    }
                }
            } catch (Throwable cleanup) {
                if (pending != null) pending.addSuppressed(cleanup); else throw cleanup;
            } finally {
                if (!bitmap.isRecycled()) bitmap.recycle();
            }
        }
    }

    private Set<Long> ids(ContentResolver resolver, String relative) {
        Set<Long> result = new HashSet<>();
        try (Cursor cursor = resolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.Images.Media._ID}, MediaStore.Images.Media.RELATIVE_PATH + "=?",
                new String[]{relative}, null)) {
            assertNotNull(cursor);
            while (cursor.moveToNext()) result.add(cursor.getLong(0));
        }
        return result;
    }

    private Set<Uri> findOwned(ContentResolver resolver, String relative, Set<Long> before,
            long start, long end, int marker, String packageName) throws Exception {
        Set<Uri> result = new LinkedHashSet<>();
        try (Cursor cursor = resolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.OWNER_PACKAGE_NAME},
                MediaStore.Images.Media.RELATIVE_PATH + "=?", new String[]{relative}, null)) {
            assertNotNull(cursor);
            while (cursor.moveToNext()) {
                long id = cursor.getLong(0);
                if (before.contains(id) || !packageName.equals(cursor.getString(2))) continue;
                String name = cursor.getString(1);
                if (!name.matches("[0-9]+_(81|100)\\.PNG")) continue;
                long timestamp = Long.parseLong(name.substring(0, name.indexOf('_')));
                if (timestamp < start || timestamp > end) continue;
                Uri uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id);
                Bitmap decoded;
                try (InputStream input = resolver.openInputStream(uri)) { decoded = BitmapFactory.decodeStream(input); }
                if (decoded == null) continue;
                try {
                    if (decoded.getWidth() == 13 && decoded.getHeight() == 7
                            && decoded.getPixel(0, 0) == marker && decoded.getPixel(12, 6) == marker) result.add(uri);
                } finally { decoded.recycle(); }
            }
        }
        return result;
    }
}
