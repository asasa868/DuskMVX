package com.example.duskmvx.catalog.completion567activity;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import com.example.duskmvx.catalog.activitystate.ActivityStateFixture;
import com.example.duskmvx.catalog.activitystate.ActivityStatePrimaryActivity;
import com.example.duskmvx.catalog.activitystate.ActivityStateSecondaryActivity;
import com.example.duskmvx.catalog.activitystate.ActivityStateTestApplication;
import com.example.duskmvx.catalog.activitystate.ActivityStateUnregisteredActivity;
import com.lzq.dawn.util.components.acivity.ActivityUtils;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-12-01T23:55:23+08:00
 * @version 1.2.0
 * @description 以 Java 外部消费者绑定 Kotlin @JvmOverloads 生成的精确 JVM 重载，均为静态草稿，未编译未执行。
 *
 * 前置条件：Robolectric API 34；ActivityStateFixture 负责清理旧会话、重新注册单例、销毁自有活动并恢复组件状态。
 * 清理约定：每个用例使用 try-with-resources，夹具关闭时销毁全部自有活动并恢复单例登记表。
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = ActivityStateTestApplication.class, sdk = 34)
public class Completion567JvmOverloadsStateTest {

    /**
     * 用途：绑定 finishActivity(Activity) 生成重载，验证只结束传入活动。
     * 初始化：夹具向当前应用注册单例并清空活动栈。
     * 调用：ActivityUtils.INSTANCE.finishActivity(first)。
     * 参数：first 为固定 ActivityStatePrimaryActivity 实例；second 为对照活动。
     * 预期：first.isFinishing() 为 true，second.isFinishing() 为 false。
     * 边界：只结束显式传入的实例，不按类批量结束。
     * 清理：try-with-resources 关闭夹具并销毁两个活动，恢复单例状态。
     */
    @Test
    public void finishActivityInstanceOverloadFinishesOnlyTheGivenActivity() {
        try (ActivityStateFixture fixture = new ActivityStateFixture()) {
            Activity first = fixture.create(ActivityStatePrimaryActivity.class).get();
            Activity second = fixture.create(ActivityStateSecondaryActivity.class).get();

            ActivityUtils.INSTANCE.finishActivity(first);

            assertTrue(first.isFinishing());
            assertFalse(second.isFinishing());
        }
    }

    /**
     * 用途：绑定 finishActivity(Class) 生成重载，验证按类结束全部匹配活动。
     * 初始化：夹具向当前应用注册单例并清空活动栈。
     * 调用：ActivityUtils.INSTANCE.finishActivity(ActivityStatePrimaryActivity.class)。
     * 参数：目标类为 ActivityStatePrimaryActivity；另创建同类活动与异类对照活动。
     * 预期：两个同类活动 isFinishing() 均为 true，异类活动为 false。
     * 边界：同类活动全部结束，异类活动保持存活。
     * 清理：try-with-resources 关闭夹具并销毁三个活动，恢复单例状态。
     */
    @Test
    public void finishActivityClassNoFlagOverloadFinishesEveryMatchingActivity() {
        try (ActivityStateFixture fixture = new ActivityStateFixture()) {
            Activity first = fixture.create(ActivityStatePrimaryActivity.class).get();
            Activity other = fixture.create(ActivityStateSecondaryActivity.class).get();
            Activity second = fixture.create(ActivityStatePrimaryActivity.class).get();

            ActivityUtils.INSTANCE.finishActivity(ActivityStatePrimaryActivity.class);

            assertTrue(first.isFinishing());
            assertTrue(second.isFinishing());
            assertFalse(other.isFinishing());
        }
    }

    /**
     * 用途：绑定静态 finishAllActivities() 生成重载，验证结束当前栈内全部活动。
     * 初始化：夹具向当前应用注册单例并清空活动栈。
     * 调用：ActivityUtils.finishAllActivities()。
     * 参数：无参数；栈内固定创建两个不同类的活动。
     * 预期：两个活动 isFinishing() 均为 true。
     * 边界：只遍历 DawnBridge.activityList 中的自有活动。
     * 清理：try-with-resources 关闭夹具并销毁两个活动，恢复单例状态。
     */
    @Test
    public void finishAllActivitiesNoFlagOverloadFinishesEveryStackedActivity() {
        try (ActivityStateFixture fixture = new ActivityStateFixture()) {
            Activity first = fixture.create(ActivityStatePrimaryActivity.class).get();
            Activity second = fixture.create(ActivityStateSecondaryActivity.class).get();

            ActivityUtils.finishAllActivities();

            assertTrue(first.isFinishing());
            assertTrue(second.isFinishing());
        }
    }

    /**
     * 用途：绑定 finishAllActivitiesExceptNewest() 生成重载，验证仅保留栈顶活动。
     * 初始化：夹具向当前应用注册单例并清空活动栈。
     * 调用：ActivityUtils.INSTANCE.finishAllActivitiesExceptNewest()。
     * 参数：无参数；先创建 old，再创建 newest。
     * 预期：old.isFinishing() 为 true，newest.isFinishing() 为 false。
     * 边界：栈顶按最近一次 START/RESUME 排序，索引 0 保持存活。
     * 清理：try-with-resources 关闭夹具并销毁两个活动，恢复单例状态。
     */
    @Test
    public void finishAllActivitiesExceptNewestNoFlagOverloadKeepsOnlyTheTopActivity() {
        try (ActivityStateFixture fixture = new ActivityStateFixture()) {
            Activity old = fixture.create(ActivityStatePrimaryActivity.class).get();
            Activity newest = fixture.create(ActivityStateSecondaryActivity.class).get();

            ActivityUtils.INSTANCE.finishAllActivitiesExceptNewest();

            assertTrue(old.isFinishing());
            assertFalse(newest.isFinishing());
        }
    }

    /**
     * 用途：绑定 finishOtherActivities(Class) 生成重载，验证保留目标类并结束其余活动。
     * 初始化：夹具向当前应用注册单例并清空活动栈。
     * 调用：ActivityUtils.INSTANCE.finishOtherActivities(ActivityStatePrimaryActivity.class)。
     * 参数：目标类为 ActivityStatePrimaryActivity；另创建异类活动。
     * 预期：目标类活动 isFinishing() 为 false，异类活动为 true。
     * 边界：只按 javaClass 精确匹配保留，不做继承判断。
     * 清理：try-with-resources 关闭夹具并销毁两个活动，恢复单例状态。
     */
    @Test
    public void finishOtherActivitiesNoFlagOverloadKeepsTheRequestedClass() {
        try (ActivityStateFixture fixture = new ActivityStateFixture()) {
            Activity preserved = fixture.create(ActivityStatePrimaryActivity.class).get();
            Activity finished = fixture.create(ActivityStateSecondaryActivity.class).get();

            ActivityUtils.INSTANCE.finishOtherActivities(ActivityStatePrimaryActivity.class);

            assertFalse(preserved.isFinishing());
            assertTrue(finished.isFinishing());
        }
    }

    /**
     * 用途：绑定 finishToActivity(Activity, boolean) 生成重载，验证返回布尔值与目标实例保留。
     * 初始化：夹具向当前应用注册单例并清空活动栈。
     * 调用：空栈时先以未入栈实例调用一次，再创建 target/newer 后以 target 调用。
     * 参数：isIncludeSelf 固定为 false；target 为 ActivityStatePrimaryActivity，newer 为异类活动。
     * 预期：空栈返回 false 且栈保持空；正常路径返回 true，newer 结束而 target 保留。
     * 边界：目标不在栈中时返回 false，不误结束；isIncludeSelf=false 不结束目标自身。
     * 清理：try-with-resources 关闭夹具并销毁两个活动，恢复单例状态。
     */
    @Test
    public void finishToActivityInstanceNoFlagOverloadHonorsReturnAndTarget() {
        try (ActivityStateFixture fixture = new ActivityStateFixture()) {
            Activity absent = new ActivityStateUnregisteredActivity();
            assertFalse(ActivityUtils.INSTANCE.finishToActivity(absent, false));
            assertTrue(ActivityUtils.INSTANCE.getActivityList().isEmpty());

            Activity target = fixture.create(ActivityStatePrimaryActivity.class).get();
            Activity newer = fixture.create(ActivityStateSecondaryActivity.class).get();

            assertTrue(ActivityUtils.INSTANCE.finishToActivity(target, false));

            assertTrue(newer.isFinishing());
            assertFalse(target.isFinishing());
        }
    }

    /**
     * 用途：绑定 finishToActivity(Class, boolean) 生成重载，验证按类定位目标并保留目标类。
     * 初始化：夹具向当前应用注册单例并清空活动栈。
     * 调用：空栈时先以目标类调用一次，再创建 target/newer 后再次调用。
     * 参数：isIncludeSelf 固定为 false；目标类为 ActivityStatePrimaryActivity。
     * 预期：空栈返回 false；正常路径返回 true，newer 结束而 target 保留。
     * 边界：目标类不在栈中时返回 false，且不结束任何活动。
     * 清理：try-with-resources 关闭夹具并销毁两个活动，恢复单例状态。
     */
    @Test
    public void finishToActivityClassNoFlagOverloadHonorsReturnAndTargetClass() {
        try (ActivityStateFixture fixture = new ActivityStateFixture()) {
            assertFalse(ActivityUtils.INSTANCE.finishToActivity(ActivityStatePrimaryActivity.class, false));
            assertTrue(ActivityUtils.INSTANCE.getActivityList().isEmpty());

            Activity target = fixture.create(ActivityStatePrimaryActivity.class).get();
            Activity newer = fixture.create(ActivityStateSecondaryActivity.class).get();

            assertTrue(ActivityUtils.INSTANCE.finishToActivity(ActivityStatePrimaryActivity.class, false));

            assertTrue(newer.isFinishing());
            assertFalse(target.isFinishing());
        }
    }

    /**
     * 用途：绑定 startLauncherActivity() 生成重载，验证从清单解析启动入口并发出唯一启动请求。
     * 初始化：夹具隔离既有主入口，注册 ActivityStatePrimaryActivity 为 launcher，创建并停止前台活动以走应用上下文。
     * 调用：ActivityUtils.INSTANCE.startLauncherActivity()。
     * 参数：无参数，包名取 DawnBridge.app.packageName。
     * 预期：应用记录恰好一次启动，组件固定为 pkg/ActivityStatePrimaryActivity。
     * 边界：解析为空时不启动（缺失包名分支由既有用例覆盖，本用例锁定正向组件）。
     * 清理：try-with-resources 关闭夹具并恢复组件启用状态、销毁活动与单例状态。
     */
    @Test
    public void startLauncherActivityNoArgOverloadStartsTheRegisteredLauncher() {
        try (ActivityStateFixture fixture = new ActivityStateFixture()) {
            fixture.isolateMainActivities();
            fixture.registerActivity(ActivityStatePrimaryActivity.class, true, true);
            Activity activity = fixture.create(ActivityStatePrimaryActivity.class).get();
            fixture.pauseAndStop(activity);

            ActivityUtils.INSTANCE.startLauncherActivity();

            List<Intent> launches = fixture.getApplication().getLaunches();
            assertEquals(1, launches.size());
            assertEquals(
                new ComponentName(fixture.getApplication(), ActivityStatePrimaryActivity.class),
                launches.get(0).getComponent());
        }
    }
}
