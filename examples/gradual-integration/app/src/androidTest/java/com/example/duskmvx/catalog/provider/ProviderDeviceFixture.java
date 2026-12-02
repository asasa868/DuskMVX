package com.example.duskmvx.catalog.provider;

import android.app.Application;
import android.net.Uri;
import androidx.test.core.app.ApplicationProvider;
import com.lzq.dawn.DawnBridge;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.UUID;
import org.junit.After;
import org.junit.Before;
import static org.junit.Assert.*;

/** 仅在真实安卓路径和正常清单下运行；自有文件移入应用内回收目录供任务收尾回收。 */
public abstract class ProviderDeviceFixture {
    protected Application application;
    protected File ownedRoot;

    @Before public void initializeActualProviderApplication() throws IOException {
        application = ApplicationProvider.getApplicationContext();
        DawnBridge.INSTANCE.init(application, true);
        assertSame(application, DawnBridge.getApp());
        ownedRoot = new File(application.getCacheDir(), "task27-provider-" + UUID.randomUUID());
        assertTrue(ownedRoot.mkdir());
        assertTrue(ownedRoot.getCanonicalPath().startsWith(application.getCacheDir().getCanonicalPath() + File.separator));
        System.out.println("本次设备用例自有路径：" + ownedRoot.getCanonicalPath());
    }

    protected File ownedFile(String name, byte[] payload) throws IOException {
        File file = new File(ownedRoot, name);
        Files.write(file.toPath(), payload);
        return file;
    }

    protected Uri expectedProviderUri(File file) {
        return new Uri.Builder().scheme("content")
                .authority(application.getPackageName() + ".init.fileprovider")
                .appendPath("cache_path").appendPath(ownedRoot.getName()).appendPath(file.getName()).build();
    }

    @After public void moveOwnedFilesToApplicationRecycleDirectory() throws IOException {
        if (ownedRoot == null || !ownedRoot.exists()) return;
        File cache = application.getCacheDir().getCanonicalFile();
        File actual = ownedRoot.getCanonicalFile();
        assertTrue(actual.getName().startsWith("task27-provider-"));
        assertTrue(actual.toPath().startsWith(cache.toPath()));
        File recycle = new File(cache, "task27-device-recycle");
        assertTrue(recycle.isDirectory() || recycle.mkdir());
        File target = new File(recycle, actual.getName());
        System.out.println("回收本用例目录：" + actual + " -> " + target.getCanonicalPath());
        Files.move(actual.toPath(), target.toPath());
        assertFalse(actual.exists());
        assertTrue(target.isDirectory());
    }
}
