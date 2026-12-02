package com.example.duskmvx.catalog.remaining49.viewinsets;

import android.app.Application;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.pm.ApplicationInfo;
import android.view.View;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.test.core.app.ApplicationProvider;
import com.lzq.dawn.util.view.SystemBarInsets;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/**
 * @projectName DuskMVX 私有候选草稿
 * @author DuskMVX 示例
 * @date 2026-11-30T03:23:37+08:00
 * @version 1.0.0
 * @description 通过公开入口核对安全区叠加与双版本门槛，尚未编译和执行。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, application = Application.class)
public class SystemBarInsetsRemaining49DraftTest {
    @Test public void publicObjectHasItsDeclaredTypeAndSingletonIdentity() {
        SystemBarInsets instance = SystemBarInsets.INSTANCE;
        assertNotNull(instance);
        assertSame(SystemBarInsets.class, instance.getClass());
        assertSame(instance, SystemBarInsets.INSTANCE);
    }

    @Test public void sdk35Target35AddsMaxSafeEdgesWithoutAccumulatingOrAddingIme() {
        View view = new View(contextWithTarget(35));
        view.setPadding(2, 4, 6, 8);
        try {
            assertTrue(SystemBarInsets.applyTo(view));
            assertPadding(view, 2, 4, 6, 8);
            WindowInsetsCompat input = new WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(3, 5, 7, 11))
                .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(13, 2, 19, 4))
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(101, 103, 107, 109))
                .build();
            assertEquals(input, ViewCompat.dispatchApplyWindowInsets(view, input));
            assertPadding(view, 15, 9, 25, 19);
            ViewCompat.dispatchApplyWindowInsets(view, input);
            assertPadding(view, 15, 9, 25, 19);
            ViewCompat.dispatchApplyWindowInsets(view, new WindowInsetsCompat.Builder().build());
            assertPadding(view, 2, 4, 6, 8);
        } finally { ViewCompat.setOnApplyWindowInsetsListener(view, null); }
    }

    @Test public void target34PreservesExistingListenerOnSdk35() {
        assertSkippedWithoutReplacingExistingListener(34);
    }

    @Test @Config(sdk = 34)
    public void sdk34PreservesExistingListenerEvenWithTarget35() {
        assertSkippedWithoutReplacingExistingListener(35);
    }

    private static void assertSkippedWithoutReplacingExistingListener(int target) {
        View view = new View(contextWithTarget(target));
        view.setPadding(2, 4, 6, 8);
        int[] callbacks = {0};
        ViewCompat.setOnApplyWindowInsetsListener(view, (root, insets) -> {
            callbacks[0]++;
            root.setPadding(41, 43, 47, 53);
            return insets;
        });
        try {
            assertFalse(SystemBarInsets.applyTo(view));
            assertPadding(view, 2, 4, 6, 8);
            WindowInsetsCompat input = new WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(3, 5, 7, 11)).build();
            ViewCompat.dispatchApplyWindowInsets(view, input);
            assertEquals(1, callbacks[0]);
            assertPadding(view, 41, 43, 47, 53);
        } finally { ViewCompat.setOnApplyWindowInsetsListener(view, null); }
    }

    /** 只复制平台应用信息，不改进程共享目标版本或任何框架私有状态。 */
    private static Context contextWithTarget(int target) {
        Context base = ApplicationProvider.getApplicationContext();
        ApplicationInfo info = new ApplicationInfo(base.getApplicationInfo());
        info.targetSdkVersion = target;
        return new ContextWrapper(base) {
            @Override public ApplicationInfo getApplicationInfo() { return info; }
        };
    }

    private static void assertPadding(View view, int left, int top, int right, int bottom) {
        assertArrayEquals(new int[]{left, top, right, bottom}, new int[]{
            view.getPaddingLeft(), view.getPaddingTop(), view.getPaddingRight(), view.getPaddingBottom()});
    }
}
