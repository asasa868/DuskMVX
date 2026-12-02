package com.example.duskmvx.catalog.deviceenvironment;

import android.Manifest;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import com.example.duskmvx.catalog.servicenotification.ServiceNotificationApplication;
import com.lzq.dawn.util.device.DeviceUtils;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowBuild;
import static org.junit.Assert.*;

/**
 * @projectName DuskMVX
 * @author Codex
 * @date 2026-11-29
 * @version 1.0
 * @description 构建字段、影子设置、屏幕和电话解析共同提供可区分的设备环境
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = ServiceNotificationApplication.class)
public class DeviceEnvironmentCatalogTest {
    /** 制造商完整保留原值，型号移除空白字符，两者不能互当预期。 */
    @Test public void manufacturerAndModelKeepTheirDistinctNormalizationContracts() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            ShadowBuild.setManufacturer("Vendor Mixed Case");
            ShadowBuild.setModel("  Model 27 \t Pro \n");
            assertEquals("Vendor Mixed Case", DeviceUtils.INSTANCE.getManufacturer());
            assertEquals("Model27Pro", DeviceUtils.INSTANCE.getModel());
            ShadowBuild.setModel(" \t \n");
            assertEquals("", DeviceUtils.INSTANCE.getModel());
        }
    }

    /** 架构数组验证完整顺序和空数组，不只检查数组类型。 */
    @Test public void supportedAbisPreservePreferenceOrderAndEmptyBoundary() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            ShadowBuild.setSupportedAbis(new String[] {"arm64-v8a", "armeabi-v7a"});
            assertArrayEquals(new String[] {"arm64-v8a", "armeabi-v7a"}, DeviceUtils.INSTANCE.getABIs());
            ShadowBuild.setSupportedAbis(new String[] {"x86_64", "x86"});
            assertArrayEquals(new String[] {"x86_64", "x86"}, DeviceUtils.INSTANCE.getABIs());
            ShadowBuild.setSupportedAbis(new String[0]);
            assertArrayEquals(new String[0], DeviceUtils.INSTANCE.getABIs());
        }
    }

    /** 版本名称来自显示版本，数字版本由沙箱版本配置独立给定。 */
    @Test public void sdk28AndReleaseNameUseIndependentFixedExpectedValues() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            ShadowBuild.setVersionRelease("9-catalog");
            assertEquals("9-catalog", DeviceUtils.INSTANCE.getSDKVersionName());
            assertEquals(28, DeviceUtils.INSTANCE.getSDKVersionCode());
        }
    }

    @Test @Config(sdk = 34) public void sdk34RemainsDistinctFromReleaseLabel() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            ShadowBuild.setVersionRelease("14-catalog");
            assertEquals("14-catalog", DeviceUtils.INSTANCE.getSDKVersionName());
            assertEquals(34, DeviceUtils.INSTANCE.getSDKVersionCode());
        }
    }

    /** 正常、旧系统缺陷值与未设置三种安卓标识分别断言。 */
    @Test public void androidIdRejectsKnownBrokenValueAndRetainsNormalId() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.secureSetting(Settings.Secure.ANDROID_ID, "id-catalog-27");
            assertEquals("id-catalog-27", DeviceUtils.INSTANCE.getAndroidID());
            fixture.secureSetting(Settings.Secure.ANDROID_ID, "9774d56d682e549c");
            assertEquals("", DeviceUtils.INSTANCE.getAndroidID());
            fixture.secureSetting(Settings.Secure.ANDROID_ID, null);
            assertEquals("", DeviceUtils.INSTANCE.getAndroidID());
        }
    }

    /** 调试开关使用内存设置的关闭、开启和缺失分支。 */
    @Test public void adbFlagReadsControlledSettingWithoutChangingRealDevice() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.secureSetting(Settings.Global.ADB_ENABLED, "0");
            assertFalse(DeviceUtils.INSTANCE.isAdbEnabled());
            fixture.secureSetting(Settings.Global.ADB_ENABLED, "1");
            assertTrue(DeviceUtils.INSTANCE.isAdbEnabled());
            fixture.secureSetting(Settings.Global.ADB_ENABLED, null);
            assertFalse(DeviceUtils.INSTANCE.isAdbEnabled());
        }
    }

    @Test public void developerFlagReadsOnlyItsOwnControlledGlobalSetting() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.globalSetting(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, "0");
            assertFalse(DeviceUtils.INSTANCE.isDevelopmentSettingsEnabled());
            fixture.globalSetting(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, "1");
            assertTrue(DeviceUtils.INSTANCE.isDevelopmentSettingsEnabled());
            fixture.globalSetting(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, null);
            assertFalse(DeviceUtils.INSTANCE.isDevelopmentSettingsEnabled());
        }
    }

    /** 屏幕掩码边界不受方向和长屏等其他位影响。 */
    @Test public void tabletBoundaryDistinguishesNormalLargeAndExtraLargeScreens() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            Configuration configuration = new Configuration(Resources.getSystem().getConfiguration());
            configuration.screenLayout = Configuration.SCREENLAYOUT_SIZE_NORMAL | Configuration.SCREENLAYOUT_LONG_YES;
            Resources.getSystem().updateConfiguration(configuration, Resources.getSystem().getDisplayMetrics());
            assertFalse(DeviceUtils.INSTANCE.isTablet());
            configuration.screenLayout = Configuration.SCREENLAYOUT_SIZE_LARGE | Configuration.SCREENLAYOUT_LONG_NO;
            Resources.getSystem().updateConfiguration(configuration, Resources.getSystem().getDisplayMetrics());
            assertTrue(DeviceUtils.INSTANCE.isTablet());
            configuration.screenLayout = Configuration.SCREENLAYOUT_SIZE_XLARGE;
            Resources.getSystem().updateConfiguration(configuration, Resources.getSystem().getDisplayMetrics());
            assertTrue(DeviceUtils.INSTANCE.isTablet());
        }
    }

    /** 纯属性、运营商、拨号入口三个判断层分别给阳性和阴性输入。 */
    @Test public void emulatorHeuristicDistinguishesBuildOperatorAndResolverSignals() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            physicalBuild();
            fixture.phone.setNetworkOperatorName("真实运营商夹具");
            Intent dial = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:123456"));
            fixture.resolve(dial, "com.example.catalog.deviceenvironment.DialTarget");
            assertFalse(DeviceUtils.INSTANCE.isEmulator());
            ShadowBuild.setFingerprint("generic/catalog/release");
            assertTrue(DeviceUtils.INSTANCE.isEmulator());
            physicalBuild();
            fixture.phone.setNetworkOperatorName("AnDrOiD");
            assertTrue(DeviceUtils.INSTANCE.isEmulator());
            fixture.phone.setNetworkOperatorName("真实运营商夹具");
            fixture.packages.removeResolveInfosForIntent(dial, fixture.app.getPackageName());
            assertTrue(DeviceUtils.INSTANCE.isEmulator());
        }
    }

    /** 所有显式设备指纹路径都以唯一变化输入触发。 */
    @Test public void emulatorBuildMarkersDoNotDependOnTheHostHardware() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            physicalBuild();
            fixture.phone.setNetworkOperatorName("夹具运营商");
            fixture.resolve(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:123456")), "com.example.catalog.deviceenvironment.DialTarget");
            for (String fingerprint : new String[] {"catalog/VBOX/release", "catalog/TEST-KEYS"}) {
                physicalBuild(); ShadowBuild.setFingerprint(fingerprint);
                assertTrue(fingerprint, DeviceUtils.INSTANCE.isEmulator());
            }
            for (String model : new String[] {"google_sdk", "Emulator 27", "Android SDK built for x86"}) {
                physicalBuild(); ShadowBuild.setModel(model);
                assertTrue(model, DeviceUtils.INSTANCE.isEmulator());
            }
            physicalBuild(); ShadowBuild.setManufacturer("Genymotion");
            assertTrue(DeviceUtils.INSTANCE.isEmulator());
            physicalBuild(); ShadowBuild.setBrand("generic-brand"); ShadowBuild.setDevice("generic-device");
            assertTrue(DeviceUtils.INSTANCE.isEmulator());
            physicalBuild(); ShadowBuild.setProduct("google_sdk");
            assertTrue(DeviceUtils.INSTANCE.isEmulator());
        }
    }

    /** 排除宿主所有网卡后，无线影子必须返回固定地址；排除该地址则为空。 */
    @Test public void macVarargsSelectControlledWifiAndHonorExclusionsAndPermission() throws Exception {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.grant(Manifest.permission.ACCESS_WIFI_STATE, Manifest.permission.ACCESS_FINE_LOCATION);
            fixture.wifiAddress("A2:B3:C4:D5:E6:F7");
            List<String> excluded = hostMacAddresses();
            assertFalse(excluded.contains("A2:B3:C4:D5:E6:F7"));
            excluded.add(null);
            assertEquals("A2:B3:C4:D5:E6:F7", DeviceUtils.INSTANCE.getMacAddress(excluded.toArray(new String[0])));
            excluded.add("A2:B3:C4:D5:E6:F7");
            assertEquals("", DeviceUtils.INSTANCE.getMacAddress(excluded.toArray(new String[0])));
            excluded.remove("A2:B3:C4:D5:E6:F7");
            fixture.deny(Manifest.permission.ACCESS_FINE_LOCATION);
            assertEquals("", DeviceUtils.INSTANCE.getMacAddress(excluded.toArray(new String[0])));
            fixture.grant(Manifest.permission.ACCESS_FINE_LOCATION);
            fixture.wifiAddress("02:00:00:00:00:00");
            assertEquals("", DeviceUtils.INSTANCE.getMacAddress(excluded.toArray(new String[0])));
        }
    }

    /** 保留无参属性的正常预期；坏版本的强制空值解包应真实失败。 */
    @Test public void macPropertyReturnsAUsableAddressInsteadOfThrowingBeforeLookup() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.grant(Manifest.permission.ACCESS_WIFI_STATE, Manifest.permission.ACCESS_FINE_LOCATION);
            fixture.wifiAddress("A2:B3:C4:D5:E6:F7");
            String actual = DeviceUtils.INSTANCE.getMacAddress();
            assertNotNull(actual);
            assertTrue(actual.matches("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}"));
            assertFalse("02:00:00:00:00:00".equalsIgnoreCase(actual));
        }
    }

    private static void physicalBuild() {
        ShadowBuild.setFingerprint("catalog/production/release");
        ShadowBuild.setModel("Catalog Phone 27");
        ShadowBuild.setManufacturer("CatalogVendor");
        ShadowBuild.setBrand("catalog-brand");
        ShadowBuild.setDevice("catalog-device");
        ShadowBuild.setProduct("catalog-product");
    }

    private static List<String> hostMacAddresses() throws Exception {
        List<String> addresses = new ArrayList<>();
        for (NetworkInterface network : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            byte[] bytes = network.getHardwareAddress();
            if (bytes == null || bytes.length == 0) continue;
            StringBuilder formatted = new StringBuilder();
            for (byte value : bytes) {
                if (formatted.length() > 0) formatted.append(':');
                formatted.append(String.format(Locale.ROOT, "%02x", value));
            }
            addresses.add(formatted.toString());
            addresses.add(formatted.toString().toUpperCase(Locale.ROOT));
        }
        return addresses;
    }
}
