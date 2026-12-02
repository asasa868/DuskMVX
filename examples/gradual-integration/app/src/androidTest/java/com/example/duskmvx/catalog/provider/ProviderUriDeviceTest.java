package com.example.duskmvx.catalog.provider;

import android.app.Application;
import android.net.Uri;
import com.lzq.dawn.util.components.uri.UriUtils;
import java.io.File;
import java.nio.file.Files;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import androidx.test.ext.junit.runners.AndroidJUnit4;

/** 原正常提供者正例完整迁移，必须取得实际安卓设备结果。 */
@RunWith(AndroidJUnit4.class)
public class ProviderUriDeviceTest extends ProviderDeviceFixture {
    @Test public void existingFileUsesTheNormallyMergedProviderAndMissingFileRemainsNull() throws Exception {
        File supplied = ownedFile("image one.bin", new byte[] {0, 17, (byte) 128, (byte) 255});
        Uri actual = UriUtils.file2Uri(supplied);
        assertEquals(expectedProviderUri(supplied), actual);
        assertEquals("content", actual.getScheme());
        assertEquals(application.getPackageName() + ".init.fileprovider", actual.getAuthority());
        assertNull(UriUtils.file2Uri(null));
        assertNull(UriUtils.file2Uri(new File(ownedRoot, "absent.bin")));
    }
}
