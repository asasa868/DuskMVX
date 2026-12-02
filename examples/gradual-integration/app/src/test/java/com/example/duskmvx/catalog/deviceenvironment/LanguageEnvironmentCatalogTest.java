package com.example.duskmvx.catalog.deviceenvironment;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.Resources;
import com.example.duskmvx.catalog.servicenotification.ServiceNotificationApplication;
import com.lzq.dawn.DawnBridge;
import com.lzq.dawn.util.device.LanguageUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/**
 * @projectName DuskMVX
 * @author Codex
 * @date 2026-11-29
 * @version 1.0
 * @description 语言读写限于沙箱资源，逐个调用完整重载并检查回调、界面重建或重启意图
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = ServiceNotificationApplication.class)
public class LanguageEnvironmentCatalogTest {
    /** 上下文首选语言与应用、系统语言使用三个不同值。 */
    @Test public void contextApplicationAndSystemReadTheirOwnFirstLocale() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.systemLocale(Locale.GERMANY);
            fixture.appLocale(Locale.US);
            Configuration configuration = new Configuration(fixture.app.getResources().getConfiguration());
            configuration.setLocales(new android.os.LocaleList(Locale.JAPAN, Locale.ITALY));
            android.content.Context context = fixture.app.createConfigurationContext(configuration);

            assertEquals(Locale.JAPAN, LanguageUtils.INSTANCE.getContextLanguage(context));
            assertEquals(Locale.US, LanguageUtils.INSTANCE.getAppContextLanguage());
            assertEquals(Locale.GERMANY, LanguageUtils.INSTANCE.getSystemLanguage());
        }
    }

    /** 更新到新语言只完成一次成功回调；空消费者不安排后续轮询。 */
    @Test public void updateLanguageChangesResourcesAndCallsConsumerExactlyOnce() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.appLocale(Locale.US);
            List<Boolean> results = new ArrayList<>();
            LanguageUtils.INSTANCE.updateAppContextLanguage(Locale.FRANCE, results::add);
            fixture.settleLanguage();

            assertEquals(Locale.FRANCE, LanguageUtils.INSTANCE.getAppContextLanguage());
            assertEquals(Arrays.asList(true), results);
            fixture.settleLanguage();
            assertEquals(Arrays.asList(true), results);
            LanguageUtils.INSTANCE.updateAppContextLanguage(Locale.CANADA_FRENCH, null);
            assertEquals(Locale.CANADA_FRENCH, LanguageUtils.INSTANCE.getAppContextLanguage());
        }
    }

    /** 显式轮询覆盖初次不匹配、上限不匹配与上限已匹配三种固定预期。 */
    @Test public void pollingRetainsItsRetryLimitAndReportsIndependentSuccessAndFailure() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.appLocale(Locale.US);
            List<Boolean> results = new ArrayList<>();
            LanguageUtils.INSTANCE.pollCheckAppContextLocal(Locale.ITALY, 0, results::add);
            fixture.settleLanguage();
            assertEquals(Arrays.asList(true), results);
            assertEquals(Locale.ITALY, LanguageUtils.INSTANCE.getAppContextLanguage());

            results.clear();
            LanguageUtils.INSTANCE.pollCheckAppContextLocal(Locale.KOREA, 20, results::add);
            assertEquals(Arrays.asList(false), results);
            assertEquals(Locale.KOREA, LanguageUtils.INSTANCE.getAppContextLanguage());
            results.clear();
            LanguageUtils.INSTANCE.pollCheckAppContextLocal(Locale.KOREA, 20, results::add);
            assertEquals(Arrays.asList(true), results);
        }
    }

    /** 本重载更新资源并且只请求一次界面重建，不启动重启意图。 */
    @Test public void applyLanguageDefaultRecreatesActivities() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.systemLocale(Locale.GERMANY);
            fixture.appLocale(Locale.US);
            ActivityController<CountingLanguageActivity> controller = Robolectric.buildActivity(CountingLanguageActivity.class).setup();
            CountingLanguageActivity activity = controller.get();
            try {
                LanguageUtils.INSTANCE.applyLanguage(Locale.JAPAN);
                fixture.settleLanguage();

                assertEquals(Locale.JAPAN, LanguageUtils.INSTANCE.getAppContextLanguage());
                assertEquals(1, activity.recreateRequests);
                assertNull(Shadows.shadowOf(fixture.app).getNextStartedActivity());
            } finally {
                controller.pause().stop().destroy();
            }
        }
    }

    /** 本重载更新资源并且只请求一次界面重建，不启动重启意图。 */
    @Test public void applyLanguageFalseRecreatesActivities() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.systemLocale(Locale.GERMANY);
            fixture.appLocale(Locale.US);
            ActivityController<CountingLanguageActivity> controller = Robolectric.buildActivity(CountingLanguageActivity.class).setup();
            CountingLanguageActivity activity = controller.get();
            try {
                LanguageUtils.INSTANCE.applyLanguage(Locale.FRANCE, false);
                fixture.settleLanguage();

                assertEquals(Locale.FRANCE, LanguageUtils.INSTANCE.getAppContextLanguage());
                assertEquals(1, activity.recreateRequests);
                assertNull(Shadows.shadowOf(fixture.app).getNextStartedActivity());
            } finally {
                controller.pause().stop().destroy();
            }
        }
    }

    /** 本重载更新资源并且只请求一次界面重建，不启动重启意图。 */
    @Test public void applySystemLanguageDefaultRecreatesActivities() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.systemLocale(Locale.GERMANY);
            fixture.appLocale(Locale.US);
            ActivityController<CountingLanguageActivity> controller = Robolectric.buildActivity(CountingLanguageActivity.class).setup();
            CountingLanguageActivity activity = controller.get();
            try {
                LanguageUtils.INSTANCE.applySystemLanguage();
                fixture.settleLanguage();

                assertEquals(Locale.GERMANY, LanguageUtils.INSTANCE.getAppContextLanguage());
                assertEquals(1, activity.recreateRequests);
                assertNull(Shadows.shadowOf(fixture.app).getNextStartedActivity());
            } finally {
                controller.pause().stop().destroy();
            }
        }
    }

    /** 本重载更新资源并且只请求一次界面重建，不启动重启意图。 */
    @Test public void applySystemLanguageFalseRecreatesActivities() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.systemLocale(Locale.GERMANY);
            fixture.appLocale(Locale.US);
            ActivityController<CountingLanguageActivity> controller = Robolectric.buildActivity(CountingLanguageActivity.class).setup();
            CountingLanguageActivity activity = controller.get();
            try {
                LanguageUtils.INSTANCE.applySystemLanguage(false);
                fixture.settleLanguage();

                assertEquals(Locale.GERMANY, LanguageUtils.INSTANCE.getAppContextLanguage());
                assertEquals(1, activity.recreateRequests);
                assertNull(Shadows.shadowOf(fixture.app).getNextStartedActivity());
            } finally {
                controller.pause().stop().destroy();
            }
        }
    }

    /** 显式重启只进入影子启动队列，目标组件与三个任务标记均为独立固定预期。 */
    @Test public void applyLanguageTrueBuildsRelaunchIntent() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.systemLocale(Locale.GERMANY);
            fixture.appLocale(Locale.US);
            Intent launcherQuery = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(fixture.app.getPackageName());
            fixture.resolve(launcherQuery, CountingLanguageActivity.class.getName());
            LanguageUtils.INSTANCE.applyLanguage(Locale.JAPAN, true);
            fixture.settleLanguage();

            assertEquals(Locale.JAPAN, LanguageUtils.INSTANCE.getAppContextLanguage());
            Intent started = Shadows.shadowOf(fixture.app).getNextStartedActivity();
            assertNotNull(started);
            assertEquals(new ComponentName(fixture.app.getPackageName(), CountingLanguageActivity.class.getName()), started.getComponent());
            assertEquals(Intent.ACTION_MAIN, started.getAction());
            assertTrue(started.hasCategory(Intent.CATEGORY_LAUNCHER));
            assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_CLEAR_TASK, started.getFlags());
            assertNull(Shadows.shadowOf(fixture.app).getNextStartedActivity());
        }
    }

    /** 显式重启只进入影子启动队列，目标组件与三个任务标记均为独立固定预期。 */
    @Test public void applySystemLanguageTrueBuildsRelaunchIntent() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.systemLocale(Locale.GERMANY);
            fixture.appLocale(Locale.US);
            Intent launcherQuery = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(fixture.app.getPackageName());
            fixture.resolve(launcherQuery, CountingLanguageActivity.class.getName());
            LanguageUtils.INSTANCE.applySystemLanguage(true);
            fixture.settleLanguage();

            assertEquals(Locale.GERMANY, LanguageUtils.INSTANCE.getAppContextLanguage());
            Intent started = Shadows.shadowOf(fixture.app).getNextStartedActivity();
            assertNotNull(started);
            assertEquals(new ComponentName(fixture.app.getPackageName(), CountingLanguageActivity.class.getName()), started.getComponent());
            assertEquals(Intent.ACTION_MAIN, started.getAction());
            assertTrue(started.hasCategory(Intent.CATEGORY_LAUNCHER));
            assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_CLEAR_TASK, started.getFlags());
            assertNull(Shadows.shadowOf(fixture.app).getNextStartedActivity());
        }
    }

    /** 记录平台重建边界，避免测试替身启动真正界面或重复改变资源。 */
    public static class CountingLanguageActivity extends Activity {
        int recreateRequests;
        @Override public void recreate() { recreateRequests++; }
    }
}
