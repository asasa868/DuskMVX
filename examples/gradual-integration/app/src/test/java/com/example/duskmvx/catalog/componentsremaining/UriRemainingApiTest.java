package com.example.duskmvx.catalog.componentsremaining;

import android.app.Application;
import android.net.Uri;
import com.lzq.dawn.util.components.uri.UriUtils;
import com.example.duskmvx.catalog.bridgeextras.BridgeOwnedRecycleBin;
import java.io.File;
import java.nio.file.Files;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class UriRemainingApiTest extends OwnedComponentFixture {
    @Test public void resourcePathUsesTheInitializedHostPackageWithoutStartingAnActivity() {
        Uri actual = UriUtils.INSTANCE.res2Uri("drawable/consumer_icon");
        assertEquals("android.resource", actual.getScheme());
        assertEquals(application.getPackageName(), actual.getAuthority());
        assertEquals("/drawable/consumer_icon", actual.getPath());
        assertEquals("com.lzq.dawn.util.components.uri.UriUtils", UriUtils.class.getName());
    }



    @Test public void fileSchemeResolvesTheOwnedFileAndKeepsTheFixedBytes() throws Exception {
        File supplied = ownedFile("resolved.bin", new byte[] {65, 0, 66});
        File actual = UriUtils.uri2File(Uri.fromFile(supplied));
        assertNotNull(actual);
        assertEquals(supplied.getCanonicalFile(), actual.getCanonicalFile());
        assertArrayEquals(new byte[] {65, 0, 66}, Files.readAllBytes(actual.toPath()));
        assertNull(UriUtils.uri2File(null));
    }

    @Test public void fileBytesPreserveBinaryPayloadAndCloseTheInputBeforeDeletion() throws Exception {
        File supplied = ownedFile("bytes.bin", new byte[] {0, 17, (byte) 128, (byte) 255});
        byte[] actual = UriUtils.INSTANCE.uri2Bytes(Uri.fromFile(supplied));
        assertArrayEquals(new byte[] {0, 17, (byte) 128, (byte) 255}, actual);
        assertNull(UriUtils.INSTANCE.uri2Bytes(null));
        assertNull(UriUtils.INSTANCE.uri2Bytes(Uri.fromFile(new File(ownedRoot, "absent.bin"))));
        BridgeOwnedRecycleBin.INSTANCE.recycle(supplied, ownedRoot);
        assertFalse(supplied.exists());
    }
}
