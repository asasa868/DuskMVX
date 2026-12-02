package com.example.duskmvx.catalog.componentsremaining;

import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import com.lzq.dawn.DawnBridge;
import com.example.duskmvx.catalog.bridgeextras.BridgeOwnedRecycleBin;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.UUID;
import org.junit.After;
import org.junit.Before;
import org.robolectric.RuntimeEnvironment;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** 公开初始化并只管理本用例唯一目录中的文件，不注册提供者别名。 */
public abstract class OwnedComponentFixture {
    protected Application application;
    protected File ownedRoot;

    @Before public void initializeOwnedRootThroughPublicApplication() throws IOException {
        application = RuntimeEnvironment.getApplication();
        DawnBridge.INSTANCE.init(application, true);
        assertSame(application, DawnBridge.getApp());
        ownedRoot = new File(application.getCacheDir(), "components32-" + UUID.randomUUID());
        if (!ownedRoot.mkdir()) throw new IOException("Cannot create owned root: " + ownedRoot);
    }

    @After public void removeOnlyOwnedFiles() throws IOException {
        if (ownedRoot != null) {
            assertTrue(ownedRoot.getName().startsWith("components32-"));
            BridgeOwnedRecycleBin.INSTANCE.recycle(ownedRoot, application.getCacheDir());
            assertFalse("Owned root must be reclaimed", ownedRoot.exists());
        }
    }

    protected File ownedFile(String name, byte[] payload) throws IOException {
        File result = new File(ownedRoot, name);
        Files.write(result.toPath(), payload);
        return result;
    }

    /** 预期值独立来自正常合并的库文件提供者配置。 */
    protected Uri expectedProviderUri(File file) {
        return new Uri.Builder().scheme("content")
                .authority(application.getPackageName() + ".init.fileprovider")
                .appendPath("cache_path").appendPath(ownedRoot.getName())
                .appendPath(file.getName()).build();
    }

    protected ComponentName registerOwnedResolver(Intent query, String name) {
        ComponentName component = new ComponentName("com.example.components.target", name);
        ActivityInfo activity = new ActivityInfo();
        activity.applicationInfo = new ApplicationInfo(application.getApplicationInfo());
        activity.applicationInfo.packageName = component.getPackageName();
        activity.packageName = component.getPackageName();
        activity.name = component.getClassName();
        activity.processName = component.getPackageName();
        activity.enabled = true;
        activity.exported = true;
        ResolveInfo resolution = new ResolveInfo();
        resolution.activityInfo = activity;
        resolution.isDefault = true;
        resolution.filter = new IntentFilter();
        if (query.getAction() != null) resolution.filter.addAction(query.getAction());
        if (query.getCategories() != null) {
            for (String category : query.getCategories()) resolution.filter.addCategory(category);
        }
        shadowOf(application.getPackageManager()).addOrUpdateActivity(activity);
        shadowOf(application.getPackageManager()).addResolveInfoForIntent(query, resolution);
        return component;
    }

}
