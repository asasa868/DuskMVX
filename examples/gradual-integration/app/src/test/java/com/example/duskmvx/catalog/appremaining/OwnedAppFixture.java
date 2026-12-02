package com.example.duskmvx.catalog.appremaining;

import android.app.Activity;
import android.app.Application;
import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import com.lzq.dawn.DawnBridge;
import com.example.duskmvx.catalog.bridgeextras.BridgeOwnedRecycleBin;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.After;
import org.junit.Before;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.shadows.ShadowEnvironment;

import static org.junit.Assert.*;

/** 只使用公开平台夹具，不绕过框架字段或构造器的可见性。 */
public abstract class OwnedAppFixture {
    protected static final String HOST = "com.example.duskmvx.gradual";
    protected static final String GUEST = "com.example.appremaining.guest";
    protected RecordingApplication app;
    private Thread.UncaughtExceptionHandler previousExceptionHandler;
    private String previousStorageState;

    @Before public void prepareOwnedPublicApplication() throws Exception {
        previousExceptionHandler = Thread.getDefaultUncaughtExceptionHandler();
        previousStorageState = Environment.getExternalStorageState();
        app = (RecordingApplication) RuntimeEnvironment.getApplication();
        assertEquals(HOST, app.getPackageName());
        PackageInfo info = app.getPackageManager().getPackageInfo(HOST, 0);
        info.versionName = "5.7";
        info.setLongVersionCode(57L);
        Shadows.shadowOf(app.getPackageManager()).installPackage(info);
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED);
        DawnBridge.INSTANCE.init(app, true);
        assertSame(app, DawnBridge.getApp());
        app.started.clear();
    }

    @After public void releaseOnlyOwnedPlatformState() throws IOException {
        try {
            if (app != null && app.ownedRoot != null) {
                File root = app.ownedRoot;
                assertTrue(root.getName().startsWith("app57-owned-"));
                BridgeOwnedRecycleBin.INSTANCE.recycle(root, root.getParentFile());
            }
        } finally {
            try {
                if (previousStorageState != null) ShadowEnvironment.setExternalStorageState(previousStorageState);
            } finally {
                Thread.setDefaultUncaughtExceptionHandler(previousExceptionHandler);
            }
        }
    }

    protected void registerLauncher(String pkg, String cls) {
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg);
        registerResolver(query, pkg, cls);
    }

    protected void registerSettings(String pkg) {
        Intent query = new Intent("android.settings.APPLICATION_DETAILS_SETTINGS")
                .setData(Uri.parse("package:" + pkg));
        registerResolver(query, HOST, HOST + ".OwnedSettingsActivity");
    }

    private void registerResolver(Intent query, String pkg, String cls) {
        ResolveInfo resolved = new ResolveInfo();
        resolved.activityInfo = new ActivityInfo();
        resolved.activityInfo.packageName = pkg;
        resolved.activityInfo.name = cls;
        resolved.activityInfo.applicationInfo = app.getApplicationInfo();
        resolved.activityInfo.enabled = true;
        resolved.activityInfo.exported = true;
        resolved.isDefault = true;
        Shadows.shadowOf(app.getPackageManager()).addResolveInfoForIntent(query, resolved);
    }

    protected Intent onlyStartedIntent() {
        assertEquals(1, app.started.size());
        return app.started.get(0);
    }

    protected static File seed(File directory, String name, String contents) throws IOException {
        assertTrue(directory.isDirectory() || directory.mkdirs());
        File target = new File(directory, name);
        Files.write(target.toPath(), contents.getBytes(StandardCharsets.UTF_8));
        assertTrue(target.isFile());
        return target;
    }

    protected static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    public static class RecordingApplication extends Application {
        private File ownedRoot;
        final List<Intent> started = new ArrayList<>();
        final List<String> deletedDatabases = new ArrayList<>();
        final List<java.util.Map<String, Object>> lifecycleRegistrationOperations = new ArrayList<>();

        /** 记录公开登记请求及对象身份，仍由平台原实现完成登记。 */
        @Override public void registerActivityLifecycleCallbacks(Application.ActivityLifecycleCallbacks callbacks) {
            super.registerActivityLifecycleCallbacks(callbacks);
            recordLifecycleRegistration("register", callbacks);
        }

        /** 只记录真实解除请求，不清空或代替平台的其他观察者。 */
        @Override public void unregisterActivityLifecycleCallbacks(Application.ActivityLifecycleCallbacks callbacks) {
            super.unregisterActivityLifecycleCallbacks(callbacks);
            recordLifecycleRegistration("unregister", callbacks);
        }

        private void recordLifecycleRegistration(String action, Application.ActivityLifecycleCallbacks callbacks) {
            java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("channel", "app57-foreground-v2");
            row.put("stage", "application-" + action);
            row.put("sequence", lifecycleRegistrationOperations.size() + 1);
            row.put("applicationId", System.identityHashCode(this));
            row.put("callbackId", callbacks == null ? 0 : System.identityHashCode(callbacks));
            row.put("callbackType", callbacks == null ? null : callbacks.getClass().getName());
            row.put("frameworkSingleton", callbacks == com.lzq.dawn.util.components.acivity.ActivityLifecycleImpl.INSTANCE);
            row.put("thread", Thread.currentThread().getName());
            lifecycleRegistrationOperations.add(row);
            System.out.println("APP57_FOREGROUND_V2 " + new org.json.JSONObject(row));
        }

        final File ownedRoot() {
            if (ownedRoot == null) {
                ownedRoot = new File(super.getCacheDir(), "app57-owned-" + UUID.randomUUID());
                if (!ownedRoot.mkdirs() && !ownedRoot.isDirectory()) throw new AssertionError("Owned root creation failed");
            }
            return ownedRoot;
        }
        private File ownedDirectory(String name) {
            File directory = new File(ownedRoot(), name);
            if (!directory.mkdirs() && !directory.isDirectory()) throw new AssertionError("Owned directory creation failed");
            return directory;
        }
        @Override public File getFilesDir() { return ownedDirectory("files"); }
        @Override public File getCacheDir() { return ownedDirectory("cache"); }
        @Override public File getExternalCacheDir() { return ownedDirectory("external-cache"); }
        @Override public File getExternalFilesDir(String type) { return ownedDirectory("external-files"); }
        @Override public File getDatabasePath(String name) { return new File(ownedDirectory("databases"), name); }
        @Override public boolean deleteDatabase(String name) {
            deletedDatabases.add(name);
            File database = getDatabasePath(name);
            BridgeOwnedRecycleBin.INSTANCE.recycle(database, ownedRoot());
            return !database.exists();
        }
        @Override public void startActivity(Intent intent) { started.add(new Intent(intent)); }
        @Override public void startActivity(Intent intent, Bundle options) { started.add(new Intent(intent)); }
    }

    public static class RecordingActivity extends Activity {
        final List<Intent> started = new ArrayList<>();
        final List<Integer> requests = new ArrayList<>();
        @Override public void startActivityForResult(Intent intent, int requestCode) {
            started.add(new Intent(intent)); requests.add(requestCode);
        }
    }
}
