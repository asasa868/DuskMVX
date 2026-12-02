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

/** 以公开产物验证批量活动导航的完整重载与独立结果。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = NavigationFixture.NavigationApplication.class)
public class StartActivitiesOverloadsTest {
    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void activityIntentsPlainPreservesOrderAndEmptyBoundary() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Intent[] intents = f.intents();

            ActivityUtils.INSTANCE.startActivities(f.host, intents);
            f.assertBatch(false, NONE, intents);

            f.clearLaunches();
            intents = new Intent[0];
            ActivityUtils.INSTANCE.startActivities(f.host, intents);
            f.assertEmptyBatch(false, NONE);
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void activityIntentsAnimationPreservesOrderAndEmptyBoundary() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Intent[] intents = f.intents();

            ActivityUtils.INSTANCE.startActivities(f.host, intents, ENTER, EXIT);
            f.assertBatch(false, ANIMATION, intents);

            f.clearLaunches();
            intents = new Intent[0];
            ActivityUtils.INSTANCE.startActivities(f.host, intents, ENTER, EXIT);
            f.assertEmptyBatch(false, ANIMATION);
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void activityIntentsOptionsPreservesOrderAndEmptyBoundary() {
        try (NavigationFixture f = new NavigationFixture(false, false)) {
            Intent[] intents = f.intents();
            Bundle options = f.options();

            ActivityUtils.INSTANCE.startActivities(f.host, intents, options);
            f.assertBatch(false, OPTIONS, intents);

            f.clearLaunches();
            options = null;
            ActivityUtils.INSTANCE.startActivities(f.host, intents, options);
            f.assertBatch(false, NONE, intents);

            f.clearLaunches();
            intents = new Intent[0];
            ActivityUtils.INSTANCE.startActivities(f.host, intents, options);
            f.assertEmptyBatch(false, NONE);
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void implicitIntentsPlainPreservesOrder() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {
                Intent[] intents = f.intents();

                ActivityUtils.INSTANCE.startActivities(intents);
                f.assertBatch(applicationContext, NONE, intents);
            }
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void implicitIntentsAnimationPreservesOrder() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {
                Intent[] intents = f.intents();

                ActivityUtils.INSTANCE.startActivities(intents, ENTER, EXIT);
                f.assertBatch(applicationContext, ANIMATION, intents);
            }
        }
    }

    /** 用固定结果核对目标、负载、选项与边界，隐式入口分别验证应用及前台宿主。 */
    @Test public void implicitIntentsOptionsPreservesOrder() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {
                Intent[] intents = f.intents();
                Bundle options = f.options();

                ActivityUtils.INSTANCE.startActivities(intents, options);
                f.assertBatch(applicationContext, OPTIONS, intents);

                f.clearLaunches();
                options = null;
                ActivityUtils.INSTANCE.startActivities(intents, options);
                f.assertBatch(applicationContext, NONE, intents);
            }
        }
    }

    /** 保留应用上下文空数组的真实失败，不将平台异常改为通过预期。 */
    @Test public void implicitIntentsPlainEmptyArrayPreservesZeroLaunchExpectation() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {
                Intent[] intents = new Intent[0];

                ActivityUtils.INSTANCE.startActivities(intents);
                f.assertEmptyBatch(applicationContext, NONE);
            }
        }
    }

    /** 动画重载独立复现相同空数组缺陷，保留零启动结果要求。 */
    @Test public void implicitIntentsAnimationEmptyArrayPreservesZeroLaunchExpectation() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {
                Intent[] intents = new Intent[0];

                ActivityUtils.INSTANCE.startActivities(intents, ENTER, EXIT);
                f.assertEmptyBatch(applicationContext, ANIMATION);
            }
        }
    }

    /** 可空选项重载保留初次失败时的空选项与空数组输入。 */
    @Test public void implicitIntentsOptionsEmptyArrayPreservesZeroLaunchExpectation() {
        for (boolean applicationContext : new boolean[] {true, false}) {
            try (NavigationFixture f = new NavigationFixture(applicationContext, false)) {
                Intent[] intents = new Intent[0];
                Bundle options = null;

                ActivityUtils.INSTANCE.startActivities(intents, options);
                f.assertEmptyBatch(applicationContext, NONE);
            }
        }
    }
}
