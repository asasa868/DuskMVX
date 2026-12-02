package com.example.duskmvx.catalog.deviceutility;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.view.Window;
import android.view.WindowManager;
import com.example.duskmvx.catalog.servicenotification.ServiceNotificationFixture;
import java.util.ArrayDeque;
import java.util.Deque;
import org.robolectric.Robolectric;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;

/**
 * @projectName DuskMVX
 * @author Codex
 * @date 2026-11-30 03:53:10
 * @version 1.0
 * @description 仅供待采用消费者草稿复用既有初始化，逆序清理本次拥有的影子资源
 */
final class DeviceUtilitySandbox implements AutoCloseable {
    final Application app;
    private final ServiceNotificationFixture initialization;
    private final Deque<Runnable> restoration = new ArrayDeque<>();
    private boolean closed;

    DeviceUtilitySandbox() {
        initialization = new ServiceNotificationFixture();
        app = initialization.getApp();
    }

    /** 只登记恢复动作，不向被测工具注入返回值或预期结果。 */
    void restoreWith(Runnable action) { restoration.push(action); }

    /** 仅修改虚拟机影子设置，原值为空也按原样恢复。 */
    void preserveBrightnessSettings() {
        for (String key : new String[] {Settings.System.SCREEN_BRIGHTNESS, Settings.System.SCREEN_BRIGHTNESS_MODE}) {
            String previous = Settings.System.getString(app.getContentResolver(), key);
            restoreWith(() -> Settings.System.putString(app.getContentResolver(), key, previous));
        }
    }

    void grantVibrationPermission() {
        int previous = app.checkSelfPermission(Manifest.permission.VIBRATE);
        restoreWith(() -> {
            if (previous == PackageManager.PERMISSION_GRANTED) Shadows.shadowOf(app).grantPermissions(Manifest.permission.VIBRATE);
            else Shadows.shadowOf(app).denyPermissions(Manifest.permission.VIBRATE);
        });
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.VIBRATE);
    }

    /** 窗口属于本测试，先恢复属性再销毁，不接管原有界面。 */
    Window createOwnedWindow() {
        ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class);
        restoreWith(() -> controller.pause().stop().destroy());
        controller.setup();
        Window window = controller.get().getWindow();
        WindowManager.LayoutParams previous = new WindowManager.LayoutParams();
        previous.copyFrom(window.getAttributes());
        restoreWith(() -> window.setAttributes(previous));
        return window;
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        AssertionError failure = new AssertionError("设备工具草稿清理失败");
        while (!restoration.isEmpty()) {
            try { restoration.pop().run(); } catch (Throwable problem) { failure.addSuppressed(problem); }
        }
        try { initialization.close(); } catch (Throwable problem) { failure.addSuppressed(problem); }
        if (failure.getSuppressed().length != 0) throw failure;
    }
}
