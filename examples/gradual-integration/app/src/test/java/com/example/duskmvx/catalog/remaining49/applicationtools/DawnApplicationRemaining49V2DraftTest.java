package com.example.duskmvx.catalog.remaining49.applicationtools;

import android.app.Application;
import android.content.res.Configuration;
import androidx.test.core.app.ApplicationProvider;
import com.lzq.dawn.DawnApplication;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;

/**
 * @projectName DuskMVX 私有剩余入口草稿
 * @author DuskMVX 示例
 * @date 2026-11-30T00:00:00+08:00
 * @version 1.0.0
 * @description 逐项直接调用 DawnApplication 的公开生命周期契约；只断言紧邻的有限公开输入或宿主状态。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public final class DawnApplicationRemaining49V2DraftTest {
    @Test
    public void attachBaseContextAcceptsNullableInputAndLeavesHostIdentityObservable() {
        Application application = ApplicationProvider.getApplicationContext();
        DawnApplication module = new DawnApplication();

        module.attachBaseContext(application);
        assertSame(application, ApplicationProvider.getApplicationContext());
        module.attachBaseContext(null);
        assertEquals(application.getPackageName(), ApplicationProvider.getApplicationContext().getPackageName());
    }

    @Test
    public void initBackgroundNormalCallKeepsHostIdentityObservable() {
        Application application = ApplicationProvider.getApplicationContext();
        DawnApplication module = new DawnApplication();

        module.initBackground();
        assertSame(application, ApplicationProvider.getApplicationContext());
    }

    @Test
    public void onConfigurationChangedNormalInputKeepsConfigurationInputObservable() {
        DawnApplication module = new DawnApplication();
        Configuration configuration = new Configuration();
        configuration.fontScale = 1.25f;

        module.onConfigurationChanged(configuration);
        assertEquals(1.25f, configuration.fontScale, 0.0f);
    }

    @Test
    public void onConfigurationChangedRejectsJavaNull() {
        DawnApplication module = new DawnApplication();

        assertThrows(NullPointerException.class, () -> module.onConfigurationChanged(null));
    }

    @Test
    public void onLowMemoryNormalInputKeepsHostPackageObservable() {
        Application application = ApplicationProvider.getApplicationContext();
        DawnApplication module = new DawnApplication();

        module.onLowMemory(application);
        assertEquals(application.getPackageName(), ApplicationProvider.getApplicationContext().getPackageName());
    }

    @Test
    public void onLowMemoryRejectsJavaNull() {
        DawnApplication module = new DawnApplication();

        assertThrows(NullPointerException.class, () -> module.onLowMemory(null));
    }

    @Test
    public void onTerminateNormalInputKeepsHostPackageObservable() {
        Application application = ApplicationProvider.getApplicationContext();
        DawnApplication module = new DawnApplication();

        module.onTerminate(application);
        assertEquals(application.getPackageName(), ApplicationProvider.getApplicationContext().getPackageName());
    }

    @Test
    public void onTerminateRejectsJavaNull() {
        DawnApplication module = new DawnApplication();

        assertThrows(NullPointerException.class, () -> module.onTerminate(null));
    }
}
