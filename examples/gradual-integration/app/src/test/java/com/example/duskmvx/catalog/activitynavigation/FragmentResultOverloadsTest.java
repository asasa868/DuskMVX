package com.example.duskmvx.catalog.activitynavigation;

import android.content.Intent;
import android.os.Bundle;
import com.lzq.dawn.util.components.acivity.ActivityUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static com.example.duskmvx.catalog.activitynavigation.NavigationFixture.*;

/** 以公开产物验证片段结果导航的完整重载与独立结果。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = NavigationFixture.NavigationApplication.class)
public class FragmentResultOverloadsTest {
    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasFragmentClassPlainPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, true)) {
            Bundle extras = f.extras();

            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, FirstTarget.class, REQUEST);
            f.assertResult(true, false, true, NONE, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, FirstTarget.class, REQUEST);
            f.assertNoLaunch();
        }

        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle extras = f.extras();

            assertNull(f.fragment.getActivity());
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, FirstTarget.class, REQUEST);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasFragmentClassAnimationPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, true)) {
            Bundle extras = f.extras();

            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, FirstTarget.class, REQUEST, ENTER, EXIT);
            f.assertResult(true, false, true, ANIMATION, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, FirstTarget.class, REQUEST, ENTER, EXIT);
            f.assertNoLaunch();
        }

        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle extras = f.extras();

            assertNull(f.fragment.getActivity());
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, FirstTarget.class, REQUEST, ENTER, EXIT);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasFragmentClassOptionsPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, true)) {
            Bundle extras = f.extras();
            Bundle options = f.options();

            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, FirstTarget.class, REQUEST, options);
            f.assertResult(true, false, true, OPTIONS, REQUEST);

            f.clearLaunches();
            options = null;
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, FirstTarget.class, REQUEST, options);
            f.assertResult(true, false, true, NONE, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, FirstTarget.class, REQUEST, options);
            f.assertNoLaunch();
        }

        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle extras = f.extras();
            Bundle options = f.options();

            assertNull(f.fragment.getActivity());
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, FirstTarget.class, REQUEST, options);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasFragmentPackageClassPlainPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, true)) {
            Bundle extras = f.extras();

            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, f.pkg, f.cls, REQUEST);
            f.assertResult(true, false, true, NONE, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, f.pkg, f.cls, REQUEST);
            f.assertNoLaunch();
        }

        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle extras = f.extras();

            assertNull(f.fragment.getActivity());
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, f.pkg, f.cls, REQUEST);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasFragmentPackageClassAnimationPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, true)) {
            Bundle extras = f.extras();

            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, f.pkg, f.cls, REQUEST, ENTER, EXIT);
            f.assertResult(true, false, true, ANIMATION, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, f.pkg, f.cls, REQUEST, ENTER, EXIT);
            f.assertNoLaunch();
        }

        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle extras = f.extras();

            assertNull(f.fragment.getActivity());
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, f.pkg, f.cls, REQUEST, ENTER, EXIT);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasFragmentPackageClassOptionsPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, true)) {
            Bundle extras = f.extras();
            Bundle options = f.options();

            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, f.pkg, f.cls, REQUEST, options);
            f.assertResult(true, false, true, OPTIONS, REQUEST);

            f.clearLaunches();
            options = null;
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, f.pkg, f.cls, REQUEST, options);
            f.assertResult(true, false, true, NONE, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, f.pkg, f.cls, REQUEST, options);
            f.assertNoLaunch();
        }

        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle extras = f.extras();
            Bundle options = f.options();

            assertNull(f.fragment.getActivity());
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.fragment, f.pkg, f.cls, REQUEST, options);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void fragmentIntentPlainPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, true)) {
            Intent intent = f.intent();

            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, intent, REQUEST);
            f.assertResult(true, true, false, NONE, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, intent, REQUEST);
            f.assertNoLaunch();
        }

        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Intent intent = f.intent();

            assertNull(f.fragment.getActivity());
            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, intent, REQUEST);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void fragmentIntentAnimationPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, true)) {
            Intent intent = f.intent();

            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, intent, REQUEST, ENTER, EXIT);
            f.assertResult(true, true, false, ANIMATION, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, intent, REQUEST, ENTER, EXIT);
            f.assertNoLaunch();
        }

        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Intent intent = f.intent();

            assertNull(f.fragment.getActivity());
            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, intent, REQUEST, ENTER, EXIT);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void fragmentIntentOptionsPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, true)) {
            Intent intent = f.intent();
            Bundle options = f.options();

            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, intent, REQUEST, options);
            f.assertResult(true, true, false, OPTIONS, REQUEST);

            f.clearLaunches();
            options = null;
            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, intent, REQUEST, options);
            f.assertResult(true, true, false, NONE, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, intent, REQUEST, options);
            f.assertNoLaunch();
        }

        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Intent intent = f.intent();
            Bundle options = f.options();

            assertNull(f.fragment.getActivity());
            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, intent, REQUEST, options);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void fragmentClassPlainPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, true)) {

            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, FirstTarget.class, REQUEST);
            f.assertResult(true, false, false, NONE, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, FirstTarget.class, REQUEST);
            f.assertNoLaunch();
        }

        try (NavigationFixture f = new NavigationFixture(false, false)) {

            assertNull(f.fragment.getActivity());
            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, FirstTarget.class, REQUEST);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void fragmentClassAnimationPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, true)) {

            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, FirstTarget.class, REQUEST, ENTER, EXIT);
            f.assertResult(true, false, false, ANIMATION, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, FirstTarget.class, REQUEST, ENTER, EXIT);
            f.assertNoLaunch();
        }

        try (NavigationFixture f = new NavigationFixture(false, false)) {

            assertNull(f.fragment.getActivity());
            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, FirstTarget.class, REQUEST, ENTER, EXIT);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void fragmentClassOptionsPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, true)) {
            Bundle options = f.options();

            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, FirstTarget.class, REQUEST, options);
            f.assertResult(true, false, false, OPTIONS, REQUEST);

            f.clearLaunches();
            options = null;
            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, FirstTarget.class, REQUEST, options);
            f.assertResult(true, false, false, NONE, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, FirstTarget.class, REQUEST, options);
            f.assertNoLaunch();
        }

        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle options = f.options();

            assertNull(f.fragment.getActivity());
            ActivityUtils.INSTANCE.startActivityForResult(f.fragment, FirstTarget.class, REQUEST, options);
            f.assertNoLaunch();
        }
    }
}
