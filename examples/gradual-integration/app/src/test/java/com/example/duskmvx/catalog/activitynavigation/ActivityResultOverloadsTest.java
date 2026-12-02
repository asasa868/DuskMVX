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

/** 以公开产物验证活动结果导航的完整重载与独立结果。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = NavigationFixture.NavigationApplication.class)
public class ActivityResultOverloadsTest {
    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void activityIntentPlainPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Intent intent = f.intent();

            ActivityUtils.INSTANCE.startActivityForResult(f.host, intent, REQUEST);
            f.assertResult(false, true, false, NONE, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(f.host, intent, REQUEST);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void activityIntentAnimationPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Intent intent = f.intent();

            ActivityUtils.INSTANCE.startActivityForResult(f.host, intent, REQUEST, ENTER, EXIT);
            f.assertResult(false, true, false, ANIMATION, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(f.host, intent, REQUEST, ENTER, EXIT);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void activityIntentOptionsPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Intent intent = f.intent();
            Bundle options = f.options();

            ActivityUtils.INSTANCE.startActivityForResult(f.host, intent, REQUEST, options);
            f.assertResult(false, true, false, OPTIONS, REQUEST);

            f.clearLaunches();
            options = null;
            ActivityUtils.INSTANCE.startActivityForResult(f.host, intent, REQUEST, options);
            f.assertResult(false, true, false, NONE, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(f.host, intent, REQUEST, options);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void activityClassPlainPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {

            ActivityUtils.INSTANCE.startActivityForResult(f.host, FirstTarget.class, REQUEST);
            f.assertResult(false, false, false, NONE, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(f.host, FirstTarget.class, REQUEST);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void activityClassAnimationPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {

            ActivityUtils.INSTANCE.startActivityForResult(f.host, FirstTarget.class, REQUEST, ENTER, EXIT);
            f.assertResult(false, false, false, ANIMATION, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(f.host, FirstTarget.class, REQUEST, ENTER, EXIT);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void activityClassOptionsPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle options = f.options();

            ActivityUtils.INSTANCE.startActivityForResult(f.host, FirstTarget.class, REQUEST, options);
            f.assertResult(false, false, false, OPTIONS, REQUEST);

            f.clearLaunches();
            options = null;
            ActivityUtils.INSTANCE.startActivityForResult(f.host, FirstTarget.class, REQUEST, options);
            f.assertResult(false, false, false, NONE, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(f.host, FirstTarget.class, REQUEST, options);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasActivityClassPlainPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle extras = f.extras();

            ActivityUtils.INSTANCE.startActivityForResult(extras, f.host, FirstTarget.class, REQUEST);
            f.assertResult(false, false, true, NONE, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.host, FirstTarget.class, REQUEST);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasActivityClassAnimationPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle extras = f.extras();

            ActivityUtils.INSTANCE.startActivityForResult(extras, f.host, FirstTarget.class, REQUEST, ENTER, EXIT);
            f.assertResult(false, false, true, ANIMATION, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.host, FirstTarget.class, REQUEST, ENTER, EXIT);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasActivityClassOptionsPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle extras = f.extras();
            Bundle options = f.options();

            ActivityUtils.INSTANCE.startActivityForResult(extras, f.host, FirstTarget.class, REQUEST, options);
            f.assertResult(false, false, true, OPTIONS, REQUEST);

            f.clearLaunches();
            options = null;
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.host, FirstTarget.class, REQUEST, options);
            f.assertResult(false, false, true, NONE, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.host, FirstTarget.class, REQUEST, options);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasActivityPackageClassPlainPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle extras = f.extras();

            ActivityUtils.INSTANCE.startActivityForResult(extras, f.host, f.pkg, f.cls, REQUEST);
            f.assertResult(false, false, true, NONE, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.host, f.pkg, f.cls, REQUEST);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasActivityPackageClassAnimationPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle extras = f.extras();

            ActivityUtils.INSTANCE.startActivityForResult(extras, f.host, f.pkg, f.cls, REQUEST, ENTER, EXIT);
            f.assertResult(false, false, true, ANIMATION, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.host, f.pkg, f.cls, REQUEST, ENTER, EXIT);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasActivityPackageClassOptionsPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle extras = f.extras();
            Bundle options = f.options();

            ActivityUtils.INSTANCE.startActivityForResult(extras, f.host, f.pkg, f.cls, REQUEST, options);
            f.assertResult(false, false, true, OPTIONS, REQUEST);

            f.clearLaunches();
            options = null;
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.host, f.pkg, f.cls, REQUEST, options);
            f.assertResult(false, false, true, NONE, REQUEST);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivityForResult(extras, f.host, f.pkg, f.cls, REQUEST, options);
            f.assertNoLaunch();
        }
    }
}
