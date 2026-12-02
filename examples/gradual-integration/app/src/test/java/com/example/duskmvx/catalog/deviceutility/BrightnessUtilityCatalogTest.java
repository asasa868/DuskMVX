package com.example.duskmvx.catalog.deviceutility;

import android.content.ContentResolver;
import android.database.ContentObserver;
import android.net.Uri;
import android.provider.Settings;
import android.view.Window;
import android.view.WindowManager;
import com.example.duskmvx.catalog.servicenotification.ServiceNotificationApplication;
import com.lzq.dawn.util.device.BrightnessUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowSettings;
import static org.junit.Assert.*;

/**
 * @projectName DuskMVX
 * @author Codex
 * @date 2026-11-30 03:53:10
 * @version 1.0
 * @description 亮度草稿只作用于影子设置及自有窗口，覆盖成功、缺值、返回失败和平台拒绝
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {28, 34}, application = ServiceNotificationApplication.class)
public class BrightnessUtilityCatalogTest {
    /** 自动和手动输入使用平台设置准备，缺值的独立预期为关闭。 */
    @Test public void automaticModeReaderDistinguishesAutomaticManualAndMissing() {
        try (DeviceUtilitySandbox sandbox = new DeviceUtilitySandbox()) {
            sandbox.preserveBrightnessSettings();
            ContentResolver resolver = sandbox.app.getContentResolver();
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC);
            assertTrue(BrightnessUtils.INSTANCE.isAutoBrightnessEnabled());
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            assertFalse(BrightnessUtils.INSTANCE.isAutoBrightnessEnabled());
            Settings.System.putString(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, null);
            assertFalse(BrightnessUtils.INSTANCE.isAutoBrightnessEnabled());
        }
    }

    /** 写入方法的成功与数值通过独立平台读取验证，不用本工具读取器互相背书。 */
    @Test public void automaticModeWriterReturnsSuccessAndWritesBothModeValues() throws Exception {
        try (DeviceUtilitySandbox sandbox = new DeviceUtilitySandbox()) {
            sandbox.preserveBrightnessSettings();
            ContentResolver resolver = sandbox.app.getContentResolver();
            assertTrue(BrightnessUtils.INSTANCE.setAutoBrightnessEnabled(true));
            assertEquals(Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC, Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE));
            assertTrue(BrightnessUtils.INSTANCE.setAutoBrightnessEnabled(false));
            assertEquals(Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL, Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE));
        }
    }

    @Test public void brightnessReaderRetainsFixedValuesAndUsesZeroForMissingSetting() {
        try (DeviceUtilitySandbox sandbox = new DeviceUtilitySandbox()) {
            sandbox.preserveBrightnessSettings();
            ContentResolver resolver = sandbox.app.getContentResolver();
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 173);
            assertEquals(173, BrightnessUtils.INSTANCE.getBrightness());
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 255);
            assertEquals(255, BrightnessUtils.INSTANCE.getBrightness());
            Settings.System.putString(resolver, Settings.System.SCREEN_BRIGHTNESS, null);
            assertEquals(0, BrightnessUtils.INSTANCE.getBrightness());
        }
    }

    /** 相同值避免影子存储自动通知，单独验证工具要求的显式变更通知。 */
    @Test public void brightnessWriterNotifiesEvenWhenValueIsUnchangedAndAcceptsEndpoints() throws Exception {
        try (DeviceUtilitySandbox sandbox = new DeviceUtilitySandbox()) {
            sandbox.preserveBrightnessSettings();
            ContentResolver resolver = sandbox.app.getContentResolver();
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 173);
            Uri expected = Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS);
            List<Uri> observed = new ArrayList<>();
            ContentObserver observer = new ContentObserver(null) {
                @Override public void onChange(boolean selfChange, Uri uri) { observed.add(uri); }
            };
            resolver.registerContentObserver(expected, false, observer);
            sandbox.restoreWith(() -> resolver.unregisterContentObserver(observer));

            assertTrue(BrightnessUtils.INSTANCE.setBrightness(173));
            assertEquals(173, Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS));
            assertEquals(Collections.singletonList(expected), observed);
            assertTrue(BrightnessUtils.INSTANCE.setBrightness(0));
            assertEquals(0, Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS));
            assertTrue(BrightnessUtils.INSTANCE.setBrightness(255));
            assertEquals(255, Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS));
        }
    }

    /** 窗口输入保持在公开允许范围，其他属性不能被亮度更新覆盖。 */
    @Test public void windowWriterNormalizesLegalInputsWithoutChangingOtherAttributes() {
        try (DeviceUtilitySandbox sandbox = new DeviceUtilitySandbox()) {
            Window window = sandbox.createOwnedWindow();
            WindowManager.LayoutParams attributes = window.getAttributes();
            attributes.alpha = 0.73f;
            window.setAttributes(attributes);
            BrightnessUtils.INSTANCE.setWindowBrightness(window, 51);
            assertEquals(0.2f, window.getAttributes().screenBrightness, 0.000001f);
            assertEquals(0.73f, window.getAttributes().alpha, 0.000001f);
            BrightnessUtils.INSTANCE.setWindowBrightness(window, 0);
            assertEquals(0.0f, window.getAttributes().screenBrightness, 0.0f);
            BrightnessUtils.INSTANCE.setWindowBrightness(window, 255);
            assertEquals(1.0f, window.getAttributes().screenBrightness, 0.0f);
        }
    }

    @Test public void windowReaderDistinguishesExplicitBrightnessAndFollowSystem() {
        try (DeviceUtilitySandbox sandbox = new DeviceUtilitySandbox()) {
            sandbox.preserveBrightnessSettings();
            Settings.System.putInt(sandbox.app.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 171);
            Window window = sandbox.createOwnedWindow();
            WindowManager.LayoutParams attributes = window.getAttributes();
            attributes.screenBrightness = 0.6f;
            window.setAttributes(attributes);
            assertEquals(153, BrightnessUtils.INSTANCE.getWindowBrightness(window));
            attributes = window.getAttributes();
            attributes.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
            window.setAttributes(attributes);
            assertEquals(171, BrightnessUtils.INSTANCE.getWindowBrightness(window));
            assertEquals(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE, window.getAttributes().screenBrightness, 0.0f);
        }
    }

    /** 受控平台返回失败，不写入设置；不把该影子当成真实特殊权限认证。 */
    @Test @Config(shadows = RefusingSettingsShadow.class)
    public void refusingPlatformRetainsPreviousValuesAndReturnsFalse() throws Exception {
        try (DeviceUtilitySandbox sandbox = new DeviceUtilitySandbox()) {
            sandbox.preserveBrightnessSettings();
            ContentResolver resolver = sandbox.app.getContentResolver();
            Settings.System.putString(resolver, Settings.System.SCREEN_BRIGHTNESS, "41");
            Settings.System.putString(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, "0");
            assertFalse(BrightnessUtils.INSTANCE.setBrightness(202));
            assertEquals(41, Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS));
            assertFalse(BrightnessUtils.INSTANCE.setAutoBrightnessEnabled(true));
            assertEquals(0, Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE));
        }
    }

    /** 权限拒绝由平台输入产生；正常写入仍由前面的成功用例负责验证。 */
    @Test @Config(shadows = DeniedSettingsShadow.class)
    public void platformSecurityDenialPropagatesWithoutChangingTheStoredValue() throws Exception {
        try (DeviceUtilitySandbox sandbox = new DeviceUtilitySandbox()) {
            sandbox.preserveBrightnessSettings();
            ContentResolver resolver = sandbox.app.getContentResolver();
            Settings.System.putString(resolver, Settings.System.SCREEN_BRIGHTNESS, "41");
            Settings.System.putString(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, "0");
            assertThrows(SecurityException.class, () -> BrightnessUtils.INSTANCE.setBrightness(202));
            assertThrows(SecurityException.class, () -> BrightnessUtils.INSTANCE.setAutoBrightnessEnabled(true));
            assertEquals(41, Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS));
            assertEquals(0, Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE));
        }
    }

    /** 只拒绝平台整型设置写入，不替换被测库、读取结果或清理接口。 */
    @Implements(Settings.System.class)
    public static class RefusingSettingsShadow extends ShadowSettings.ShadowSystem {
        @Implementation protected static boolean putInt(ContentResolver resolver, String name, int value) {
            if (Settings.System.SCREEN_BRIGHTNESS.equals(name) || Settings.System.SCREEN_BRIGHTNESS_MODE.equals(name)) return false;
            return putString(resolver, name, Integer.toString(value));
        }
    }

    /** 模拟平台特殊权限检查拒绝，不向真实设置提供者发起调用。 */
    @Implements(Settings.System.class)
    public static class DeniedSettingsShadow extends ShadowSettings.ShadowSystem {
        @Implementation protected static boolean putInt(ContentResolver resolver, String name, int value) {
            if (Settings.System.SCREEN_BRIGHTNESS.equals(name) || Settings.System.SCREEN_BRIGHTNESS_MODE.equals(name)) throw new SecurityException("受控平台拒绝写入设置");
            return putString(resolver, name, Integer.toString(value));
        }
    }
}
