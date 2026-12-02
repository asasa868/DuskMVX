package com.example.duskmvx.catalog.architecture;

import android.app.Application;
import android.os.Looper;
import android.widget.FrameLayout;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import com.lzq.dawn.base.model.BaseRootRepository;
import com.lzq.dawn.base.model.IBaseRootRepository;
import com.lzq.dawn.base.state.BaseViewState;
import com.lzq.dawn.tools.extensions.ActivityExtKt;
import com.lzq.dawn.tools.extensions.LifecycleStateCallBack;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlinx.coroutines.CoroutineScope;
import kotlinx.coroutines.DelayKt;
import kotlinx.coroutines.Job;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** 外部 Java 消费者直接调用精确重载，并核对视图生命周期停止、重启和销毁取消。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29, application = Application.class)
public class ArchitecturePublicEdgesTest {
    @Test public void javaNoArgumentErrorConstructorKeepsFixedDefaults() {
        BaseViewState.Error error = new BaseViewState.Error();

        assertEquals(-1, error.getCode());
        assertNull(error.getMsg());
        assertNull(error.getData());
    }

    @Test public void explicitErrorCopyChangesBothValuesWithoutMutatingOriginal() {
        BaseViewState.Error original = new BaseViewState.Error(403, "forbidden");

        BaseViewState.Error copied = original.copy(409, "retry");

        assertNotSame(original, copied);
        assertEquals(403, original.getCode());
        assertEquals("forbidden", original.getMsg());
        assertEquals(409, copied.getCode());
        assertEquals("retry", copied.getMsg());
    }

    @Test public void directErrorEqualsDistinguishesEveryValueAndForeignObjects() {
        BaseViewState.Error error = new BaseViewState.Error(403, "forbidden");

        assertTrue(error.equals(new BaseViewState.Error(403, "forbidden")));
        assertFalse(error.equals(new BaseViewState.Error(404, "forbidden")));
        assertFalse(error.equals(new BaseViewState.Error(403, "other")));
        assertFalse(error.equals(null));
        assertFalse(error.equals("forbidden"));
    }

    @Test public void directRootRepositorySubclassConstructsItsPublicSuperclass() {
        OwnedRootRepository repository = new OwnedRootRepository();

        assertEquals(OwnedRootRepository.class, repository.getClass());
        assertTrue(repository instanceof BaseRootRepository);
        assertTrue(repository instanceof IBaseRootRepository);
        assertNotNull(repository.<Integer>requestToFlow((collector, continuation) -> Unit.INSTANCE));
    }

    @Test public void fragmentExtensionRestartsOnlyWhileItsViewIsStartedAndCancelsOnRemoval() {
        ActivityController<FragmentActivity> controller =
                Robolectric.buildActivity(FragmentActivity.class).setup();
        FragmentActivity activity = controller.get();
        Fragment fragment = new Fragment(android.R.layout.simple_list_item_1);
        FrameLayout container = new FrameLayout(activity);
        container.setId(0x270198);
        activity.setContentView(container);
        AtomicInteger starts = new AtomicInteger();
        AtomicInteger cancellations = new AtomicInteger();
        AtomicInteger otherCompletions = new AtomicInteger();
        List<Job> callbackJobs = new ArrayList<>();
        try {
            activity.getSupportFragmentManager().beginTransaction()
                    .add(container.getId(), fragment, "public-fragment-edge").commitNow();
            LifecycleOwner viewOwner = fragment.getViewLifecycleOwner();

            ActivityExtKt.repeatOnLifecycle(fragment, Lifecycle.State.STARTED,
                    new LifecycleStateCallBack() {
                        @Override public Object onLifeCycle(
                                CoroutineScope scope, Continuation<? super Unit> continuation) {
                            starts.incrementAndGet();
                            Job job = scope.getCoroutineContext().get(Job.Key);
                            if (job == null) throw new AssertionError("Callback scope must own a job");
                            callbackJobs.add(job);
                            job.invokeOnCompletion(cause -> {
                                if (cause instanceof CancellationException) cancellations.incrementAndGet();
                                else otherCompletions.incrementAndGet();
                                return Unit.INSTANCE;
                            });
                            return DelayKt.awaitCancellation(continuation);
                        }
                    });
            drainMain();
            assertEquals(1, starts.get());
            assertEquals(0, cancellations.get());
            assertTrue(viewOwner.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED));

            controller.pause().stop();
            drainMain();
            assertEquals(1, starts.get());
            assertEquals(1, cancellations.get());
            assertTrue(callbackJobs.get(0).isCancelled());
            assertFalse(viewOwner.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED));

            controller.start().resume();
            drainMain();
            assertEquals(2, starts.get());
            assertEquals(1, cancellations.get());
            assertNotSame(callbackJobs.get(0), callbackJobs.get(1));

            activity.getSupportFragmentManager().beginTransaction().remove(fragment).commitNow();
            drainMain();
            assertEquals(Lifecycle.State.DESTROYED, viewOwner.getLifecycle().getCurrentState());
            assertNull(fragment.getView());
            assertEquals(2, cancellations.get());
            assertTrue(callbackJobs.get(1).isCancelled());
            assertEquals(0, otherCompletions.get());
            assertEquals(starts.get(), cancellations.get());
        } finally {
            controller.pause().stop().destroy();
            drainMain();
        }
    }

    private static void drainMain() {
        for (int index = 0; index < 8; index++) shadowOf(Looper.getMainLooper()).idle();
    }

    private static final class OwnedRootRepository extends BaseRootRepository {
        private OwnedRootRepository() { super(); }
    }
}
