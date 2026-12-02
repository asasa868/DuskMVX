package com.example.duskmvx.catalog.componentsremaining;

import android.app.Activity;
import android.app.Application;
import com.lzq.dawn.util.components.acivity.ActivityLifecycleImpl;
import com.lzq.dawn.util.components.acivity.OnAppStatusChangedListener;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class, manifest = Config.NONE)
public class LifecycleRemainingApiTest {
    @Test public void publicCompanionAndInstanceFieldKeepTheirDeclaredIdentity() {
        ActivityLifecycleImpl.Companion companion = ActivityLifecycleImpl.Companion;
        ActivityLifecycleImpl lifecycle = ActivityLifecycleImpl.INSTANCE;
        assertNotNull(companion);
        assertEquals("com.lzq.dawn.util.components.acivity.ActivityLifecycleImpl$Companion", companion.getClass().getName());
        assertSame(companion, ActivityLifecycleImpl.Companion);
        assertEquals(ActivityLifecycleImpl.class, lifecycle.getClass());
        assertSame(lifecycle, ActivityLifecycleImpl.INSTANCE);
        assertNotSame(new ActivityLifecycleImpl(), lifecycle);
    }

    /** 直接调用公开接口；框架自动派发生命周期另有独立证明。 */
    @Test public void publicStatusInterfaceDeliversExactActivitiesAndNullableEventsInOrder() {
        Activity foreground = new Activity();
        Activity background = new Activity();
        RecordingStatus recording = new RecordingStatus();
        OnAppStatusChangedListener listener = recording;
        listener.onForeground(foreground);
        listener.onBackground(background);
        listener.onForeground(null);
        listener.onBackground(null);
        assertEquals(Arrays.asList("foreground", "background", "foreground", "background"), recording.events);
        assertEquals(4, recording.activities.size());
        assertSame(foreground, recording.activities.get(0));
        assertSame(background, recording.activities.get(1));
        assertNull(recording.activities.get(2));
        assertNull(recording.activities.get(3));
    }

    private static final class RecordingStatus implements OnAppStatusChangedListener {
        final List<String> events = new ArrayList<>();
        final List<Activity> activities = new ArrayList<>();
        @Override public void onForeground(Activity activity) {
            events.add("foreground");
            activities.add(activity);
        }
        @Override public void onBackground(Activity activity) {
            events.add("background");
            activities.add(activity);
        }
    }
}
