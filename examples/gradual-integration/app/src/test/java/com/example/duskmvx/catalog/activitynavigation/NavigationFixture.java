package com.example.duskmvx.catalog.activitynavigation;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import com.lzq.dawn.DawnBridge;
import com.lzq.dawn.util.components.acivity.ActivityLifecycleImpl;
import java.util.ArrayList;
import java.util.List;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowPackageManager;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

/** 只在单次测试内注册解析目标、建立宿主并恢复导航相关内存状态。 */
public final class NavigationFixture implements AutoCloseable {
    static final int REQUEST = 713;
    static final int ENTER = android.R.anim.fade_in;
    static final int EXIT = android.R.anim.fade_out;
    static final int NONE = 0;
    static final int OPTIONS = 1;
    static final int ANIMATION = 2;
    final NavigationApplication app;
    final ActivityController<NavigationHost> controller;
    final NavigationHost host;
    final RecordingFragment fragment;
    final String pkg;
    final String cls;
    private final boolean background;
    private final ShadowPackageManager packageManager;
    private final List<Intent> registered = new ArrayList<>();
    private final Application previousApp;
    private final boolean previousDebug;
    private final int previousForegroundCount;
    private final int previousConfigCount;
    private final boolean previousBackground;
    private final List<Activity> previousActivities;
    private final Thread.UncaughtExceptionHandler previousHandler;

    NavigationFixture(boolean background, boolean attachFragment) {
        this.background = background;
        app = (NavigationApplication) RuntimeEnvironment.getApplication();
        pkg = app.getPackageName();
        cls = FirstTarget.class.getName();
        packageManager = Shadows.shadowOf(app.getPackageManager());
        previousApp = ReflectionHelpers.getStaticField(DawnBridge.class, "mApp");
        previousDebug = ReflectionHelpers.getStaticField(DawnBridge.class, "mIsDebug");
        ActivityLifecycleImpl lifecycle = ActivityLifecycleImpl.INSTANCE;
        previousForegroundCount = ReflectionHelpers.getField(lifecycle, "mForegroundCount");
        previousConfigCount = ReflectionHelpers.getField(lifecycle, "mConfigCount");
        previousBackground = ReflectionHelpers.getField(lifecycle, "mIsBackground");
        previousActivities = new ArrayList<>(ReflectionHelpers.<List<Activity>>getField(lifecycle, "mActivityList"));
        previousHandler = Thread.getDefaultUncaughtExceptionHandler();
        controller = Robolectric.buildActivity(NavigationHost.class);
        host = controller.get();
        fragment = new RecordingFragment();
        try {
            // 发布单例会跨用例保留旧应用，保存后解除旧注册，隔离本轮真实初始化。
            lifecycle.unInit(previousApp == null ? app : previousApp);
            ReflectionHelpers.setStaticField(DawnBridge.class, "mApp", null);
            ReflectionHelpers.setField(lifecycle, "mForegroundCount", 0);
            ReflectionHelpers.setField(lifecycle, "mConfigCount", 0);
            ReflectionHelpers.setField(lifecycle, "mIsBackground", false);
            DawnBridge.INSTANCE.init(app, true);
            assertSame(app, DawnBridge.getApp());
            app.clearRecords();
            controller.create().start().resume();
            if (attachFragment) {
                host.getSupportFragmentManager().beginTransaction().add(fragment, "navigation").commitNow();
                assertSame(host, fragment.getActivity());
            }
            register(new Intent().setComponent(new ComponentName(pkg, cls)));
            register(new Intent().setComponent(new ComponentName(pkg, SecondTarget.class.getName())));
            if (background) {
                controller.pause().stop();
                assertFalse(DawnBridge.INSTANCE.isAppForeground());
            } else {
                assertTrue(DawnBridge.INSTANCE.isAppForeground());
                assertSame(host, DawnBridge.INSTANCE.getTopActivity());
            }
            assertNoLaunch();
        } catch (RuntimeException | Error failure) {
            try { close(); } catch (RuntimeException | Error cleanup) { failure.addSuppressed(cleanup); }
            throw failure;
        }
    }

    private void register(Intent intent) {
        ResolveInfo resolved = new ResolveInfo();
        resolved.activityInfo = new ActivityInfo();
        resolved.activityInfo.packageName = pkg;
        resolved.activityInfo.name = intent.getComponent().getClassName();
        resolved.activityInfo.applicationInfo = new ApplicationInfo(app.getApplicationInfo());
        resolved.activityInfo.enabled = true;
        resolved.activityInfo.exported = true;
        resolved.isDefault = true;
        resolved.filter = new IntentFilter();
        resolved.filter.addCategory(Intent.CATEGORY_DEFAULT);
        packageManager.addResolveInfoForIntent(intent, resolved);
        registered.add(new Intent(intent));
        assertEquals(1, app.getPackageManager().queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).size());
    }

    Bundle extras() {
        Bundle value = new Bundle();
        value.putString("navigation.label", "fixed-payload");
        value.putInt("navigation.count", 37);
        return value;
    }

    Bundle options() {
        Bundle value = new Bundle();
        value.putString("navigation.option", "fixed-option");
        value.putInt("navigation.optionCount", 19);
        return value;
    }

    Intent intent() {
        return intentFor(FirstTarget.class, "first", 11);
    }

    private Intent intentFor(Class<? extends Activity> target, String label, int count) {
        Intent intent = new Intent(app, target).setAction(Intent.ACTION_VIEW)
                .setDataAndType(Uri.parse("content://navigation/" + label), "text/plain")
                .addCategory(Intent.CATEGORY_DEFAULT).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .putExtra("navigation.label", label).putExtra("navigation.count", count);
        register(intent);
        return intent;
    }

    Intent[] intents() {
        return new Intent[] {intent(), intentFor(SecondTarget.class, "second", 22)};
    }

    Intent missingIntent() {
        Intent intent = new Intent().setComponent(new ComponentName(pkg, pkg + ".UnresolvableNavigationTarget"));
        assertEquals(0, app.getPackageManager().queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).size());
        return intent;
    }

    void assertSingle(boolean applicationContext, boolean richIntent, boolean suppliedExtras, int optionKind) {
        Launch launch;
        Intent actual;
        if (applicationContext) {
            assertEquals(1, app.single.size());
            assertNull(host.lastLaunch);
            launch = app.single.get(0);
            actual = Shadows.shadowOf(app).getNextStartedActivity();
            assertNull(Shadows.shadowOf(app).getNextStartedActivity());
        } else {
            assertNotNull(host.lastLaunch);
            assertEquals(1, host.singleCount);
            assertEquals(0, app.single.size());
            launch = host.lastLaunch;
            actual = Shadows.shadowOf(host).getNextStartedActivity();
            assertNull(Shadows.shadowOf(host).getNextStartedActivity());
        }
        assertNotNull(actual);
        assertIntent(actual, FirstTarget.class, richIntent, suppliedExtras, applicationContext, "first", 11);
        assertIntent(launch.intent, FirstTarget.class, richIntent, suppliedExtras, applicationContext, "first", 11);
        assertEquals(-1, launch.requestCode);
        assertOptions(launch.options, optionKind);
        ShadowActivity.IntentForResult platform = Shadows.shadowOf(host).getNextStartedActivityForResult();
        assertNotNull(platform);
        assertEquals(-1, platform.requestCode);
        assertIntent(platform.intent, FirstTarget.class, richIntent, suppliedExtras, applicationContext, "first", 11);
        assertOptions(platform.options, optionKind);
        assertNull(Shadows.shadowOf(host).getNextStartedActivityForResult());
        assertNull(host.batch);
        assertNull(app.batch);
    }

    void assertResult(boolean fromFragment, boolean richIntent, boolean suppliedExtras, int optionKind, int requestCode) {
        assertNotNull(host.lastLaunch);
        assertEquals(1, host.singleCount);
        assertEquals(0, app.single.size());
        ShadowActivity.IntentForResult platform = Shadows.shadowOf(host).getNextStartedActivityForResult();
        assertNotNull(platform);
        assertIntent(platform.intent, FirstTarget.class, richIntent, suppliedExtras, false, "first", 11);
        assertOptions(platform.options, optionKind);
        assertIntent(host.lastLaunch.intent, FirstTarget.class, richIntent, suppliedExtras, false, "first", 11);
        assertOptions(host.lastLaunch.options, optionKind);
        if (fromFragment) {
            assertNotNull(fragment.lastLaunch);
            assertEquals(1, fragment.launchCount);
            assertEquals(requestCode, fragment.lastLaunch.requestCode);
            assertIntent(fragment.lastLaunch.intent, FirstTarget.class, richIntent, suppliedExtras, false, "first", 11);
            assertOptions(fragment.lastLaunch.options, optionKind);
            assertTrue(platform.requestCode != -1);
            host.deliverResult(platform.requestCode, new Intent().putExtra("navigation.result", "completed"));
            assertEquals(requestCode, fragment.resultRequest);
            assertEquals(Activity.RESULT_OK, fragment.resultCode);
            assertEquals("completed", fragment.resultData.getStringExtra("navigation.result"));
        } else {
            assertEquals(requestCode, platform.requestCode);
            assertEquals(requestCode, host.lastLaunch.requestCode);
            assertNull(fragment.lastLaunch);
        }
        assertNull(Shadows.shadowOf(host).getNextStartedActivityForResult());
        assertNull(host.batch);
        assertNull(app.batch);
    }

    void assertBatch(boolean applicationContext, int optionKind, Intent[] supplied) {
        Intent[] actual = applicationContext ? app.batch : host.batch;
        assertNotNull(actual);
        assertEquals(2, actual.length);
        assertEquals(2, supplied.length);
        assertEquals(1, applicationContext ? app.batchCount : host.batchCount);
        assertEquals(0, applicationContext ? host.batchCount : app.batchCount);
        assertEquals(0, app.single.size());
        assertNull(host.lastLaunch);
        assertOptions(applicationContext ? app.batchOptions : host.batchOptions, optionKind);
        assertIntent(actual[0], FirstTarget.class, true, false, applicationContext, "first", 11);
        assertIntent(actual[1], SecondTarget.class, true, false, applicationContext, "second", 22);
        assertIntent(supplied[0], FirstTarget.class, true, false, applicationContext, "first", 11);
        assertIntent(supplied[1], SecondTarget.class, true, false, applicationContext, "second", 22);
        // 启动队列以栈记录批量目标，弹出时先得到最后入栈的目标。
        Intent second = applicationContext ? Shadows.shadowOf(app).getNextStartedActivity()
                : Shadows.shadowOf(host).getNextStartedActivity();
        Intent first = applicationContext ? Shadows.shadowOf(app).getNextStartedActivity()
                : Shadows.shadowOf(host).getNextStartedActivity();
        assertNotNull(second);
        assertNotNull(first);
        assertIntent(first, FirstTarget.class, true, false, applicationContext, "first", 11);
        assertIntent(second, SecondTarget.class, true, false, applicationContext, "second", 22);
        assertNull(applicationContext ? Shadows.shadowOf(app).getNextStartedActivity()
                : Shadows.shadowOf(host).getNextStartedActivity());
        ShadowActivity.IntentForResult secondPlatform = Shadows.shadowOf(host).getNextStartedActivityForResult();
        ShadowActivity.IntentForResult firstPlatform = Shadows.shadowOf(host).getNextStartedActivityForResult();
        assertNotNull(firstPlatform);
        assertNotNull(secondPlatform);
        assertEquals(-1, firstPlatform.requestCode);
        assertEquals(-1, secondPlatform.requestCode);
        assertIntent(firstPlatform.intent, FirstTarget.class, true, false, applicationContext, "first", 11);
        assertIntent(secondPlatform.intent, SecondTarget.class, true, false, applicationContext, "second", 22);
        assertOptions(firstPlatform.options, optionKind);
        assertOptions(secondPlatform.options, optionKind);
        assertNull(Shadows.shadowOf(host).getNextStartedActivityForResult());
    }

    void assertNoLaunch() {
        assertEquals(0, app.single.size());
        assertEquals(0, host.singleCount);
        assertNull(host.lastLaunch);
        assertNull(fragment.lastLaunch);
        assertEquals(0, fragment.launchCount);
        assertNull(app.batch);
        assertNull(host.batch);
        assertNull(Shadows.shadowOf(app).getNextStartedActivity());
        assertNull(Shadows.shadowOf(host).getNextStartedActivity());
        assertNull(Shadows.shadowOf(host).getNextStartedActivityForResult());
    }

    void clearLaunches() {
        app.clearRecords();
        host.clearRecords();
        fragment.clearRecords();
        while (Shadows.shadowOf(app).getNextStartedActivity() != null) { }
        while (Shadows.shadowOf(host).getNextStartedActivityForResult() != null) { }
    }

    void unresolveFirst() {
        for (Intent intent : registered) {
            if (cls.equals(intent.getComponent().getClassName())) {
                packageManager.removeResolveInfosForIntent(intent, pkg);
                assertEquals(0, app.getPackageManager().queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).size());
            }
        }
    }

    void assertEmptyBatch(boolean applicationContext, int optionKind) {
        // 1.0.0 空批次安全返回，不向平台分派空数组或选项。
        assertNoLaunch();
        assertEquals(0, app.batchCount);
        assertEquals(0, host.batchCount);
        assertNull(app.batchOptions);
        assertNull(host.batchOptions);
    }

    private void assertIntent(Intent actual, Class<? extends Activity> target, boolean rich,
            boolean suppliedExtras, boolean newTask, String label, int count) {
        assertEquals(new ComponentName(pkg, target.getName()), actual.getComponent());
        int flags = rich ? Intent.FLAG_GRANT_READ_URI_PERMISSION : 0;
        if (newTask) flags |= Intent.FLAG_ACTIVITY_NEW_TASK;
        assertEquals(flags, actual.getFlags());
        if (rich) {
            assertEquals(Intent.ACTION_VIEW, actual.getAction());
            assertEquals(Uri.parse("content://navigation/" + label), actual.getData());
            assertEquals("text/plain", actual.getType());
            assertEquals(1, actual.getCategories().size());
            assertTrue(actual.hasCategory(Intent.CATEGORY_DEFAULT));
            assertEquals(label, actual.getStringExtra("navigation.label"));
            assertEquals(count, actual.getIntExtra("navigation.count", -1));
            assertEquals(2, actual.getExtras().size());
        } else {
            assertNull(actual.getAction());
            assertNull(actual.getData());
            assertNull(actual.getType());
            assertNull(actual.getCategories());
            if (suppliedExtras) {
                assertEquals("fixed-payload", actual.getStringExtra("navigation.label"));
                assertEquals(37, actual.getIntExtra("navigation.count", -1));
                assertEquals(2, actual.getExtras().size());
            } else {
                assertNull(actual.getExtras());
            }
        }
    }

    private void assertOptions(Bundle actual, int optionKind) {
        if (optionKind == NONE) {
            assertNull(actual);
        } else if (optionKind == OPTIONS) {
            assertNotNull(actual);
            assertEquals("fixed-option", actual.getString("navigation.option"));
            assertEquals(19, actual.getInt("navigation.optionCount", -1));
            assertEquals(2, actual.size());
        } else {
            assertNotNull(actual);
            assertEquals(1, actual.getInt("android:activity.animType", -1));
            assertEquals(android.R.anim.fade_in, actual.getInt("android:activity.animEnterRes", -1));
            assertEquals(android.R.anim.fade_out, actual.getInt("android:activity.animExitRes", -1));
            assertEquals(pkg, actual.getString("android:activity.packageName"));
        }
    }

    /** 即使断言失败也销毁宿主，撤销解析注册，恢复初始化前的单例与线程处理器。 */
    @Override public void close() {
        try {
            if (background) controller.destroy();
            else controller.pause().stop().destroy();
        } finally {
            try {
                for (Intent intent : registered) packageManager.removeResolveInfosForIntent(intent, pkg);
                registered.clear();
                app.clearRecords();
                host.clearRecords();
                fragment.clearRecords();
                while (Shadows.shadowOf(app).getNextStartedActivity() != null) { }
                while (Shadows.shadowOf(host).getNextStartedActivity() != null) { }
                while (Shadows.shadowOf(host).getNextStartedActivityForResult() != null) { }
            } finally {
                ActivityLifecycleImpl lifecycle = ActivityLifecycleImpl.INSTANCE;
                lifecycle.unInit(app);
                ReflectionHelpers.<List<Activity>>getField(lifecycle, "mActivityList").addAll(previousActivities);
                ReflectionHelpers.setField(lifecycle, "mForegroundCount", previousForegroundCount);
                ReflectionHelpers.setField(lifecycle, "mConfigCount", previousConfigCount);
                ReflectionHelpers.setField(lifecycle, "mIsBackground", previousBackground);
                ReflectionHelpers.setStaticField(DawnBridge.class, "mApp", previousApp);
                ReflectionHelpers.setStaticField(DawnBridge.class, "mIsDebug", previousDebug);
                if (previousApp != null) lifecycle.init(previousApp);
                Thread.setDefaultUncaughtExceptionHandler(previousHandler);
            }
        }
    }

    static final class Launch {
        final Intent intent;
        final int requestCode;
        final Bundle options;
        Launch(Intent intent, int requestCode, Bundle options) {
            this.intent = new Intent(intent);
            this.requestCode = requestCode;
            this.options = options == null ? null : new Bundle(options);
        }
    }

    /** 在应用上下文入口保留传给系统的参数，仍调用系统以形成真实影子启动记录。 */
    public static class NavigationApplication extends Application {
        final List<Launch> single = new ArrayList<>();
        Intent[] batch;
        Bundle batchOptions;
        int batchCount;
        /** 无选项入口统一进入带选项入口以免重复记录。 */
        @Override public void startActivity(Intent intent) { startActivity(intent, null); }
        /** 记录普通启动后继续交给系统。 */
        @Override public void startActivity(Intent intent, Bundle options) {
            single.add(new Launch(intent, -1, options));
            super.startActivity(intent, options);
        }
        /** 无选项批量入口统一委派。 */
        @Override public void startActivities(Intent[] intents) { startActivities(intents, null); }
        /** 保留调用顺序后交给系统。 */
        @Override public void startActivities(Intent[] intents, Bundle options) {
            batch = copyIntents(intents);
            batchOptions = options == null ? null : new Bundle(options);
            batchCount++;
            super.startActivities(intents, options);
        }
        void clearRecords() { single.clear(); batch = null; batchOptions = null; batchCount = 0; }
    }

    /** 无需清单与资源的片段宿主，同时记录真正交给活动系统的参数。 */
    public static class NavigationHost extends FragmentActivity {
        Launch lastLaunch;
        int singleCount;
        Intent[] batch;
        Bundle batchOptions;
        int batchCount;
        /** 保留真正的平台请求码与选项并继续系统调用。 */
        @Override public void startActivityForResult(Intent intent, int requestCode, Bundle options) {
            lastLaunch = new Launch(intent, requestCode, options);
            singleCount++;
            super.startActivityForResult(intent, requestCode, options);
        }
        /** 无选项批量入口统一委派。 */
        @Override public void startActivities(Intent[] intents) { startActivities(intents, null); }
        /** 保留数组原始顺序并继续系统调用。 */
        @Override public void startActivities(Intent[] intents, Bundle options) {
            batch = copyIntents(intents);
            batchOptions = options == null ? null : new Bundle(options);
            batchCount++;
            super.startActivities(intents, options);
        }
        void deliverResult(int requestCode, Intent data) { super.onActivityResult(requestCode, Activity.RESULT_OK, data); }
        void clearRecords() { lastLaunch = null; singleCount = 0; batch = null; batchOptions = null; batchCount = 0; }
    }

    /** 保留片段原始请求码，继续实际路由并接收系统结果。 */
    public static class RecordingFragment extends Fragment {
        Launch lastLaunch;
        int launchCount;
        int resultRequest = Integer.MIN_VALUE;
        int resultCode;
        Intent resultData;
        /** 无选项入口统一委派。 */
        @Override public void startActivityForResult(Intent intent, int requestCode) { startActivityForResult(intent, requestCode, null); }
        /** 记录片段参数并保留真实的附加状态检查及结果路由。 */
        @Override public void startActivityForResult(Intent intent, int requestCode, Bundle options) {
            lastLaunch = new Launch(intent, requestCode, options);
            launchCount++;
            super.startActivityForResult(intent, requestCode, options);
        }
        /** 接收宿主实际分发回来的结果。 */
        @Override public void onActivityResult(int requestCode, int resultCode, Intent data) {
            super.onActivityResult(requestCode, resultCode, data);
            resultRequest = requestCode;
            this.resultCode = resultCode;
            resultData = data;
        }
        void clearRecords() { lastLaunch = null; launchCount = 0; resultData = null; resultRequest = Integer.MIN_VALUE; resultCode = 0; }
    }

    /** 第一个受控目标，仅用于证明组件、顺序及负载。 */
    public static class FirstTarget extends Activity { }
    /** 第二个受控目标，区分批量启动中的顺序与独立负载。 */
    public static class SecondTarget extends Activity { }

    private static Intent[] copyIntents(Intent[] intents) {
        Intent[] copied = new Intent[intents.length];
        for (int i = 0; i < intents.length; i++) copied[i] = new Intent(intents[i]);
        return copied;
    }
}
