package com.example.duskmvx.catalog.remaining49.network;

import android.app.Activity;
import android.app.Application;
import com.lzq.dawn.DawnBridge;
import com.lzq.dawn.util.components.acivity.ActivityLifecycleImpl;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.util.ReflectionHelpers;

/**
 * @projectName DuskMVX
 * @author Git🤖
 * @date 2026-11-30 04:00:06
 * @version 待审草稿
 * @description 隔离Dusk应用单例与生命周期内存状态；反射只用于测试夹具快照与恢复。
 */
public abstract class DawnBridgeStateFixture {
    protected Application app;
    private Application previousApp;
    private boolean previousDebug;
    private ActivityLifecycleImpl lifecycle;
    private int previousForegroundCount;
    private int previousConfigCount;
    private boolean previousBackground;
    private List<Activity> previousActivities;

    @Before
    public void isolateDuskGlobalState() {
        app = RuntimeEnvironment.getApplication();
        lifecycle = ActivityLifecycleImpl.INSTANCE;
        previousApp = ReflectionHelpers.getStaticField(DawnBridge.class, "mApp");
        previousDebug = ReflectionHelpers.getStaticField(DawnBridge.class, "mIsDebug");
        previousForegroundCount = ReflectionHelpers.getField(lifecycle, "mForegroundCount");
        previousConfigCount = ReflectionHelpers.getField(lifecycle, "mConfigCount");
        previousBackground = ReflectionHelpers.getField(lifecycle, "mIsBackground");
        previousActivities = new ArrayList<>(
                ReflectionHelpers.<List<Activity>>getField(lifecycle, "mActivityList"));

        lifecycle.unInit(previousApp == null ? app : previousApp);
        ReflectionHelpers.setStaticField(DawnBridge.class, "mApp", null);
        ReflectionHelpers.setField(lifecycle, "mForegroundCount", 0);
        ReflectionHelpers.setField(lifecycle, "mConfigCount", 0);
        ReflectionHelpers.setField(lifecycle, "mIsBackground", false);

    }

    @After
    public void restoreDuskGlobalState() {
        if (app == null || lifecycle == null || previousActivities == null) {
            return;
        }
        try {
            lifecycle.unInit(app);
        } finally {
            List<Activity> activities = ReflectionHelpers.getField(lifecycle, "mActivityList");
            activities.clear();
            activities.addAll(previousActivities);
            ReflectionHelpers.setField(lifecycle, "mForegroundCount", previousForegroundCount);
            ReflectionHelpers.setField(lifecycle, "mConfigCount", previousConfigCount);
            ReflectionHelpers.setField(lifecycle, "mIsBackground", previousBackground);
            ReflectionHelpers.setStaticField(DawnBridge.class, "mApp", previousApp);
            ReflectionHelpers.setStaticField(DawnBridge.class, "mIsDebug", previousDebug);
            if (previousApp != null) {
                lifecycle.init(previousApp);
            }
        }
    }
}
