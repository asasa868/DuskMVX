package com.example.duskmvx.catalog.completion567execution;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.lzq.dawn.util.execution.thread.Task;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * 用 Task&lt;Integer&gt; 基类静态类型接收者直接调用 Object ABI：
 * doInBackground()Ljava/lang/Object; 与 onSuccess(Ljava/lang/Object;)V。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class Completion567TaskObjectAbiTest {
    @Test
    public void baseReceiverCallsObjectAbiForDoInBackgroundAndOnSuccess() throws Throwable {
        final AtomicInteger backgroundCalls = new AtomicInteger();
        final List<Integer> successes = new ArrayList<>();
        Task<Integer> contract = new Task<Integer>() {
            @Override
            public Integer doInBackground() {
                backgroundCalls.incrementAndGet();
                return Integer.valueOf(42);
            }

            @Override
            public void onSuccess(Integer result) {
                successes.add(result);
            }

            @Override
            public void onCancel() {
            }

            @Override
            public void onFail(Throwable throwable) {
            }
        };
        try {
            contract.setDeliver(command -> command.run());
            assertEquals(Integer.valueOf(42), contract.doInBackground());
            assertEquals(1, backgroundCalls.get());
            contract.run();
            assertEquals(Arrays.asList(Integer.valueOf(42)), successes);
            assertEquals(2, backgroundCalls.get());
            assertTrue(contract.isDone());

            contract.onSuccess(Integer.valueOf(42));
            assertEquals(2, successes.size());
            assertEquals(Arrays.asList(Integer.valueOf(42), Integer.valueOf(42)), successes);
            contract.run();
            assertEquals(2, backgroundCalls.get());
            assertEquals(Arrays.asList(Integer.valueOf(42), Integer.valueOf(42)), successes);
        } finally {
            contract.cancel(false);
        }
    }
}
