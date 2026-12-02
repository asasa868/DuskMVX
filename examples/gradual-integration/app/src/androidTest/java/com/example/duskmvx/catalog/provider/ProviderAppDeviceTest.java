package com.example.duskmvx.catalog.provider;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.lzq.dawn.util.app.AppUtils;
import java.io.File;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** 使用真实应用和文件提供者，只在系统活动边界阻止实际安装界面启动。 */
@RunWith(AndroidJUnit4.class)
public class ProviderAppDeviceTest extends ProviderDeviceFixture {
    @Test public void installOwnedFileUsesTheLibraryDeclaredProviderWithoutAHostAlias() throws Exception {
        File archive = ownedFile("owned.apk", "PK-owned-archive".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        List<Intent> started = new CopyOnWriteArrayList<>();
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Instrumentation.ActivityMonitor monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                started.add(new Intent(intent));
                return new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null);
            }
        };
        instrumentation.addMonitor(monitor);
        try {
            AppUtils.installApp(archive);

            assertEquals(1, started.size());
            Intent actual = started.get(0);
            assertEquals(Intent.ACTION_VIEW, actual.getAction());
            assertEquals(expectedProviderUri(archive), actual.getData());
            assertEquals("application/vnd.android.package-archive", actual.getType());
            assertEquals(0x10000001, actual.getFlags());
            assertTrue(archive.isFile());
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }
}
