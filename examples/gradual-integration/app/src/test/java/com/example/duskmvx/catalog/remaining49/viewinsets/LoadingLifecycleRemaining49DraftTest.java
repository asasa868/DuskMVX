package com.example.duskmvx.catalog.remaining49.viewinsets;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import com.lzq.dawn.view.DawnLoadingView;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import static org.junit.Assert.*;

/**
 * @projectName DuskMVX 私有候选草稿
 * @author DuskMVX 示例
 * @date 2026-11-30T03:23:37+08:00
 * @version 1.0.0
 * @description 由布局展开与容器移除派发受保护生命周期，观察真实平台调度边界，尚未编译和执行。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29, application = Application.class)
@LooperMode(LooperMode.Mode.PAUSED)
public class LoadingLifecycleRemaining49DraftTest {
    @Test public void inflationSchedulesRealCallbackAndAttachedRemovalCancelsThatSameCallback() throws Exception {
        ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup().visible();
        Activity activity = controller.get();
        FrameLayout container = new FrameLayout(activity);
        activity.setContentView(container);
        SchedulingProbe view = null;
        try {
            view = inflateProbe(activity, container, true, 137);
            assertEquals(1, view.scheduledCount);
            assertEquals(137L, view.lastDelay);
            assertEquals("延迟", view.lastRoute);
            Runnable originalCallback = view.lastPosted;
            assertNotNull(originalCallback);
            container.addView(view);
            assertTrue(view.isAttachedToWindow());
            assertEquals(View.VISIBLE, view.getVisibility());
            view.removed.clear();
            container.removeView(view);
            assertFalse(view.isAttachedToWindow());
            assertTrue(view.removed.contains(originalCallback));
            assertEquals(View.VISIBLE, view.getVisibility());
        } finally {
            if (view != null) view.setVisibility(View.GONE);
            container.removeAllViews();
            controller.pause().stop().destroy();
        }
    }

    @Test public void goneInflationDoesNotScheduleTheLoadingCallback() throws Exception {
        ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup().visible();
        Activity activity = controller.get();
        FrameLayout container = new FrameLayout(activity);
        activity.setContentView(container);
        SchedulingProbe view = null;
        try {
            view = inflateProbe(activity, container, false, 137);
            assertEquals(View.GONE, view.getVisibility());
            assertEquals(0, view.scheduledCount);
            assertNull(view.lastPosted);
        } finally {
            if (view != null) view.setVisibility(View.GONE);
            container.removeAllViews();
            controller.pause().stop().destroy();
        }
    }

    @Test public void zeroDelayInflationUsesImmediatePlatformPosting() throws Exception {
        ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup().visible();
        Activity activity = controller.get();
        FrameLayout container = new FrameLayout(activity);
        activity.setContentView(container);
        SchedulingProbe view = null;
        try {
            view = inflateProbe(activity, container, true, 0);
            assertEquals(1, view.scheduledCount);
            assertEquals(0L, view.lastDelay);
            assertEquals("立即", view.lastRoute);
            assertNotNull(view.lastPosted);
        } finally {
            if (view != null) view.setVisibility(View.GONE);
            container.removeAllViews();
            controller.pause().stop().destroy();
        }
    }

    private static SchedulingProbe inflateProbe(Context context, FrameLayout parent, boolean visible, int delay)
        throws Exception {
        LayoutInflater inflater = LayoutInflater.from(context).cloneInContext(context);
        inflater.setFactory2(new LayoutInflater.Factory2() {
            @Override public View onCreateView(View owner, String name, Context childContext, AttributeSet attrs) {
                if (!"remaining49-loading".equals(name)) return null;
                SchedulingProbe probe = new SchedulingProbe(childContext, attrs);
                probe.setDelay(delay);
                if (!visible) probe.setVisibility(View.GONE);
                probe.armed = true;
                return probe;
            }
            @Override public View onCreateView(String name, Context childContext, AttributeSet attrs) {
                return onCreateView(null, name, childContext, attrs);
            }
        });
        int layout = context.getResources().getIdentifier(
            "remaining49_lifecycle_loading", "layout", context.getPackageName());
        assertTrue("采用草稿时必须同步加入真实布局资源", layout != 0);
        return (SchedulingProbe) inflater.inflate(layout, parent, false);
    }

    /** 仅旁观并转发平台公开调度，不重写待测生命周期，也不读取或修改框架私有成员。 */
    public static final class SchedulingProbe extends DawnLoadingView {
        boolean armed;
        int scheduledCount;
        long lastDelay = -1;
        String lastRoute;
        Runnable lastPosted;
        final List<Runnable> removed = new ArrayList<>();

        public SchedulingProbe(Context context, AttributeSet attrs) { super(context, attrs); }

        @Override public boolean postDelayed(Runnable action, long delayMillis) {
            if (armed) record(action, delayMillis, "延迟");
            return super.postDelayed(action, delayMillis);
        }
        @Override public boolean post(Runnable action) {
            if (armed) record(action, 0L, "立即");
            return super.post(action);
        }
        @Override public boolean removeCallbacks(Runnable action) {
            if (armed) removed.add(action);
            return super.removeCallbacks(action);
        }
        private void record(Runnable action, long delayMillis, String route) {
            scheduledCount++;
            lastPosted = action;
            lastDelay = delayMillis;
            lastRoute = route;
        }
    }
}
