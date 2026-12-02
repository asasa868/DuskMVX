package com.example.duskmvx.catalog.componentextras;

import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import com.lzq.dawn.DawnBridge;
import com.lzq.dawn.util.components.acivity.ActivityUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/**
 * @projectName DuskMVX
 * @author Lzq
 * @date 2026/11/30 01:45:00
 * @version 1.0.0
 * @description 外部消费者逐重载验证共享元素顺序、目标、负载和请求码。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class SharedElementNavigationCatalogTest {
    public static class RecordingActivity extends FragmentActivity {
        final List<Intent> intents = new ArrayList<>();
        final List<Integer> requests = new ArrayList<>();
        final List<Bundle> options = new ArrayList<>();
        @Override public void startActivityForResult(Intent intent, int requestCode, Bundle bundle) {
            intents.add(intent); requests.add(requestCode); options.add(bundle);
        }
    }
    public static class RecordingFragment extends Fragment {
        @Override public void startActivityForResult(Intent intent, int requestCode, Bundle options) {
            ((RecordingActivity) requireActivity()).startActivityForResult(intent, requestCode, options);
        }
    }
    private static final class Fixture implements AutoCloseable {
        final Application app = RuntimeEnvironment.getApplication();
        final ActivityController<RecordingActivity> controller = Robolectric.buildActivity(RecordingActivity.class);
        final RecordingActivity host = controller.get();
        final RecordingFragment fragment = new RecordingFragment();
        final String pkg = app.getPackageName();
        final String cls = RecordingActivity.class.getName();
        final View image = new View(host);
        final View title = new View(host);
        Fixture() {
            DawnBridge.INSTANCE.init(app, true);
            host.getWindow().requestFeature(Window.FEATURE_ACTIVITY_TRANSITIONS);
            controller.setup();
            host.getSupportFragmentManager().beginTransaction().add(fragment, "shared-element").commitNow();
            image.setTransitionName("catalog-image"); title.setTransitionName("catalog-title");
            host.addContentView(image, new FrameLayout.LayoutParams(20, 20));
            host.addContentView(title, new FrameLayout.LayoutParams(20, 20));
            Intent intent = new Intent().setComponent(new ComponentName(pkg, cls));
            ResolveInfo resolved = new ResolveInfo();
            resolved.activityInfo = new ActivityInfo();
            resolved.activityInfo.packageName = pkg; resolved.activityInfo.name = cls;
            resolved.activityInfo.applicationInfo = app.getApplicationInfo();
            resolved.activityInfo.enabled = true; resolved.activityInfo.exported = true;
            resolved.isDefault = true; resolved.filter = new IntentFilter();
            resolved.filter.addCategory(Intent.CATEGORY_DEFAULT);
            Shadows.shadowOf(app.getPackageManager()).addResolveInfoForIntent(intent, resolved);
        }
        Intent intent() { return new Intent().setComponent(new ComponentName(pkg, cls)); }
        Bundle extras() { Bundle result = new Bundle(); result.putString("catalog.payload", "fixed-payload"); result.putInt("catalog.count", 37); return result; }
        void assertLaunch(int requestCode, boolean extras) {
            assertEquals(1, host.intents.size());
            assertEquals(new ComponentName(pkg, cls), host.intents.get(0).getComponent());
            assertEquals(requestCode, host.requests.get(0).intValue());
            Bundle options = host.options.get(0);
            assertNotNull(options);
            assertEquals(5, options.getInt("android:activity.animType"));
            assertEquals(Arrays.asList("catalog-image", "catalog-title"), options.getStringArrayList("android:activity.sharedElementNames"));
            if (extras) {
                assertEquals("fixed-payload", host.intents.get(0).getStringExtra("catalog.payload"));
                assertEquals(37, host.intents.get(0).getIntExtra("catalog.count", -1));
                assertEquals(2, host.intents.get(0).getExtras().size());
            } else { assertNull(host.intents.get(0).getExtras()); }
        }
        @Override public void close() { controller.pause().stop().destroy(); }
    }

    @Test public void activityIntentKeepsSharedNamesAndArguments() {
        try (Fixture f = new Fixture()) {
            ActivityUtils.INSTANCE.startActivity(f.host, f.intent(), f.image, f.title);
            f.assertLaunch(-1, false);
        }
    }

    @Test public void activityClassKeepsSharedNamesAndArguments() {
        try (Fixture f = new Fixture()) {
            ActivityUtils.INSTANCE.startActivity(f.host, RecordingActivity.class, f.image, f.title);
            f.assertLaunch(-1, false);
        }
    }

    @Test public void activityPackageClassKeepsSharedNamesAndArguments() {
        try (Fixture f = new Fixture()) {
            ActivityUtils.INSTANCE.startActivity(f.host, f.pkg, f.cls, f.image, f.title);
            f.assertLaunch(-1, false);
        }
    }

    @Test public void extrasActivityClassKeepsSharedNamesAndArguments() {
        try (Fixture f = new Fixture()) {
            ActivityUtils.INSTANCE.startActivity(f.extras(), f.host, RecordingActivity.class, f.image, f.title);
            f.assertLaunch(-1, true);
        }
    }

    @Test public void extrasActivityPackageClassKeepsSharedNamesAndArguments() {
        try (Fixture f = new Fixture()) {
            ActivityUtils.INSTANCE.startActivity(f.extras(), f.host, f.pkg, f.cls, f.image, f.title);
            f.assertLaunch(-1, true);
        }
    }

    @Test public void resultActivityIntentKeepsSharedNamesAndArguments() {
        try (Fixture f = new Fixture()) {
            ActivityUtils.INSTANCE.startActivityForResult(f.host, f.intent(), 713, f.image, f.title);
            f.assertLaunch(713, false);
        }
    }

    @Test public void resultActivityClassKeepsSharedNamesAndArguments() {
        try (Fixture f = new Fixture()) {
            ActivityUtils.INSTANCE.startActivityForResult(f.host, RecordingActivity.class, 713, f.image, f.title);
            f.assertLaunch(713, false);
        }
    }

    @Test public void resultExtrasActivityClassKeepsSharedNamesAndArguments() {
        try (Fixture f = new Fixture()) {
            ActivityUtils.INSTANCE.startActivityForResult(f.extras(), f.host, RecordingActivity.class, 713, f.image, f.title);
            f.assertLaunch(713, true);
        }
    }

    @Test public void resultExtrasActivityPackageClassKeepsSharedNamesAndArguments() {
        try (Fixture f = new Fixture()) {
            ActivityUtils.INSTANCE.startActivityForResult(f.extras(), f.host, f.pkg, f.cls, 713, f.image, f.title);
            f.assertLaunch(713, true);
        }
    }

    @Test public void resultFragmentIntentKeepsSharedNamesAndArguments() {
        try (Fixture f = new Fixture()) {
            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, f.intent(), 713, f.image, f.title);
            f.assertLaunch(713, false);
        }
    }

    @Test public void resultFragmentClassKeepsSharedNamesAndArguments() {
        try (Fixture f = new Fixture()) {
            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, RecordingActivity.class, 713, f.image, f.title);
            f.assertLaunch(713, false);
        }
    }

    @Test public void resultExtrasFragmentClassKeepsSharedNamesAndArguments() {
        try (Fixture f = new Fixture()) {
            ActivityUtils.INSTANCE.startActivityForResult(f.extras(), f.fragment, RecordingActivity.class, 713, f.image, f.title);
            f.assertLaunch(713, true);
        }
    }

    @Test public void resultExtrasFragmentPackageClassKeepsSharedNamesAndArguments() {
        try (Fixture f = new Fixture()) {
            ActivityUtils.INSTANCE.startActivityForResult(f.extras(), f.fragment, f.pkg, f.cls, 713, f.image, f.title);
            f.assertLaunch(713, true);
        }
    }
}
