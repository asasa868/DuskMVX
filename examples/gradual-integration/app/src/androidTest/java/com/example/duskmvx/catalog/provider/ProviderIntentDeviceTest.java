package com.example.duskmvx.catalog.provider;

import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import com.lzq.dawn.util.components.intent.IntentUtils;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import androidx.test.ext.junit.runners.AndroidJUnit4;

/** 原正常提供者正例完整迁移，必须取得实际安卓设备结果。 */
@RunWith(AndroidJUnit4.class)
public class ProviderIntentDeviceTest extends ProviderDeviceFixture {
    @Test public void installFileUsesTheNormallyMergedProviderAndRejectsMissingInput() throws Exception {
        File supplied = ownedFile("update.apk", new byte[] {80, 75, 3, 4});
        // 正常接入契约：夹具不额外安装文件提供者别名。
        Intent actual = IntentUtils.getInstallAppIntent(supplied);
        assertNotNull(actual);
        assertEquals(Intent.ACTION_VIEW, actual.getAction());
        assertEquals(expectedProviderUri(supplied), actual.getData());
        assertEquals("application/vnd.android.package-archive", actual.getType());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION, actual.getFlags());
        assertNull(IntentUtils.getInstallAppIntent((File) null));
        assertNull(IntentUtils.getInstallAppIntent(new File(ownedRoot, "absent.apk")));
    }

    @Test public void installPathUsesTheNormallyMergedProviderAndRejectsMissingInput() throws Exception {
        File supplied = ownedFile("update.apk", new byte[] {80, 75, 3, 4});
        // 正常接入契约：夹具不额外安装文件提供者别名。
        Intent actual = IntentUtils.INSTANCE.getInstallAppIntent(supplied.getAbsolutePath());
        assertNotNull(actual);
        assertEquals(Intent.ACTION_VIEW, actual.getAction());
        assertEquals(expectedProviderUri(supplied), actual.getData());
        assertEquals("application/vnd.android.package-archive", actual.getType());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION, actual.getFlags());
        assertNull(IntentUtils.INSTANCE.getInstallAppIntent((String) null));
        assertNull(IntentUtils.INSTANCE.getInstallAppIntent(new File(ownedRoot, "absent.apk").getAbsolutePath()));
    }

    @Test public void shareImageFilePreservesPayloadReadGrantAndNewTask() throws Exception {
        File supplied = ownedFile("alpha.png", new byte[] {65});
        Intent chooser = IntentUtils.INSTANCE.getShareImageIntent(supplied);
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, chooser.getFlags());
        Intent share = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertNotNull(share);
        assertEquals(Intent.ACTION_SEND, share.getAction());
        assertEquals("image/*", share.getType());
        assertEquals("", share.getStringExtra(Intent.EXTRA_TEXT));
        assertEquals(expectedProviderUri(supplied), share.getParcelableExtra(Intent.EXTRA_STREAM));
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, share.getFlags());
        assertNull(share.getComponent());
    }

    @Test public void shareImagePathPreservesPayloadReadGrantAndNewTask() throws Exception {
        File supplied = ownedFile("alpha.png", new byte[] {65});
        Intent chooser = IntentUtils.INSTANCE.getShareImageIntent(supplied.getAbsolutePath());
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, chooser.getFlags());
        Intent share = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertNotNull(share);
        assertEquals(Intent.ACTION_SEND, share.getAction());
        assertEquals("image/*", share.getType());
        assertEquals("", share.getStringExtra(Intent.EXTRA_TEXT));
        assertEquals(expectedProviderUri(supplied), share.getParcelableExtra(Intent.EXTRA_STREAM));
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, share.getFlags());
        assertNull(share.getComponent());
    }

    @Test public void shareImagePathsPreservesPayloadReadGrantAndNewTask() throws Exception {
        File alpha = ownedFile("alpha.png", new byte[] {65});
        File beta = ownedFile("beta.png", new byte[] {66, 67});
        LinkedList<String> supplied = new LinkedList<>(Arrays.asList(alpha.getAbsolutePath(), null, new File(ownedRoot, "absent.png").getAbsolutePath(), beta.getAbsolutePath()));
        Intent chooser = IntentUtils.INSTANCE.getShareImageIntent(supplied);
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, chooser.getFlags());
        Intent share = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertNotNull(share);
        assertEquals(Intent.ACTION_SEND_MULTIPLE, share.getAction());
        assertEquals("image/*", share.getType());
        assertEquals("", share.getStringExtra(Intent.EXTRA_TEXT));
        assertEquals(Arrays.asList(expectedProviderUri(alpha), expectedProviderUri(beta)), share.<Uri>getParcelableArrayListExtra(Intent.EXTRA_STREAM));
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, share.getFlags());
        assertNull(share.getComponent());
    }

    @Test public void shareImageFilesPreservesPayloadReadGrantAndNewTask() throws Exception {
        File alpha = ownedFile("alpha.png", new byte[] {65});
        File beta = ownedFile("beta.png", new byte[] {66, 67});
        List<File> supplied = Arrays.asList(alpha, null, new File(ownedRoot, "absent.png"), beta);
        Intent chooser = IntentUtils.INSTANCE.getShareImageIntent(supplied);
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, chooser.getFlags());
        Intent share = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertNotNull(share);
        assertEquals(Intent.ACTION_SEND_MULTIPLE, share.getAction());
        assertEquals("image/*", share.getType());
        assertEquals("", share.getStringExtra(Intent.EXTRA_TEXT));
        assertEquals(Arrays.asList(expectedProviderUri(alpha), expectedProviderUri(beta)), share.<Uri>getParcelableArrayListExtra(Intent.EXTRA_STREAM));
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, share.getFlags());
        assertNull(share.getComponent());
    }

    @Test public void shareTextImageFilePreservesPayloadReadGrantAndNewTask() throws Exception {
        File supplied = ownedFile("alpha.png", new byte[] {65});
        Intent chooser = IntentUtils.INSTANCE.getShareTextImageIntent("fixed caption", supplied);
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, chooser.getFlags());
        Intent share = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertNotNull(share);
        assertEquals(Intent.ACTION_SEND, share.getAction());
        assertEquals("image/*", share.getType());
        assertEquals("fixed caption", share.getStringExtra(Intent.EXTRA_TEXT));
        assertEquals(expectedProviderUri(supplied), share.getParcelableExtra(Intent.EXTRA_STREAM));
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, share.getFlags());
        assertNull(share.getComponent());
    }

    @Test public void shareTextImagePathPreservesPayloadReadGrantAndNewTask() throws Exception {
        File supplied = ownedFile("alpha.png", new byte[] {65});
        Intent chooser = IntentUtils.INSTANCE.getShareTextImageIntent("fixed caption", supplied.getAbsolutePath());
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, chooser.getFlags());
        Intent share = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertNotNull(share);
        assertEquals(Intent.ACTION_SEND, share.getAction());
        assertEquals("image/*", share.getType());
        assertEquals("fixed caption", share.getStringExtra(Intent.EXTRA_TEXT));
        assertEquals(expectedProviderUri(supplied), share.getParcelableExtra(Intent.EXTRA_STREAM));
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, share.getFlags());
        assertNull(share.getComponent());
    }

    @Test public void shareTextImagePathsPreservesPayloadReadGrantAndNewTask() throws Exception {
        File alpha = ownedFile("alpha.png", new byte[] {65});
        File beta = ownedFile("beta.png", new byte[] {66, 67});
        LinkedList<String> supplied = new LinkedList<>(Arrays.asList(alpha.getAbsolutePath(), null, new File(ownedRoot, "absent.png").getAbsolutePath(), beta.getAbsolutePath()));
        Intent chooser = IntentUtils.INSTANCE.getShareTextImageIntent("fixed caption", supplied);
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, chooser.getFlags());
        Intent share = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertNotNull(share);
        assertEquals(Intent.ACTION_SEND_MULTIPLE, share.getAction());
        assertEquals("image/*", share.getType());
        assertEquals("fixed caption", share.getStringExtra(Intent.EXTRA_TEXT));
        assertEquals(Arrays.asList(expectedProviderUri(alpha), expectedProviderUri(beta)), share.<Uri>getParcelableArrayListExtra(Intent.EXTRA_STREAM));
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, share.getFlags());
        assertNull(share.getComponent());
    }

    @Test public void shareTextImageFilesPreservesPayloadReadGrantAndNewTask() throws Exception {
        File alpha = ownedFile("alpha.png", new byte[] {65});
        File beta = ownedFile("beta.png", new byte[] {66, 67});
        List<File> supplied = Arrays.asList(alpha, null, new File(ownedRoot, "absent.png"), beta);
        Intent chooser = IntentUtils.INSTANCE.getShareTextImageIntent("fixed caption", supplied);
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, chooser.getFlags());
        Intent share = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertNotNull(share);
        assertEquals(Intent.ACTION_SEND_MULTIPLE, share.getAction());
        assertEquals("image/*", share.getType());
        assertEquals("fixed caption", share.getStringExtra(Intent.EXTRA_TEXT));
        assertEquals(Arrays.asList(expectedProviderUri(alpha), expectedProviderUri(beta)), share.<Uri>getParcelableArrayListExtra(Intent.EXTRA_STREAM));
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, share.getFlags());
        assertNull(share.getComponent());
    }
}
