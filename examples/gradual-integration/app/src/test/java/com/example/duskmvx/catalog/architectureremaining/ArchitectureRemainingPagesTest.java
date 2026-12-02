package com.example.duskmvx.catalog.architectureremaining;

import android.app.Dialog;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.test.core.app.ApplicationProvider;
import com.example.duskmvx.gradual.ExistingApplication;
import com.example.duskmvx.catalog.architectureremaining.ArchitectureRemainingBridge.Binding;
import com.example.duskmvx.catalog.architectureremaining.ArchitectureRemainingBridge.MvvmActivity;
import com.example.duskmvx.catalog.architectureremaining.ArchitectureRemainingBridge.MvvmFragment;
import com.example.duskmvx.catalog.architectureremaining.ArchitectureRemainingBridge.OwnedEvent;
import com.example.duskmvx.catalog.architectureremaining.ArchitectureRemainingBridge.RootActivity;
import com.example.duskmvx.catalog.architectureremaining.ArchitectureRemainingBridge.RootFragment;
import com.lzq.dawn.base.RegisterEventBus;
import com.lzq.dawn.base.state.BaseViewState;
import com.lzq.dawn.base.view.BaseRootActivity;
import com.lzq.dawn.base.view.BaseRootFragment;
import com.lzq.dawn.mvvm.v.BaseMvvmActivity;
import com.lzq.dawn.mvvm.v.BaseMvvmFragment;
import com.lzq.dawn.tools.EventBusUtils;
import com.lzq.dawn.util.network.NetworkUtils;
import java.util.Arrays;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** 直接受保护桥的单位契约与真实控制器/片段事务分别断言；不把 Class token 当构造调用。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29, application = ExistingApplication.class)
public class ArchitectureRemainingPagesTest {
    @Test public void publicRootAndMvvmConstructorsAreCalledByRealExternalSubclassInstances() {
        RootActivity rootActivity = new RootActivity();
        RootFragment rootFragment = new RootFragment();
        MvvmActivity mvvmActivity = new MvvmActivity();
        MvvmFragment mvvmFragment = new MvvmFragment();

        assertTrue(rootActivity instanceof BaseRootActivity);
        assertTrue(rootFragment instanceof BaseRootFragment);
        assertTrue(mvvmActivity instanceof BaseMvvmActivity);
        assertTrue(mvvmFragment instanceof BaseMvvmFragment);
        assertEquals(0, mvvmActivity.bindingCreations);
        assertEquals(0, mvvmFragment.bindingCreations);
    }

    @Test public void attachedRootActivityDirectCreateAndDestroyReleaseTheirRegistrations() {
        ActivityController<RootActivity> controller = Robolectric.buildActivity(RootActivity.class);
        RootActivity activity = controller.get();
        boolean entered = false;
        try {
            entered = true;
            activity.onCreate(null);
            assertEquals(Arrays.asList("ready", "view", "data", "request", "observer"), activity.events);
            assertTrue(NetworkUtils.INSTANCE.isRegisteredNetworkStatusChangedListener(activity));
            assertTrue(EventBusUtils.INSTANCE.isRegistered(activity));
            activity.defaultRootHookForConsumer();
            assertEquals(1, activity.defaultHookCompletions);
            assertEquals(Arrays.asList("ready", "view", "data", "request", "observer"), activity.events);
        } finally {
            if (entered) activity.onDestroy();
        }
        assertFalse(NetworkUtils.INSTANCE.isRegisteredNetworkStatusChangedListener(activity));
        assertFalse(EventBusUtils.INSTANCE.isRegistered(activity));
    }

    @Test public void normalRootLifecycleUsesTheAnnotationAndHideLoadingDismissesTheRealDialog() {
        ActivityController<RootActivity> controller = Robolectric.buildActivity(RootActivity.class).setup();
        RootActivity activity = controller.get();
        BaseRootActivity root = activity;
        Dialog dialog = null;
        try {
            RegisterEventBus annotation = RootActivity.class.getAnnotation(RegisterEventBus.class);
            assertNotNull(annotation);
            assertTrue(EventBusUtils.INSTANCE.isRegistered(activity));
            EventBusUtils.INSTANCE.postEvent(new OwnedEvent(31));
            assertEquals(Arrays.asList(31), activity.received);
            root.showLoading("owned-root-dialog");
            dialog = ShadowDialog.getLatestDialog();
            assertNotNull(dialog);
            assertTrue(dialog.isShowing());
            root.hideLoading();
            assertFalse(dialog.isShowing());
        } finally { controller.pause().stop().destroy(); drainMain(); }
        assertFalse(EventBusUtils.INSTANCE.isRegistered(activity));
        assertFalse(NetworkUtils.INSTANCE.isRegisteredNetworkStatusChangedListener(activity));
        EventBusUtils.INSTANCE.postEvent(new OwnedEvent(32));
        assertEquals(Arrays.asList(31), activity.received);
        assertNotNull(dialog);
        assertFalse(dialog.isShowing());
    }

    @Test public void directRootFragmentCallbacksInflateInitializeAndReleaseEachOwnedRegistration() {
        RootFragment fragment = new RootFragment();
        LayoutInflater inflater = LayoutInflater.from(ApplicationProvider.getApplicationContext());
        View view = fragment.onCreateView(inflater, null, null);
        assertNotNull(view);
        assertEquals(android.R.id.text1, view.getId());
        try {
            fragment.onViewCreated(view, null);
            assertEquals(Arrays.asList("owner-hook", "view", "data", "request"), fragment.events);
            assertTrue(NetworkUtils.INSTANCE.isRegisteredNetworkStatusChangedListener(fragment));
            assertTrue(EventBusUtils.INSTANCE.isRegistered(fragment));
            fragment.defaultViewHookForConsumer(view, null);
            assertEquals(1, fragment.defaultHookCompletions);
            assertEquals(Arrays.asList("owner-hook", "view", "data", "request"), fragment.events);
            EventBusUtils.INSTANCE.postEvent(new OwnedEvent(41));
            assertEquals(Arrays.asList(41), fragment.received);
        } finally {
            try { fragment.onDestroyView(); } finally { fragment.onDestroy(); }
        }
        assertFalse(NetworkUtils.INSTANCE.isRegisteredNetworkStatusChangedListener(fragment));
        assertFalse(EventBusUtils.INSTANCE.isRegistered(fragment));
        EventBusUtils.INSTANCE.postEvent(new OwnedEvent(42));
        assertEquals(Arrays.asList(41), fragment.received);
    }

    @Test public void attachedMvvmActivityDirectCreateCallsLibraryAndKeepsBindingModelIdentity() {
        ActivityController<MvvmActivity> controller = Robolectric.buildActivity(MvvmActivity.class);
        MvvmActivity activity = controller.get();
        boolean entered = false;
        try {
            entered = true;
            activity.onCreate(null);
            Binding binding = activity.bindingForConsumer();
            assertSame(activity.model, activity.modelForConsumer());
            assertSame(binding, activity.bindingForConsumer());
            assertEquals(1, activity.bindingCreations);
            assertEquals("activity-root", binding.text.getText().toString());
            ViewGroup content = activity.findViewById(android.R.id.content);
            assertSame(binding.getRoot(), content.getChildAt(0));
            assertTrue(activity.model.getViewState().hasObservers());
        } finally {
            // 这是直接回调单位契约，显式清理自身观察者；真实销毁自动清理另有下一个测试。
            activity.model.getViewState().removeObservers(activity);
            if (entered) activity.onDestroy();
        }
        assertFalse(activity.model.getViewState().hasObservers());
        assertFalse(NetworkUtils.INSTANCE.isRegisteredNetworkStatusChangedListener(activity));
    }

    @Test public void normalMvvmActivityLifecycleRemovesObservationWhenDestroyed() {
        ActivityController<MvvmActivity> controller = Robolectric.buildActivity(MvvmActivity.class).setup();
        MvvmActivity activity = controller.get();
        try {
            assertTrue(activity.model.getViewState().hasActiveObservers());
            assertSame(activity.model, activity.modelForConsumer());
            assertSame(activity.bindingForConsumer().getRoot(),
                    ((ViewGroup) activity.findViewById(android.R.id.content)).getChildAt(0));
        } finally { controller.pause().stop().destroy(); drainMain(); }
        assertFalse(activity.model.getViewState().hasObservers());
        assertFalse(NetworkUtils.INSTANCE.isRegisteredNetworkStatusChangedListener(activity));
    }

    @Test public void attachedCreatedFragmentDirectInflationReleasesBindingAndKeepsItsLazyModel() {
        ActivityController<FragmentActivity> controller = Robolectric.buildActivity(FragmentActivity.class).setup();
        FragmentActivity activity = controller.get();
        MvvmFragment fragment = new MvvmFragment();
        try {
            activity.getSupportFragmentManager().beginTransaction().add(fragment, "direct-mvvm-binding")
                    .setMaxLifecycle(fragment, Lifecycle.State.CREATED).commitNow();
            assertNull(fragment.getView());
            View view = fragment.inflateForConsumer(LayoutInflater.from(activity), null, null);
            Binding first = fragment.bindingForConsumer();
            assertSame(first.getRoot(), view);
            assertSame(fragment.model, fragment.modelForConsumer());
            assertEquals(1, fragment.bindingCreations);
            fragment.releaseBindingForConsumer();
            assertThrows(IllegalStateException.class, fragment::bindingForConsumer);
            assertSame(fragment.model, fragment.modelForConsumer());
            assertFalse(fragment.model.getViewState().hasObservers());
        } finally { controller.pause().stop().destroy(); drainMain(); }
    }

    @Test public void explicitMvvmFragmentHookObservesOnlyTheActualCurrentViewOwner() {
        ActivityController<RootActivity> controller = Robolectric.buildActivity(RootActivity.class).setup();
        RootActivity activity = controller.get();
        MvvmFragment fragment = new MvvmFragment();
        try {
            activity.getSupportFragmentManager().beginTransaction()
                    .add(ArchitectureRemainingBridge.ROOT_CONTAINER, fragment, "owned-mvvm-hook").commitNow();
            LifecycleOwner firstOwner = fragment.getViewLifecycleOwner();
            Binding first = fragment.bindingForConsumer();
            assertEquals(1, fragment.deferredHooks);
            assertFalse(fragment.model.getViewState().hasObservers());
            fragment.beginObservationForConsumer();
            assertTrue(fragment.model.getViewState().hasActiveObservers());
            assertSame(fragment.model, fragment.modelForConsumer());
            assertThrows(IllegalStateException.class, fragment::beginObservationForConsumer);
            activity.getSupportFragmentManager().beginTransaction().detach(fragment).commitNow();
            assertEquals(Lifecycle.State.DESTROYED, firstOwner.getLifecycle().getCurrentState());
            assertFalse(fragment.model.getViewState().hasObservers());
            assertThrows(IllegalStateException.class, fragment::bindingForConsumer);
            fragment.model.getViewState().setValue(BaseViewState.Success.INSTANCE);
            activity.getSupportFragmentManager().beginTransaction().attach(fragment).commitNow();
            assertNotSame(first, fragment.bindingForConsumer());
            assertEquals(2, fragment.bindingCreations);
            assertEquals(2, fragment.deferredHooks);
            fragment.beginObservationForConsumer();
            assertTrue(fragment.model.getViewState().hasActiveObservers());
            assertSame(fragment.model, fragment.modelForConsumer());
            activity.getSupportFragmentManager().beginTransaction().remove(fragment).commitNow();
            assertFalse(fragment.model.getViewState().hasObservers());
            assertFalse(NetworkUtils.INSTANCE.isRegisteredNetworkStatusChangedListener(fragment));
        } finally { controller.pause().stop().destroy(); drainMain(); }
    }

    private static void drainMain() {
        for (int i = 0; i < 8; i++) shadowOf(Looper.getMainLooper()).idle();
    }
}
