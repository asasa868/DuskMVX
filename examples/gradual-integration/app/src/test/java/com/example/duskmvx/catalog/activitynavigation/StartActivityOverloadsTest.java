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

/** 以公开产物验证普通活动导航的完整重载与独立结果。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = NavigationFixture.NavigationApplication.class)
public class StartActivityOverloadsTest {
    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void activityIntentPlainPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Intent intent = f.intent();

            ActivityUtils.INSTANCE.startActivity(f.host, intent);
            f.assertSingle(false, true, false, NONE);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivity(f.host, intent);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void activityIntentAnimationPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Intent intent = f.intent();

            ActivityUtils.INSTANCE.startActivity(f.host, intent, ENTER, EXIT);
            f.assertSingle(false, true, false, ANIMATION);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivity(f.host, intent, ENTER, EXIT);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void activityIntentOptionsPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Intent intent = f.intent();
            Bundle options = f.options();

            ActivityUtils.INSTANCE.startActivity(f.host, intent, options);
            f.assertSingle(false, true, false, OPTIONS);

            f.clearLaunches();
            options = null;
            ActivityUtils.INSTANCE.startActivity(f.host, intent, options);
            f.assertSingle(false, true, false, NONE);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivity(f.host, intent, options);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void activityClassPlainPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {

            ActivityUtils.INSTANCE.startActivity(f.host, FirstTarget.class);
            f.assertSingle(false, false, false, NONE);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivity(f.host, FirstTarget.class);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void activityClassAnimationPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {

            ActivityUtils.INSTANCE.startActivity(f.host, FirstTarget.class, ENTER, EXIT);
            f.assertSingle(false, false, false, ANIMATION);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivity(f.host, FirstTarget.class, ENTER, EXIT);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void activityClassOptionsPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle options = f.options();

            ActivityUtils.INSTANCE.startActivity(f.host, FirstTarget.class, options);
            f.assertSingle(false, false, false, OPTIONS);

            f.clearLaunches();
            options = null;
            ActivityUtils.INSTANCE.startActivity(f.host, FirstTarget.class, options);
            f.assertSingle(false, false, false, NONE);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivity(f.host, FirstTarget.class, options);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void activityPackageClassPlainPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {

            ActivityUtils.INSTANCE.startActivity(f.host, f.pkg, f.cls);
            f.assertSingle(false, false, false, NONE);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivity(f.host, f.pkg, f.cls);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void activityPackageClassAnimationPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {

            ActivityUtils.INSTANCE.startActivity(f.host, f.pkg, f.cls, ENTER, EXIT);
            f.assertSingle(false, false, false, ANIMATION);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivity(f.host, f.pkg, f.cls, ENTER, EXIT);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void activityPackageClassOptionsPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle options = f.options();

            ActivityUtils.INSTANCE.startActivity(f.host, f.pkg, f.cls, options);
            f.assertSingle(false, false, false, OPTIONS);

            f.clearLaunches();
            options = null;
            ActivityUtils.INSTANCE.startActivity(f.host, f.pkg, f.cls, options);
            f.assertSingle(false, false, false, NONE);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivity(f.host, f.pkg, f.cls, options);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void implicitIntentPlainPreservesContractAndRejectsUnavailable() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {
                Intent intent = f.intent();

                assertTrue(ActivityUtils.INSTANCE.startActivity(intent));
                f.assertSingle(applicationContext, true, false, NONE);

                f.clearLaunches();
                f.unresolveFirst();
                assertFalse(ActivityUtils.INSTANCE.startActivity(intent));
                f.assertNoLaunch();
            }
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void implicitIntentAnimationPreservesContractAndRejectsUnavailable() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {
                Intent intent = f.intent();

                assertTrue(ActivityUtils.INSTANCE.startActivity(intent, ENTER, EXIT));
                f.assertSingle(applicationContext, true, false, ANIMATION);

                f.clearLaunches();
                f.unresolveFirst();
                assertFalse(ActivityUtils.INSTANCE.startActivity(intent, ENTER, EXIT));
                f.assertNoLaunch();
            }
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void implicitIntentOptionsPreservesContractAndRejectsUnavailable() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {
                Intent intent = f.intent();
                Bundle options = f.options();

                assertTrue(ActivityUtils.INSTANCE.startActivity(intent, options));
                f.assertSingle(applicationContext, true, false, OPTIONS);

                f.clearLaunches();
                options = null;
                assertTrue(ActivityUtils.INSTANCE.startActivity(intent, options));
                f.assertSingle(applicationContext, true, false, NONE);

                f.clearLaunches();
                f.unresolveFirst();
                assertFalse(ActivityUtils.INSTANCE.startActivity(intent, options));
                f.assertNoLaunch();
            }
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasActivityClassPlainPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle extras = f.extras();

            ActivityUtils.INSTANCE.startActivity(extras, f.host, FirstTarget.class);
            f.assertSingle(false, false, true, NONE);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivity(extras, f.host, FirstTarget.class);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasActivityClassAnimationPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle extras = f.extras();

            ActivityUtils.INSTANCE.startActivity(extras, f.host, FirstTarget.class, ENTER, EXIT);
            f.assertSingle(false, false, true, ANIMATION);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivity(extras, f.host, FirstTarget.class, ENTER, EXIT);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasActivityClassOptionsPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle extras = f.extras();
            Bundle options = f.options();

            ActivityUtils.INSTANCE.startActivity(extras, f.host, FirstTarget.class, options);
            f.assertSingle(false, false, true, OPTIONS);

            f.clearLaunches();
            options = null;
            ActivityUtils.INSTANCE.startActivity(extras, f.host, FirstTarget.class, options);
            f.assertSingle(false, false, true, NONE);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivity(extras, f.host, FirstTarget.class, options);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasActivityPackageClassPlainPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle extras = f.extras();

            ActivityUtils.INSTANCE.startActivity(extras, f.host, f.pkg, f.cls);
            f.assertSingle(false, false, true, NONE);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivity(extras, f.host, f.pkg, f.cls);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasActivityPackageClassAnimationPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle extras = f.extras();

            ActivityUtils.INSTANCE.startActivity(extras, f.host, f.pkg, f.cls, ENTER, EXIT);
            f.assertSingle(false, false, true, ANIMATION);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivity(extras, f.host, f.pkg, f.cls, ENTER, EXIT);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasActivityPackageClassOptionsPreservesContractAndRejectsUnavailable() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Bundle extras = f.extras();
            Bundle options = f.options();

            ActivityUtils.INSTANCE.startActivity(extras, f.host, f.pkg, f.cls, options);
            f.assertSingle(false, false, true, OPTIONS);

            f.clearLaunches();
            options = null;
            ActivityUtils.INSTANCE.startActivity(extras, f.host, f.pkg, f.cls, options);
            f.assertSingle(false, false, true, NONE);

            f.clearLaunches();
            f.unresolveFirst();
            ActivityUtils.INSTANCE.startActivity(extras, f.host, f.pkg, f.cls, options);
            f.assertNoLaunch();
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasImplicitClassPlainPreservesContractAndRejectsUnavailable() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {
                Bundle extras = f.extras();

                ActivityUtils.INSTANCE.startActivity(extras, FirstTarget.class);
                f.assertSingle(applicationContext, false, true, NONE);

                f.clearLaunches();
                f.unresolveFirst();
                ActivityUtils.INSTANCE.startActivity(extras, FirstTarget.class);
                f.assertNoLaunch();
            }
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasImplicitClassAnimationPreservesContractAndRejectsUnavailable() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {
                Bundle extras = f.extras();

                ActivityUtils.INSTANCE.startActivity(extras, FirstTarget.class, ENTER, EXIT);
                f.assertSingle(applicationContext, false, true, ANIMATION);

                f.clearLaunches();
                f.unresolveFirst();
                ActivityUtils.INSTANCE.startActivity(extras, FirstTarget.class, ENTER, EXIT);
                f.assertNoLaunch();
            }
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasImplicitClassOptionsPreservesContractAndRejectsUnavailable() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {
                Bundle extras = f.extras();
                Bundle options = f.options();

                ActivityUtils.INSTANCE.startActivity(extras, FirstTarget.class, options);
                f.assertSingle(applicationContext, false, true, OPTIONS);

                f.clearLaunches();
                options = null;
                ActivityUtils.INSTANCE.startActivity(extras, FirstTarget.class, options);
                f.assertSingle(applicationContext, false, true, NONE);

                f.clearLaunches();
                f.unresolveFirst();
                ActivityUtils.INSTANCE.startActivity(extras, FirstTarget.class, options);
                f.assertNoLaunch();
            }
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasImplicitPackageClassPlainPreservesContractAndRejectsUnavailable() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {
                Bundle extras = f.extras();

                ActivityUtils.INSTANCE.startActivity(extras, f.pkg, f.cls);
                f.assertSingle(applicationContext, false, true, NONE);

                f.clearLaunches();
                f.unresolveFirst();
                ActivityUtils.INSTANCE.startActivity(extras, f.pkg, f.cls);
                f.assertNoLaunch();
            }
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasImplicitPackageClassAnimationPreservesContractAndRejectsUnavailable() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {
                Bundle extras = f.extras();

                ActivityUtils.INSTANCE.startActivity(extras, f.pkg, f.cls, ENTER, EXIT);
                f.assertSingle(applicationContext, false, true, ANIMATION);

                f.clearLaunches();
                f.unresolveFirst();
                ActivityUtils.INSTANCE.startActivity(extras, f.pkg, f.cls, ENTER, EXIT);
                f.assertNoLaunch();
            }
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void extrasImplicitPackageClassOptionsPreservesContractAndRejectsUnavailable() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {
                Bundle extras = f.extras();
                Bundle options = f.options();

                ActivityUtils.INSTANCE.startActivity(extras, f.pkg, f.cls, options);
                f.assertSingle(applicationContext, false, true, OPTIONS);

                f.clearLaunches();
                options = null;
                ActivityUtils.INSTANCE.startActivity(extras, f.pkg, f.cls, options);
                f.assertSingle(applicationContext, false, true, NONE);

                f.clearLaunches();
                f.unresolveFirst();
                ActivityUtils.INSTANCE.startActivity(extras, f.pkg, f.cls, options);
                f.assertNoLaunch();
            }
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void implicitClassPlainPreservesContractAndRejectsUnavailable() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {

                ActivityUtils.INSTANCE.startActivity(FirstTarget.class);
                f.assertSingle(applicationContext, false, false, NONE);

                f.clearLaunches();
                f.unresolveFirst();
                ActivityUtils.INSTANCE.startActivity(FirstTarget.class);
                f.assertNoLaunch();
            }
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void implicitClassAnimationPreservesContractAndRejectsUnavailable() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {

                ActivityUtils.INSTANCE.startActivity(FirstTarget.class, ENTER, EXIT);
                f.assertSingle(applicationContext, false, false, ANIMATION);

                f.clearLaunches();
                f.unresolveFirst();
                ActivityUtils.INSTANCE.startActivity(FirstTarget.class, ENTER, EXIT);
                f.assertNoLaunch();
            }
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void implicitClassOptionsPreservesContractAndRejectsUnavailable() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {
                Bundle options = f.options();

                ActivityUtils.INSTANCE.startActivity(FirstTarget.class, options);
                f.assertSingle(applicationContext, false, false, OPTIONS);

                f.clearLaunches();
                options = null;
                ActivityUtils.INSTANCE.startActivity(FirstTarget.class, options);
                f.assertSingle(applicationContext, false, false, NONE);

                f.clearLaunches();
                f.unresolveFirst();
                ActivityUtils.INSTANCE.startActivity(FirstTarget.class, options);
                f.assertNoLaunch();
            }
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void implicitPackageClassPlainPreservesContractAndRejectsUnavailable() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {

                ActivityUtils.INSTANCE.startActivity(f.pkg, f.cls);
                f.assertSingle(applicationContext, false, false, NONE);

                f.clearLaunches();
                f.unresolveFirst();
                ActivityUtils.INSTANCE.startActivity(f.pkg, f.cls);
                f.assertNoLaunch();
            }
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void implicitPackageClassAnimationPreservesContractAndRejectsUnavailable() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {

                ActivityUtils.INSTANCE.startActivity(f.pkg, f.cls, ENTER, EXIT);
                f.assertSingle(applicationContext, false, false, ANIMATION);

                f.clearLaunches();
                f.unresolveFirst();
                ActivityUtils.INSTANCE.startActivity(f.pkg, f.cls, ENTER, EXIT);
                f.assertNoLaunch();
            }
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void implicitPackageClassOptionsPreservesContractAndRejectsUnavailable() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {
                Bundle options = f.options();

                ActivityUtils.INSTANCE.startActivity(f.pkg, f.cls, options);
                f.assertSingle(applicationContext, false, false, OPTIONS);

                f.clearLaunches();
                options = null;
                ActivityUtils.INSTANCE.startActivity(f.pkg, f.cls, options);
                f.assertSingle(applicationContext, false, false, NONE);

                f.clearLaunches();
                f.unresolveFirst();
                ActivityUtils.INSTANCE.startActivity(f.pkg, f.cls, options);
                f.assertNoLaunch();
            }
        }
    }
}
