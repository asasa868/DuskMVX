package com.example.duskmvx.catalog.deviceenvironment;

import android.Manifest;
import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Looper;
import android.provider.Settings;
import android.telephony.TelephonyManager;
import com.example.duskmvx.catalog.servicenotification.ServiceNotificationFixture;
import com.lzq.dawn.util.device.RomUtils;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.robolectric.Shadows;
import org.robolectric.shadows.ShadowBuild;
import org.robolectric.shadows.ShadowPackageManager;
import org.robolectric.shadows.ShadowTelephonyManager;
import org.robolectric.util.ReflectionHelpers;

/**
 * @projectName DuskMVX
 * @author Codex
 * @date 2026-11-29
 * @version 1.0
 * @description 复用现有初始化夹具，按单次调用恢复设备、权限、语言和内存包管理状态
 */
public final class DeviceEnvironmentFixture implements AutoCloseable {
    public final Application app;
    public final TelephonyManager telephony;
    public final ShadowTelephonyManager phone;
    public final ShadowPackageManager packages;
    private final ServiceNotificationFixture initialization;
    private final Deque<Runnable> cleanup = new ArrayDeque<>();
    private boolean closed;

    public DeviceEnvironmentFixture() {
        initialization = new ServiceNotificationFixture();
        app = initialization.getApp();
        telephony = (TelephonyManager) app.getSystemService(Application.TELEPHONY_SERVICE);
        phone = Shadows.shadowOf(telephony);
        packages = Shadows.shadowOf(app.getPackageManager());
        try {
            final Configuration appConfiguration = new Configuration(app.getResources().getConfiguration());
            final Configuration systemConfiguration = new Configuration(Resources.getSystem().getConfiguration());
            final Locale defaultLocale = Locale.getDefault();
            cleanup.push(() -> {
                app.getResources().updateConfiguration(appConfiguration, app.getResources().getDisplayMetrics());
                Resources.getSystem().updateConfiguration(systemConfiguration, Resources.getSystem().getDisplayMetrics());
                Locale.setDefault(defaultLocale);
            });
            final Object previousRom = ReflectionHelpers.getStaticField(RomUtils.class, "bean");
            cleanup.push(() -> ReflectionHelpers.setStaticField(RomUtils.class, "bean", previousRom));
            for (String name : new String[] {"BRAND", "MANUFACTURER", "DISPLAY", "MODEL",
                    "FINGERPRINT", "DEVICE", "PRODUCT", "SUPPORTED_ABIS"}) {
                final Object value = ReflectionHelpers.getStaticField(Build.class, name);
                cleanup.push(() -> ReflectionHelpers.setStaticField(Build.class, name, value));
            }
            final String release = Build.VERSION.RELEASE;
            final String serial = Build.getSerial();
            cleanup.push(() -> ShadowBuild.setVersionRelease(release));
            cleanup.push(() -> ShadowBuild.setSerial(serial));
            for (String field : new String[] {"deviceId", "imei", "meid", "subscriberId",
                    "phoneType", "networkOperatorName", "simOperator", "simOperatorName"}) {
                final Object value = ReflectionHelpers.getField(phone, field);
                cleanup.push(() -> ReflectionHelpers.setField(phone, field, value));
            }
            for (String field : new String[] {"slotIndexToImei", "slotIndexToMeid", "simStates"}) {
                final Map<Object, Object> target = ReflectionHelpers.getStaticField(ShadowTelephonyManager.class, field);
                final Map<Object, Object> previous = new HashMap<>(target);
                cleanup.push(() -> { target.clear(); target.putAll(previous); });
            }
            final boolean allowed = ReflectionHelpers.getStaticField(ShadowTelephonyManager.class, "readPhoneStatePermission");
            cleanup.push(() -> phone.setReadPhoneStatePermission(allowed));
            phone.setReadPhoneStatePermission(true);
            for (String permission : new String[] {Manifest.permission.READ_PHONE_STATE,
                    Manifest.permission.CALL_PHONE, Manifest.permission.ACCESS_WIFI_STATE,
                    Manifest.permission.CHANGE_WIFI_STATE, Manifest.permission.ACCESS_FINE_LOCATION}) {
                final int previous = app.checkSelfPermission(permission);
                cleanup.push(() -> {
                    if (previous == PackageManager.PERMISSION_GRANTED) Shadows.shadowOf(app).grantPermissions(permission);
                    else Shadows.shadowOf(app).denyPermissions(permission);
                });
            }
            final Object instrumentation = Shadows.shadowOf(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation());
            final boolean checked = ReflectionHelpers.getField(instrumentation, "checkActivities");
            cleanup.push(() -> Shadows.shadowOf(app).checkActivities(checked));
        } catch (Throwable failure) {
            try { close(); } catch (Throwable restoration) { failure.addSuppressed(restoration); }
            throw failure;
        }
    }

    /** 输入品牌和厂商，清空仅用于隔离的缓存；预期结果仍由真实公开实现计算。 */
    public void rom(String brand, String manufacturer, String display) {
        ShadowBuild.setBrand(brand);
        ShadowBuild.setManufacturer(manufacturer);
        ReflectionHelpers.setStaticField(Build.class, "DISPLAY", display);
        ReflectionHelpers.setStaticField(RomUtils.class, "bean", null);
    }

    /** 在影子设置中写入数值，并记录原始空值，绝不访问真实设备设置。 */
    public void secureSetting(String key, String value) {
        final String previous = Settings.Secure.getString(app.getContentResolver(), key);
        cleanup.push(() -> Settings.Secure.putString(app.getContentResolver(), key, previous));
        Settings.Secure.putString(app.getContentResolver(), key, value);
    }

    public void globalSetting(String key, String value) {
        final String previous = Settings.Global.getString(app.getContentResolver(), key);
        cleanup.push(() -> Settings.Global.putString(app.getContentResolver(), key, previous));
        Settings.Global.putString(app.getContentResolver(), key, value);
    }

    /** 只登记一次测试私有解析记录，结束时恢复该意图原来的记录。 */
    public void resolve(Intent intent, String className) {
        final List<ResolveInfo> previous = app.getPackageManager().queryIntentActivities(intent, 0);
        final List<ResolveInfo> saved = new ArrayList<>(previous);
        cleanup.push(() -> packages.setResolveInfosForIntent(intent, saved));
        ResolveInfo info = new ResolveInfo();
        info.isDefault = true;
        info.activityInfo = new ActivityInfo();
        info.activityInfo.packageName = app.getPackageName();
        info.activityInfo.name = className;
        info.activityInfo.exported = true;
        info.activityInfo.enabled = true;
        info.activityInfo.applicationInfo = app.getApplicationInfo();
        packages.setResolveInfosForIntent(intent, java.util.Collections.singletonList(info));
    }

    public void grant(String... permissions) { Shadows.shadowOf(app).grantPermissions(permissions); }
    public void deny(String... permissions) { Shadows.shadowOf(app).denyPermissions(permissions); }

    /** 无线地址只写入影子对象，保留旧连接信息，不开关无线网络。 */
    public void wifiAddress(String address) {
        WifiManager manager = (WifiManager) app.getApplicationContext().getSystemService(Application.WIFI_SERVICE);
        WifiInfo info = manager.getConnectionInfo();
        final String previous = info.getMacAddress();
        cleanup.push(() -> Shadows.shadowOf(info).setMacAddress(previous));
        Shadows.shadowOf(info).setMacAddress(address);
    }

    public void appLocale(Locale locale) {
        Configuration configuration = new Configuration(app.getResources().getConfiguration());
        configuration.setLocale(locale);
        app.getResources().updateConfiguration(configuration, app.getResources().getDisplayMetrics());
    }

    public void systemLocale(Locale locale) {
        Configuration configuration = new Configuration(Resources.getSystem().getConfiguration());
        configuration.setLocale(locale);
        Resources.getSystem().updateConfiguration(configuration, Resources.getSystem().getDisplayMetrics());
    }

    /** 完成语言工具有限次轮询；不推进沙箱以外的执行器。 */
    public void settleLanguage() { Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400)); }

    @Override public void close() {
        if (closed) return;
        closed = true;
        AssertionError failure = new AssertionError("设备环境夹具恢复失败");
        while (!cleanup.isEmpty()) {
            try { cleanup.pop().run(); } catch (Throwable problem) { failure.addSuppressed(problem); }
        }
        try { initialization.close(); } catch (Throwable problem) { failure.addSuppressed(problem); }
        if (failure.getSuppressed().length != 0) throw failure;
    }
}
