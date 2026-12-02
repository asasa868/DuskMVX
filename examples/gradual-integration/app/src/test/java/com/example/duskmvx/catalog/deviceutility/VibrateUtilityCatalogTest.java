package com.example.duskmvx.catalog.deviceutility;

import android.content.Context;
import android.os.Build;
import android.os.Vibrator;
import android.os.VibratorManager;
import com.example.duskmvx.catalog.servicenotification.ServiceNotificationApplication;
import com.lzq.dawn.util.device.VibrateUtils;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowVibrator;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

/**
 * @projectName DuskMVX
 * @author Codex
 * @date 2026-11-30 03:53:10
 * @version 1.0
 * @description 迁移既有振动测试思路到消费者，分别证明单次、波形和取消，禁止真实设备执行
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {26, 34}, application = ServiceNotificationApplication.class)
public class VibrateUtilityCatalogTest {
    /** 复用已有固定时长和非法零时长案例，不以异常预期替代正常振动。 */
    @Test public void oneShotRecordsExactDurationAndRejectsNonpositiveDuration() {
        try (VibrationState fixture = new VibrationState()) {
            VibrateUtils.INSTANCE.vibrate(73L);
            assertTrue(fixture.state.isVibrating());
            assertEquals(73L, fixture.state.getMilliseconds());
            assertThrows(IllegalArgumentException.class, () -> VibrateUtils.INSTANCE.vibrate(0L));
            assertThrows(IllegalArgumentException.class, () -> VibrateUtils.INSTANCE.vibrate(-1L));
        }
    }

    /** 完整波形和精确重复下标替代旧例仅判断下标非负的弱断言。 */
    @Test public void waveformRetainsEveryTimingAndExactRepeatIndex() {
        try (VibrationState fixture = new VibrationState()) {
            VibrateUtils.INSTANCE.vibrate(new long[] {12L, 30L, 18L, 40L}, 2);
            assertTrue(fixture.state.isVibrating());
            assertArrayEquals(new long[] {12L, 30L, 18L, 40L}, fixture.state.getPattern());
            assertEquals(2, fixture.state.getRepeat());
            VibrateUtils.INSTANCE.vibrate(new long[] {10L, 20L, 30L}, -1);
            assertArrayEquals(new long[] {10L, 20L, 30L}, fixture.state.getPattern());
            assertEquals(-1, fixture.state.getRepeat());
            assertEquals(60L, fixture.state.getMilliseconds());
            assertThrows(IllegalArgumentException.class, () -> VibrateUtils.INSTANCE.vibrate(new long[0], -1));
        }
    }

    /** 取消必须作用于此前由真实公开入口创建的持续振动。 */
    @Test public void cancelStopsTheOwnedRepeatingWaveformAndRemainsIdempotent() {
        try (VibrationState fixture = new VibrationState()) {
            VibrateUtils.INSTANCE.vibrate(new long[] {10L, 20L}, 0);
            assertTrue(fixture.state.isVibrating());
            VibrateUtils.INSTANCE.cancel();
            assertFalse(fixture.state.isVibrating());
            assertTrue(fixture.state.isCancelled());
            VibrateUtils.INSTANCE.cancel();
            assertFalse(fixture.state.isVibrating());
            assertTrue(fixture.state.isCancelled());
        }
    }

    /** 区分平台影子状态与库的服务缓存，反射只用于隔离和恢复，绝不反射调用私有能力。 */
    private static final class VibrationState implements AutoCloseable {
        final DeviceUtilitySandbox sandbox = new DeviceUtilitySandbox();
        final Vibrator vibrator;
        final ShadowVibrator state;

        VibrationState() {
            try {
                vibrator = Build.VERSION.SDK_INT >= 31
                        ? ((VibratorManager) sandbox.app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE)).getDefaultVibrator()
                        : (Vibrator) sandbox.app.getSystemService(Context.VIBRATOR_SERVICE);
                state = Shadows.shadowOf(vibrator);
                if (state.isVibrating()) throw new IllegalStateException("拒绝接管沙箱已有的振动任务");
                for (String field : new String[] {"vibrating", "cancelled", "milliseconds", "pattern", "repeat", "hasVibrator", "audioAttributesFromLastVibration", "vibrationAttributesFromLastVibration"}) {
                    Object previous = ReflectionHelpers.getStaticField(ShadowVibrator.class, field);
                    sandbox.restoreWith(() -> ReflectionHelpers.setStaticField(ShadowVibrator.class, field, previous));
                }
                for (String field : new String[] {"vibrationEffectSegments", "primitiveEffects"}) {
                    List<Object> target = ReflectionHelpers.getStaticField(ShadowVibrator.class, field);
                    List<Object> previous = new ArrayList<>(target);
                    sandbox.restoreWith(() -> { target.clear(); target.addAll(previous); });
                }
                Object previousCachedVibrator = ReflectionHelpers.getStaticField(VibrateUtils.class, "vibrator");
                sandbox.restoreWith(() -> ReflectionHelpers.setStaticField(VibrateUtils.class, "vibrator", previousCachedVibrator));
                // 只清除跨应用缓存，使公开入口自行解析本次平台服务，不能写入一个返回预期值的库替身。
                ReflectionHelpers.setStaticField(VibrateUtils.class, "vibrator", null);
                state.setHasVibrator(true);
                sandbox.grantVibrationPermission();
                // 取消本测试的计时回调后，才逆序恢复影子状态与旧缓存；不清空共享调度器。
                sandbox.restoreWith(vibrator::cancel);
            } catch (Throwable failure) {
                try { sandbox.close(); } catch (Throwable restoration) { failure.addSuppressed(restoration); }
                throw failure;
            }
        }

        @Override public void close() { sandbox.close(); }
    }
}
