package com.example.duskmvx.quickstart;

import android.app.Application;
import android.content.res.Configuration;
import androidx.test.core.app.ApplicationProvider;
import com.lzq.dawn.base.app.ModuleApplicationProxy;
import com.lzq.dawn.base.app.RootApplication;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import kotlin.jvm.functions.Function0;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/** 验证Java公开创建边界，并由真实Root/代理自动发现及调用模块，不由测试调用模块回调。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29, application = Application.class)
public class JavaRootApplicationTest {
    @Test public void rootApplicationAutomaticallyDispatchesRegisteredModule() throws Exception {
        Application context = ApplicationProvider.getApplicationContext();
        RootApplication detached = new RootApplication();
        assertNull(detached.getBaseContext());
        RootOnlyApplication application = new RootOnlyApplication();
        application.attachBaseContext(context);
        try {
            application.onCreate();
            CacheModuleLifecycle.backgroundReady.get(5, TimeUnit.SECONDS);
            assertSame(context, CacheModuleLifecycle.attachedContext);
            assertSame(application, CacheModuleLifecycle.createdApplication);
            assertEquals(Arrays.asList("attach", "create"), CacheModuleLifecycle.EVENTS.subList(0, 2));
            assertEquals(1, CacheModuleLifecycle.EVENTS.stream().filter("foreground"::equals).count());
            assertEquals(1, CacheModuleLifecycle.EVENTS.stream().filter("background"::equals).count());
            application.onLowMemory();
            Configuration configuration = new Configuration();
            configuration.fontScale = 1.25f;
            application.onConfigurationChanged(configuration);
            assertTrue(CacheModuleLifecycle.EVENTS.contains("low-memory"));
            assertTrue(CacheModuleLifecycle.EVENTS.contains("configuration:1.25"));
        } finally { application.onTerminate(); }
        assertEquals("terminate", CacheModuleLifecycle.EVENTS.get(CacheModuleLifecycle.EVENTS.size() - 1));
        assertNull(CacheModuleLifecycle.createdApplication);
        assertNull(CacheModuleLifecycle.attachedContext);
    }

    @Test public void javaCanCreateProxyAndDispatchThePublicContract() throws Exception {
        Application application = ApplicationProvider.getApplicationContext();
        assertSame(ModuleApplicationProxy.Companion.getInstance(), ModuleApplicationProxy.Companion.getInstance());
        ModuleApplicationProxy proxy = new ModuleApplicationProxy();
        proxy.attachBaseContext(application);
        try {
            proxy.onCreate(application);
            List<String> results = proxy.initForeground().stream().map(Function0::invoke).collect(Collectors.toList());
            proxy.initBackground();
            CacheModuleLifecycle.backgroundReady.get(5, TimeUnit.SECONDS);
            assertTrue(results.contains("cache ready"));
            assertSame(application, CacheModuleLifecycle.createdApplication);
            assertEquals(Arrays.asList("attach", "create", "foreground", "background"), CacheModuleLifecycle.EVENTS);
            proxy.onLowMemory(application);
            Configuration configuration = new Configuration();
            configuration.fontScale = 1.5f;
            proxy.onConfigurationChanged(configuration);
            assertTrue(CacheModuleLifecycle.EVENTS.contains("configuration:1.5"));
            assertTrue(CacheModuleLifecycle.EVENTS.contains("low-memory"));
        } finally { proxy.onTerminate(application); }
        assertNull(CacheModuleLifecycle.createdApplication);
        assertNull(CacheModuleLifecycle.attachedContext);
    }
}
