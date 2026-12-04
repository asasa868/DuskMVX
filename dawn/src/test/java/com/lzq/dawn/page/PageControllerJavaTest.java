package com.lzq.dawn.page;

import android.app.Application;
import android.os.Looper;
import kotlin.Unit;
import kotlinx.coroutines.CompletableJob;
import kotlinx.coroutines.CoroutineScope;
import kotlinx.coroutines.CoroutineScopeKt;
import kotlinx.coroutines.Dispatchers;
import kotlinx.coroutines.Job;
import kotlinx.coroutines.JobKt;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** 验证新增公开契约的真实构造、归约、任务与取消调用。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29, application = Application.class)
public class PageControllerJavaTest {
    @Test public void javaCallsNewContractsWithoutChangingOldTypes() {
        CompletableJob parent = JobKt.Job((Job) null);
        CoroutineScope scope = CoroutineScopeKt.CoroutineScope(Dispatchers.getMain().getImmediate().plus(parent));
        PageController<Integer, String> controller = new PageController<>(0, scope);
        try {
            PageStateSource<Integer> states = controller;
            PageEffectSource<String> effects = controller;
            controller.updateState(previous -> previous + 1);

            TaskHandle handle = controller.launchTask("java", TaskPolicy.PARALLEL,
                    (context, error) -> fail(error.getMessage()),
                    (context, continuation) -> {
                        assertTrue(context.updateState(previous -> previous + 2));
                        return Unit.INSTANCE;
                    });
            shadowOf(Looper.getMainLooper()).idle();

            assertEquals(Integer.valueOf(3), states.getState().getValue());
            assertTrue(effects.getEffects().getReplayCache().isEmpty());
            assertTrue(handle.getAccepted());
            assertTrue(handle.getJob().isCompleted());
            handle.cancel();
            assertTrue(controller.getTasks().getValue().getActiveByKey().isEmpty());
            controller.close();
            assertTrue(parent.isActive());
        } finally {
            controller.close();
            parent.cancel(null);
            shadowOf(Looper.getMainLooper()).idle();
        }
    }
}
