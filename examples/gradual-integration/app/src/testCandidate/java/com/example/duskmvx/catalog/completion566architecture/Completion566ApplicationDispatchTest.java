package com.example.duskmvx.catalog.completion566architecture;

import android.app.Application;
import android.content.res.Configuration;
import androidx.test.core.app.ApplicationProvider;
import com.example.duskmvx.catalog.architecture.CatalogModuleLifecycle;
import com.lzq.dawn.base.app.BaseApplicationLifecycle;
import com.lzq.dawn.base.app.ModuleApplicationProxy;
import com.lzq.dawn.base.app.RootApplication;
import java.util.Collections;
import java.util.ServiceLoader;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:48:17
 * @version 1.0.0
 * @description 前置经真实 ServiceLoader 确认自有模块仅一次且既有 Catalog 模块仍在，再由代理/根应用触发固定事件；未编译未执行。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29, application = Application.class)
public final class Completion566ApplicationDispatchTest {

    private Application host;

    @Before
    public void prepareSharedEvents() {
        host = ApplicationProvider.getApplicationContext();
        Completion566ModuleLifecycle.reset();
        assertCandidateDescriptorsVisible();
    }

    @After
    public void clearSharedEvents() {
        Completion566ModuleLifecycle.reset();
    }

    /**
     * 前置：候选 test 资源与既有 main 资源同时可见时，真实 ServiceLoader 只发现一个自有模块，
     * 且 CatalogModuleLifecycle 仍存在；该检查不替代后续针对代理回调的 EVENTS 效果断言。
     */
    private static void assertCandidateDescriptorsVisible() {
        int own = 0;
        int catalog = 0;
        for (BaseApplicationLifecycle module : ServiceLoader.load(BaseApplicationLifecycle.class)) {
            if (module instanceof Completion566ModuleLifecycle) {
                own++;
            }
            if (module instanceof CatalogModuleLifecycle) {
                catalog++;
            }
        }
        assertEquals(1, own);
        assertTrue("既有 CatalogModuleLifecycle 描述符必须仍可见", catalog >= 1);
    }

    /**
     * 代理 initBackground 真实触发模块后台初始化，静态事件从空变为唯一 background。
     */
    @Test
    public void proxyInitBackgroundDispatchesExactlyOneBackgroundEvent() {
        ModuleApplicationProxy proxy = new ModuleApplicationProxy();
        proxy.onCreate(host);
        Completion566ModuleLifecycle.reset();

        proxy.initBackground();

        assertEquals(Collections.singletonList("background"), Completion566ModuleLifecycle.EVENTS);
    }

    /**
     * 代理配置变更携带真实 Configuration 的 fontScale，事件值与输入一一对应。
     */
    @Test
    public void proxyOnConfigurationChangedCarriesFixedFontScale() {
        ModuleApplicationProxy proxy = new ModuleApplicationProxy();
        Configuration configuration = new Configuration();
        configuration.fontScale = 1.5f;

        proxy.onConfigurationChanged(configuration);

        assertEquals(Collections.singletonList("configuration:1.5"), Completion566ModuleLifecycle.EVENTS);
    }

    /**
     * 代理低内存回调真实到达模块且不产生额外事件。
     */
    @Test
    public void proxyOnLowMemoryDispatchesExactlyOneLowMemoryEvent() {
        ModuleApplicationProxy proxy = new ModuleApplicationProxy();

        proxy.onLowMemory(host);

        assertEquals(Collections.singletonList("low-memory"), Completion566ModuleLifecycle.EVENTS);
    }

    /**
     * 代理终止回调真实到达模块，事件列表在清理前只含 terminate。
     */
    @Test
    public void proxyOnTerminateDispatchesExactlyOneTerminateEvent() {
        ModuleApplicationProxy proxy = new ModuleApplicationProxy();

        proxy.onTerminate(host);

        assertEquals(Collections.singletonList("terminate"), Completion566ModuleLifecycle.EVENTS);
    }

    /**
     * RootApplication 的低内存回调经单例代理到达模块，事件列表只含 low-memory。
     */
    @Test
    public void rootApplicationOnLowMemoryDispatchesExactlyOneLowMemoryEvent() {
        RootApplication application = new RootApplication();

        application.onLowMemory();

        assertEquals(Collections.singletonList("low-memory"), Completion566ModuleLifecycle.EVENTS);
    }

    /**
     * RootApplication 的配置变更携带真实 fontScale，事件列表只含对应配置。
     */
    @Test
    public void rootApplicationOnConfigurationChangedCarriesFixedFontScale() {
        RootApplication application = new RootApplication();
        Configuration configuration = new Configuration();
        configuration.fontScale = 1.25f;

        application.onConfigurationChanged(configuration);

        assertEquals(Collections.singletonList("configuration:1.25"), Completion566ModuleLifecycle.EVENTS);
    }

    /**
     * RootApplication 终止经代理到达模块，事件列表只含 terminate。
     */
    @Test
    public void rootApplicationOnTerminateDispatchesExactlyOneTerminateEvent() {
        RootApplication application = new RootApplication();

        application.onTerminate();

        assertEquals(Collections.singletonList("terminate"), Completion566ModuleLifecycle.EVENTS);
    }
}
