package com.example.duskmvx.quickstart;

import android.app.Dialog;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import com.lzq.dawn.base.view.BaseRootActivity;
import com.lzq.dawn.base.view.BaseRootFragment;
import com.lzq.dawn.util.network.NetworkType;
import com.lzq.dawn.util.network.NetworkUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

/** 核对根UI真实初始化顺序、销毁时弹窗和监听释放、同片段重建的行为。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29, application = QuickStartApplication.class)
public class RootUiLifecycleTest {
    public static final class TraceActivity extends BaseRootActivity {
        final List<String> events = new ArrayList<>();
        @Override public void onCreate(Bundle state) {
            setTheme(androidx.appcompat.R.style.Theme_AppCompat_Light_NoActionBar);
            super.onCreate(state);
        }
        @Override public int getLayoutId() { return 0; }
        @Override protected void onRootContentReady() {
            super.onRootContentReady();
            FrameLayout content = new FrameLayout(this);
            content.setId(0x270011);
            setContentView(content);
            events.add("ready");
        }
        @Override public void initView() { events.add("view"); }
        @Override public void initData() { events.add("data"); }
        @Override public void initRequest() { events.add("request"); }
        @Override public void initObserver() { events.add("observer"); }
    }

    public static final class TraceFragment extends BaseRootFragment {
        final List<String> events = new ArrayList<>();
        private Boolean connected;
        @Override public int getLayoutId() { return android.R.layout.simple_list_item_1; }
        @Override protected void onViewLifecycleCreated(View view, Bundle state) {
            super.onViewLifecycleCreated(view, state);
            assertNotNull(getViewLifecycleOwner());
            events.add("owner");
        }
        @Override public void initView() { events.add("view"); }
        @Override public void initData() { events.add("data"); }
        @Override public void initRequest() { events.add("request"); }
        @Override public void initObserver() { events.add("observer"); }
        @Override public void onConnected(NetworkType type) { connected = true; }
        @Override public void onDisconnected() { connected = false; }
        @Override public Boolean getNetConnected() { return connected; }
    }

    @Test public void activityInitializesInOrderAndReleasesDialogAndNetworkOnDestroy() {
        ActivityController<TraceActivity> controller = Robolectric.buildActivity(TraceActivity.class).setup();
        TraceActivity activity = controller.get();
        Dialog loading = null;
        try {
            assertEquals(Arrays.asList("ready", "view", "data", "request", "observer"), activity.events);
            assertTrue(NetworkUtils.INSTANCE.isRegisteredNetworkStatusChangedListener(activity));
            activity.onConnected(NetworkType.NETWORK_WIFI);
            assertEquals(Boolean.TRUE, activity.getNetConnected());
            activity.onDisconnected();
            assertEquals(Boolean.FALSE, activity.getNetConnected());
            activity.showLoading("销毁时释放");
            loading = ShadowDialog.getLatestDialog();
            assertTrue(loading.isShowing());
        } finally { controller.pause().stop().destroy(); }
        assertNotNull(loading);
        assertFalse(loading.isShowing());
        assertFalse(NetworkUtils.INSTANCE.isRegisteredNetworkStatusChangedListener(activity));
    }

    @Test public void fragmentRecreatesViewInOrderAndReleasesEachViewsDialogAndListener() {
        ActivityController<TraceActivity> controller = Robolectric.buildActivity(TraceActivity.class).setup();
        TraceActivity activity = controller.get();
        TraceFragment fragment = new TraceFragment();
        try {
            activity.getSupportFragmentManager().beginTransaction().add(0x270011, fragment).commitNow();
            assertEquals(Arrays.asList("owner", "view", "data", "request"), fragment.events);
            assertTrue(NetworkUtils.INSTANCE.isRegisteredNetworkStatusChangedListener(fragment));
            View first = fragment.requireView();
            fragment.showLoading("首次视图");
            Dialog loading = ShadowDialog.getLatestDialog();
            assertTrue(loading.isShowing());
            activity.getSupportFragmentManager().beginTransaction().detach(fragment).commitNow();
            assertNull(fragment.getView());
            assertFalse(loading.isShowing());
            assertFalse(NetworkUtils.INSTANCE.isRegisteredNetworkStatusChangedListener(fragment));
            fragment.showLoading("无视图不显示");
            assertFalse(loading.isShowing());
            activity.getSupportFragmentManager().beginTransaction().attach(fragment).commitNow();
            assertNotSame(first, fragment.requireView());
            assertEquals(Arrays.asList("owner", "view", "data", "request", "owner", "view", "data", "request"), fragment.events);
            assertTrue(NetworkUtils.INSTANCE.isRegisteredNetworkStatusChangedListener(fragment));
            fragment.showLoading("重建视图");
            Dialog second = ShadowDialog.getLatestDialog();
            assertTrue(second.isShowing());
            fragment.hideLoading();
            assertFalse(second.isShowing());
        } finally { controller.pause().stop().destroy(); }
        assertNull(fragment.getView());
        assertFalse(NetworkUtils.INSTANCE.isRegisteredNetworkStatusChangedListener(fragment));
    }
}
