package com.example.duskmvx.quickstart;

import android.app.Application;
import android.content.Context;
import android.content.pm.ProviderInfo;
import android.content.res.Configuration;
import android.os.Bundle;
import androidx.test.core.app.ApplicationProvider;
import com.lzq.dawn.DawnApplication;
import com.lzq.dawn.DawnBridge;
import com.lzq.dawn.base.app.BaseApplication;
import com.lzq.dawn.util.init.DawnFileProvider;
import com.lzq.dawn.util.network.NetworkType;
import com.lzq.dawn.util.network.NetworkUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import kotlin.jvm.functions.Function0;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/** 在正常应用/Provider生命周期准备下验证公开初始化入口及可观察的网络分发。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29, application = QuickStartApplication.class)
public class InitializationApiTest {
    public static final class NetworkApplication extends BaseApplication {
        final List<Boolean> states = new ArrayList<>();
        @Override public void attachBaseContext(Context context) { super.attachBaseContext(context); }
        @Override public void isNetWorkConnected(boolean connected) { states.add(connected); }
    }

    @Test public void baseApplicationRegistersNetworkAndRoutesConnectedAndDisconnected() {
        NetworkApplication application = new NetworkApplication();
        application.attachBaseContext(ApplicationProvider.getApplicationContext());
        assertTrue(application instanceof BaseApplication);
        try {
            application.onCreate();
            assertTrue(NetworkUtils.INSTANCE.isRegisteredNetworkStatusChangedListener(application));
            application.onConnected(NetworkType.NETWORK_WIFI);
            application.onDisconnected();
            application.isNetWorkConnected(true);
            assertEquals(Arrays.asList(true, false, true), application.states);
        } finally {
            NetworkUtils.INSTANCE.unregisterNetworkStatusChangedListener(application);
            application.onTerminate();
        }
        assertFalse(NetworkUtils.INSTANCE.isRegisteredNetworkStatusChangedListener(application));
    }

    @Test public void defaultModuleInitializesFacadeAndRunsMainProcessForegroundTask() {
        Application application = ApplicationProvider.getApplicationContext();
        DawnApplication module = new DawnApplication();
        module.attachBaseContext(application);
        RootOnlyApplication earlierHost = new RootOnlyApplication();
        earlierHost.attachBaseContext(application);
        DawnBridge.INSTANCE.init(earlierHost, false);
        assertSame(earlierHost, DawnBridge.getApp());
        module.onCreate(application);
        assertSame(application, DawnBridge.getApp());
        List<String> initialized = module.initForeground().stream().map(Function0::invoke).collect(Collectors.toList());
        assertEquals(Arrays.asList("Router -->> init complete"), initialized);
        module.initBackground();
        module.onLowMemory(application);
        Configuration configuration = new Configuration();
        configuration.fontScale = 1.1f;
        module.onConfigurationChanged(configuration);
        module.onTerminate(application);
        assertSame(application, DawnBridge.getApp());
    }

    @Test public void fileProviderAttachesRealMetadataAndInitializesTheHostFacade() {
        Application application = ApplicationProvider.getApplicationContext();
        ProviderInfo info = new ProviderInfo();
        info.authority = application.getPackageName() + ".catalog.fileprovider";
        info.exported = false;
        info.grantUriPermissions = true;
        info.metaData = new Bundle();
        info.metaData.putInt("android.support.FILE_PROVIDER_PATHS", com.lzq.dawn.R.xml.dawn_provider_paths);
        DawnFileProvider provider = new DawnFileProvider();
        provider.attachInfo(application, info);
        RootOnlyApplication earlierHost = new RootOnlyApplication();
        earlierHost.attachBaseContext(application);
        DawnBridge.INSTANCE.init(earlierHost, false);
        assertSame(earlierHost, DawnBridge.getApp());
        assertTrue(provider.onCreate());
        assertSame(application, provider.getContext());
        assertSame(application, DawnBridge.getApp());
    }
}
