package com.example.duskmvx.catalog.appremaining;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Environment;
import com.lzq.dawn.util.app.CleanUtils;
import java.io.File;
import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowActivityManager;
import org.robolectric.shadows.ShadowEnvironment;

import static org.junit.Assert.*;

/** 清理范围限定为本用例应用拥有的目录树。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = OwnedAppFixture.RecordingApplication.class)
public final class CleanRemainingContractsTest extends OwnedAppFixture {
    @Test public void customDirectoryCleanupKeepsTheDirectoryAndUnrelatedSentinel() throws Exception {
        File directory = new File(app.ownedRoot(), "custom");
        File target = seed(directory, "target.txt", "custom-target");
        File keep = seed(app.getFilesDir(), "keep.txt", "fixed-unrelated");

        assertTrue(CleanUtils.INSTANCE.cleanCustomDir(directory.getAbsolutePath()));

        assertFalse(target.exists());
        assertTrue(directory.isDirectory());
        assertEquals("fixed-unrelated", read(keep));
        assertFalse(CleanUtils.INSTANCE.cleanCustomDir(null));
        assertFalse(CleanUtils.INSTANCE.cleanCustomDir(" "));
    }

    @Test public void internalCacheCleanupOnlyRemovesOwnedCacheChildren() throws Exception {
        File directory = app.getCacheDir();
        File target = seed(directory, "target.txt", "cache-target");
        File keep = seed(app.getFilesDir(), "keep.txt", "fixed-files-sentinel");

        assertTrue(CleanUtils.INSTANCE.cleanInternalCache());

        assertFalse(target.exists());
        assertTrue(directory.isDirectory());
        assertEquals("fixed-files-sentinel", read(keep));
    }

    @Test public void internalFilesCleanupOnlyRemovesOwnedFilesChildren() throws Exception {
        File directory = app.getFilesDir();
        File target = seed(directory, "target.txt", "files-target");
        File keep = seed(app.getCacheDir(), "keep.txt", "fixed-cache-sentinel");

        assertTrue(CleanUtils.INSTANCE.cleanInternalFiles());

        assertFalse(target.exists());
        assertTrue(directory.isDirectory());
        assertEquals("fixed-cache-sentinel", read(keep));
    }

    @Test public void internalDatabasesCleanupKeepsAnUnrelatedDirectory() throws Exception {
        File directory = new File(app.getFilesDir().getParentFile(), "databases");
        File target = seed(directory, "owned.db", "fixed-database-bytes");
        File keep = seed(app.getCacheDir(), "keep.txt", "fixed-cache-sentinel");

        assertTrue(CleanUtils.INSTANCE.cleanInternalDbs());

        assertFalse(target.exists());
        assertTrue(directory.isDirectory());
        assertEquals("fixed-cache-sentinel", read(keep));
    }

    @Test public void namedDatabaseCleanupRecordsOnlyTheRequestedNameAndDeletesItsFile() throws Exception {
        File target = seed(app.getDatabasePath("owned.db").getParentFile(), "owned.db", "owned-db");
        File keep = seed(target.getParentFile(), "keep.db", "fixed-other-db");

        assertTrue(CleanUtils.INSTANCE.cleanInternalDbByName("owned.db"));

        assertEquals(Collections.singletonList("owned.db"), app.deletedDatabases);
        assertFalse(target.exists());
        assertEquals("fixed-other-db", read(keep));
    }

    @Test public void internalPreferencesCleanupKeepsAnUnrelatedDirectory() throws Exception {
        File directory = new File(app.getFilesDir().getParentFile(), "shared_prefs");
        File target = seed(directory, "owned.xml", "<map><string name=\"key\">value</string></map>");
        File keep = seed(app.getCacheDir(), "keep.txt", "fixed-cache-sentinel");

        assertTrue(CleanUtils.INSTANCE.cleanInternalSp());

        assertFalse(target.exists());
        assertTrue(directory.isDirectory());
        assertEquals("fixed-cache-sentinel", read(keep));
    }

    @Test public void externalCacheCleanupRequiresMountedStorageAndKeepsTheFilesSentinel() throws Exception {
        File directory = app.getExternalCacheDir();
        File target = seed(directory, "target.txt", "external-target");
        File keep = seed(app.getFilesDir(), "keep.txt", "fixed-files-sentinel");
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED);

        assertTrue(CleanUtils.INSTANCE.cleanExternalCache());

        assertFalse(target.exists());
        assertTrue(directory.isDirectory());
        assertEquals("fixed-files-sentinel", read(keep));
        File blocked = seed(directory, "blocked.txt", "unmounted-preserved");
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED);
        assertFalse(CleanUtils.INSTANCE.cleanExternalCache());
        assertEquals("unmounted-preserved", read(blocked));
    }

    @Test public void applicationUserDataCleanupOnlyRecordsThePlatformRequest() throws Exception {
        ActivityManager manager = (ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
        ShadowActivityManager platform = Shadows.shadowOf(manager);
        File sentinel = seed(app.getFilesDir(), "must-stay.txt", "platform-request-only");
        assertFalse(platform.isApplicationUserDataCleared());

        CleanUtils.INSTANCE.cleanAppUserData();

        assertTrue(platform.isApplicationUserDataCleared());
        assertEquals("platform-request-only", read(sentinel));
    }
}
