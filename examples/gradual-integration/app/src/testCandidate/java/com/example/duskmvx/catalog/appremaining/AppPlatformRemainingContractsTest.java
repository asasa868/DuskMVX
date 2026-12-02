package com.example.duskmvx.catalog.appremaining;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Looper;
import android.os.Process;
import com.lzq.dawn.util.app.AppUtils;
import java.io.File;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowProcess;

import static org.junit.Assert.*;

/** 外部消费者只记录平台请求，不真正启动安装、卸载或系统页面。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = OwnedAppFixture.RecordingApplication.class)
public final class AppPlatformRemainingContractsTest extends OwnedAppFixture {
    @Test public void installContentUriRecordsTheExactArchiveRequest() {
        Uri supplied = Uri.parse("content://com.example.appremaining.archive/owned.apk");

        AppUtils.installApp(supplied);

        Intent actual = onlyStartedIntent();
        assertEquals(Intent.ACTION_VIEW, actual.getAction());
        assertEquals(supplied, actual.getData());
        assertEquals("application/vnd.android.package-archive", actual.getType());
        assertEquals(0x10000001, actual.getFlags());
        assertNull(actual.getComponent());
    }



    @Test public void uninstallRecordsOnlyTheRequestedPackage() {
        AppUtils.uninstallApp("com.example.appremaining.guest");

        Intent actual = onlyStartedIntent();
        assertEquals(Intent.ACTION_DELETE, actual.getAction());
        assertEquals("package:com.example.appremaining.guest", actual.getDataString());
        assertEquals(0x10000000, actual.getFlags());
        assertNull(actual.getComponent());
    }

    @Test public void launchRecordsTheFixedResolvedLauncherComponent() {
        registerLauncher(GUEST, "com.example.appremaining.guest.OwnedLauncher");

        AppUtils.launchApp("com.example.appremaining.guest");

        Intent actual = onlyStartedIntent();
        assertEquals(new ComponentName("com.example.appremaining.guest",
                "com.example.appremaining.guest.OwnedLauncher"), actual.getComponent());
        assertEquals(Intent.ACTION_MAIN, actual.getAction());
        assertTrue(actual.hasCategory(Intent.CATEGORY_LAUNCHER));
        assertEquals(0x10000000, actual.getFlags());
    }

    @Test public void noArgumentSettingsUsesTheFixedHostAndNewTaskFlag() {
        registerSettings(HOST);

        AppUtils.launchAppDetailsSettings();

        Intent actual = onlyStartedIntent();
        assertEquals("android.settings.APPLICATION_DETAILS_SETTINGS", actual.getAction());
        assertEquals("package:com.example.duskmvx.gradual", actual.getDataString());
        assertEquals(0x10000000, actual.getFlags());
    }

    @Test public void explicitSettingsUsesTheFixedRequestedPackageAndNewTaskFlag() {
        registerSettings(GUEST);

        AppUtils.launchAppDetailsSettings("com.example.appremaining.guest");

        Intent actual = onlyStartedIntent();
        assertEquals("android.settings.APPLICATION_DETAILS_SETTINGS", actual.getAction());
        assertEquals("package:com.example.appremaining.guest", actual.getDataString());
        assertEquals(0x10000000, actual.getFlags());
    }

    @Test public void activitySettingsJavaOverloadPreservesHostAndRequestCodeWithoutNewTask() {
        registerSettings(HOST);
        ActivityController<RecordingActivity> controller = Robolectric.buildActivity(RecordingActivity.class).create();
        RecordingActivity activity = controller.get();
        try {
            AppUtils.launchAppDetailsSettings(activity, 713);

            assertEquals(1, activity.started.size());
            assertEquals("android.settings.APPLICATION_DETAILS_SETTINGS", activity.started.get(0).getAction());
            assertEquals("package:com.example.duskmvx.gradual", activity.started.get(0).getDataString());
            assertEquals(0, activity.started.get(0).getFlags());
            assertEquals(Integer.valueOf(713), activity.requests.get(0));
            assertTrue(app.started.isEmpty());
        } finally {
            controller.destroy();
        }
    }

    @Test public void activitySettingsExplicitPackagePreservesGuestAndRequestCodeWithoutNewTask() {
        registerSettings(GUEST);
        ActivityController<RecordingActivity> controller = Robolectric.buildActivity(RecordingActivity.class).create();
        RecordingActivity activity = controller.get();
        try {
            AppUtils.launchAppDetailsSettings(activity, 829, "com.example.appremaining.guest");

            assertEquals(1, activity.started.size());
            assertEquals("android.settings.APPLICATION_DETAILS_SETTINGS", activity.started.get(0).getAction());
            assertEquals("package:com.example.appremaining.guest", activity.started.get(0).getDataString());
            assertEquals(0, activity.started.get(0).getFlags());
            assertEquals(Integer.valueOf(829), activity.requests.get(0));
            assertTrue(app.started.isEmpty());
        } finally {
            controller.destroy();
        }
    }

    @Test public void noArgumentRelaunchKeepsTheFixedLauncherAndAllThreeTaskFlags() {
        registerLauncher(HOST, "com.example.duskmvx.gradual.OwnedLauncher");

        AppUtils.relaunchApp();

        Intent actual = onlyStartedIntent();
        assertEquals(new ComponentName("com.example.duskmvx.gradual",
                "com.example.duskmvx.gradual.OwnedLauncher"), actual.getComponent());
        assertEquals(Intent.ACTION_MAIN, actual.getAction());
        assertTrue(actual.hasCategory(Intent.CATEGORY_LAUNCHER));
        assertEquals(0x14008000, actual.getFlags());
    }

    @Test public void explicitFalseRelaunchKeepsTheFixedLauncherWithoutKillingTheHost() {
        registerLauncher(HOST, "com.example.duskmvx.gradual.OwnedLauncher");

        assertFalse(ShadowProcess.wasKilled(Process.myPid()));
        AppUtils.relaunchApp(false);

        Intent actual = onlyStartedIntent();
        assertEquals(new ComponentName("com.example.duskmvx.gradual",
                "com.example.duskmvx.gradual.OwnedLauncher"), actual.getComponent());
        assertEquals(0x14008000, actual.getFlags());
        assertFalse(ShadowProcess.wasKilled(Process.myPid()));
    }

    @Test public void namedForegroundQueryMatchesOnlyTheControlledForegroundProcess() {
        ActivityManager manager = (ActivityManager) app.getSystemService(android.content.Context.ACTIVITY_SERVICE);
        List<ActivityManager.RunningAppProcessInfo> previous = manager.getRunningAppProcesses();
        ActivityManager.RunningAppProcessInfo owned = new ActivityManager.RunningAppProcessInfo(
                "com.example.appremaining.foreground", Process.myPid(), new String[] { HOST });
        owned.importance = ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND;
        Shadows.shadowOf(manager).setProcesses(Collections.singletonList(owned));
        try {
            assertTrue(AppUtils.isAppForeground("com.example.appremaining.foreground"));
            assertFalse(AppUtils.isAppForeground("com.example.appremaining.other"));
            assertFalse(AppUtils.isAppForeground(" "));
        } finally {
            Shadows.shadowOf(manager).setProcesses(previous);
        }
    }

    @Test public void foregroundPropertyTracksTheOwnedActivityLifecycle() {
        ActivityController<RecordingActivity> controller = Robolectric.buildActivity(RecordingActivity.class);
        RecordingActivity activity = controller.get();
        final List<String> platformEvents = new java.util.ArrayList<>();
        final List<String> bridgeEvents = new java.util.ArrayList<>();
        final List<String> otherActivityEvents = new java.util.ArrayList<>();
        // 只记录公开事件和公开状态，不读取或补写框架的内部生命周期计数。
        class Diagnostic {
            int sequence;
            void emit(String stage, android.app.Activity observed) {
                java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
                android.app.Application activityApplication = activity.getApplication();
                row.put("channel", "app57-foreground-v2");
                row.put("sequence", ++sequence);
                row.put("stage", stage);
                row.put("thread", Thread.currentThread().getName());
                row.put("fixtureApplicationId", System.identityHashCode(app));
                row.put("activityId", System.identityHashCode(activity));
                row.put("activityApplicationId", activityApplication == null ? 0 : System.identityHashCode(activityApplication));
                row.put("activityApplicationSameAsFixture", activityApplication == app);
                row.put("bridgeApplicationId", System.identityHashCode(com.lzq.dawn.DawnBridge.getApp()));
                row.put("bridgeApplicationSameAsFixture", com.lzq.dawn.DawnBridge.getApp() == app);
                row.put("observedActivityId", observed == null ? 0 : System.identityHashCode(observed));
                row.put("observedIsOwnedActivity", observed == activity);
                row.put("changingConfigurations", activity.isChangingConfigurations());
                row.put("appForeground", AppUtils.isAppForeground());
                row.put("platformStarted", Collections.frequency(platformEvents, "started"));
                row.put("platformStopped", Collections.frequency(platformEvents, "stopped"));
                row.put("bridgeStarted", Collections.frequency(bridgeEvents, "started"));
                row.put("bridgeStopped", Collections.frequency(bridgeEvents, "stopped"));
                row.put("platformEvents", new org.json.JSONArray(platformEvents));
                row.put("bridgeEvents", new org.json.JSONArray(bridgeEvents));
                row.put("otherActivityEvents", new org.json.JSONArray(otherActivityEvents));
                row.put("applicationLifecycleOperations", new org.json.JSONArray(
                        new java.util.ArrayList<>(app.lifecycleRegistrationOperations)));
                System.out.println("APP57_FOREGROUND_V2 " + new org.json.JSONObject(row));
            }
            void record(String source, String event, android.app.Activity observed) {
                if (observed == activity) {
                    ("platform".equals(source) ? platformEvents : bridgeEvents).add(event);
                } else {
                    otherActivityEvents.add(source + ":" + event + ":" + System.identityHashCode(observed));
                }
                emit(source + "-" + event, observed);
            }
        }
        Diagnostic diagnostic = new Diagnostic();
        android.app.Application.ActivityLifecycleCallbacks platformObserver =
                new android.app.Application.ActivityLifecycleCallbacks() {
                    @Override public void onActivityCreated(android.app.Activity observed, android.os.Bundle state) {
                        diagnostic.record("platform", "created", observed);
                    }
                    @Override public void onActivityStarted(android.app.Activity observed) {
                        diagnostic.record("platform", "started", observed);
                    }
                    @Override public void onActivityResumed(android.app.Activity observed) {
                        diagnostic.record("platform", "resumed", observed);
                    }
                    @Override public void onActivityPaused(android.app.Activity observed) {
                        diagnostic.record("platform", "paused", observed);
                    }
                    @Override public void onActivityStopped(android.app.Activity observed) {
                        diagnostic.record("platform", "stopped", observed);
                    }
                    @Override public void onActivitySaveInstanceState(android.app.Activity observed, android.os.Bundle state) {
                        diagnostic.record("platform", "save-state", observed);
                    }
                    @Override public void onActivityDestroyed(android.app.Activity observed) {
                        diagnostic.record("platform", "destroyed", observed);
                    }
                };
        com.lzq.dawn.util.components.acivity.ActivityLifecycleCallbacks bridgeObserver =
                new com.lzq.dawn.util.components.acivity.ActivityLifecycleCallbacks() {
                    @Override public void onActivityCreated(android.app.Activity observed) {
                        diagnostic.record("bridge", "created", observed);
                    }
                    @Override public void onActivityStarted(android.app.Activity observed) {
                        diagnostic.record("bridge", "started", observed);
                    }
                    @Override public void onActivityResumed(android.app.Activity observed) {
                        diagnostic.record("bridge", "resumed", observed);
                    }
                    @Override public void onActivityPaused(android.app.Activity observed) {
                        diagnostic.record("bridge", "paused", observed);
                    }
                    @Override public void onActivityStopped(android.app.Activity observed) {
                        diagnostic.record("bridge", "stopped", observed);
                    }
                    @Override public void onActivityDestroyed(android.app.Activity observed) {
                        diagnostic.record("bridge", "destroyed", observed);
                    }
                };
        boolean platformRegistered = false;
        boolean bridgeRegistered = false;
        boolean created = false;
        boolean started = false;
        boolean resumed = false;
        diagnostic.emit("method-entry", null);
        try {
            app.registerActivityLifecycleCallbacks(platformObserver);
            platformRegistered = true;
            com.lzq.dawn.DawnBridge.INSTANCE.addActivityLifecycleCallbacks(bridgeObserver);
            bridgeRegistered = true;
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            diagnostic.emit("observers-registered", null);
            controller.create();
            created = true;
            diagnostic.emit("after-create", activity);
            controller.start();
            started = true;
            diagnostic.emit("after-start", activity);
            controller.resume();
            resumed = true;
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            diagnostic.emit("before-original-foreground-assertion", activity);
            assertTrue(AppUtils.isAppForeground());
            diagnostic.emit("after-original-foreground-assertion", activity);
            controller.pause();
            resumed = false;
            diagnostic.emit("after-pause", activity);
            controller.stop();
            started = false;
            diagnostic.emit("after-stop", activity);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            diagnostic.emit("before-original-background-assertion", activity);
            assertFalse(AppUtils.isAppForeground());
            diagnostic.emit("after-original-background-assertion", activity);
        } finally {
            try {
                diagnostic.emit("cleanup-entry", activity);
                if (resumed) controller.pause();
            } finally {
                try {
                    if (started) controller.stop();
                } finally {
                    try {
                        if (created) controller.destroy();
                    } finally {
                        try {
                            if (bridgeRegistered) com.lzq.dawn.DawnBridge.INSTANCE.removeActivityLifecycleCallbacks(bridgeObserver);
                            Shadows.shadowOf(Looper.getMainLooper()).idle();
                        } finally {
                            if (platformRegistered) app.unregisterActivityLifecycleCallbacks(platformObserver);
                            diagnostic.emit("cleanup-complete", activity);
                        }
                    }
                }
            }
        }
    }

    @Test public void nullAndBlankInstallLaunchInputsRecordNoOutgoingRequest() {
        AppUtils.installApp((Uri) null);
        AppUtils.installApp((File) null);
        AppUtils.launchApp(null);
        AppUtils.launchApp(" ");
        AppUtils.uninstallApp(" ");
        AppUtils.launchAppDetailsSettings(" ");

        assertTrue(app.started.isEmpty());
    }
}
