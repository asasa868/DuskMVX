package com.example.duskmvx.catalog.completion566architecture;

import com.lzq.dawn.mvi.view.v.AcknowledgedIntentFlow;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlin.coroutines.EmptyCoroutineContext;
import kotlinx.coroutines.BuildersKt;
import kotlinx.coroutines.CompletableDeferred;
import kotlinx.coroutines.CompletableDeferredKt;
import kotlinx.coroutines.CoroutineStart;
import kotlinx.coroutines.Dispatchers;
import kotlinx.coroutines.Job;
import kotlinx.coroutines.flow.FlowCollector;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 经字节码公开的 Java 消费入口直接调用意图流构造、收集、发送与重放缓存；未编译未执行。
 */
/**
 * 注：Java 可调用签名经候选 AAR classes.jar 的 javap 核实——
 * 构造器 public、getReplayCache(): List<T>、collect(FlowCollector<? super T>, Continuation<?>)、
 * emit(T, Continuation<? super Unit>)；协程侧 runBlocking/launch/Job.cancel()/CompletableDeferred((Job) null)
 * 已在本机可用的 kotlinx-coroutines-core-jvm 1.9.0 上核实；消费者声明 1.11.0 本地未落盘，最终以统一 Windows 编译为准。
 */
public final class Completion566AcknowledgedIntentFlowTest {

    /**
     * 构造器可直接调用，新实例的重放缓存为空且类型仍是共享流。
     */
    @Test
    public void constructorAndReplayCacheStartEmpty() {
        AcknowledgedIntentFlow<Integer> flow = new AcknowledgedIntentFlow<>();

        assertTrue(flow instanceof AcknowledgedIntentFlow);
        assertTrue(flow.getReplayCache().isEmpty());
        assertTrue(flow instanceof kotlinx.coroutines.flow.SharedFlow);
    }

    /**
     * 活动收集者按投递顺序收到唯一值，发送完成后不保留重放缓存。
     */
    @Test
    public void collectReceivesEveryEmittedValueWithoutReplay() throws Exception {
        AcknowledgedIntentFlow<Integer> flow = new AcknowledgedIntentFlow<>();
        RecordingCollector collector = new RecordingCollector();

        Object emitted = BuildersKt.runBlocking(EmptyCoroutineContext.INSTANCE, (scope, continuation) -> {
            Job subscription = BuildersKt.launch(scope, Dispatchers.getUnconfined(),
                CoroutineStart.UNDISPATCHED, (innerScope, innerContinuation) ->
                    flow.collect(collector, innerContinuation));
            Object result = flow.emit(41, continuation);
            subscription.cancel(null);
            return result;
        });

        assertEquals(Unit.INSTANCE, emitted);
        assertDeliveredOnce(flow, collector.received, 41);
    }

    /**
     * 发送会等待每个活动收集者确认消费后才返回；取消发送者的协程会传播取消。
     */
    @Test
    public void emitWaitsForEveryActiveCollectorBeforeReturning() throws Exception {
        AcknowledgedIntentFlow<Integer> flow = new AcknowledgedIntentFlow<>();
        CompletableDeferred<Unit> release = CompletableDeferredKt.CompletableDeferred((Job) null);
        RecordingCollector slow = new RecordingCollector(release);
        RecordingCollector fast = new RecordingCollector();

        BuildersKt.runBlocking(EmptyCoroutineContext.INSTANCE, (scope, continuation) -> {
            Job slowSubscription = BuildersKt.launch(scope, Dispatchers.getUnconfined(),
                CoroutineStart.UNDISPATCHED, (innerScope, innerContinuation) ->
                    flow.collect(slow, innerContinuation));
            Job fastSubscription = BuildersKt.launch(scope, Dispatchers.getUnconfined(),
                CoroutineStart.UNDISPATCHED, (innerScope, innerContinuation) ->
                    flow.collect(fast, innerContinuation));
            Job sender = BuildersKt.launch(scope, Dispatchers.getUnconfined(),
                CoroutineStart.UNDISPATCHED, (innerScope, innerContinuation) ->
                    flow.emit(53, innerContinuation));

            assertFalse(sender.isCompleted());
            assertEquals(Collections.singletonList(53), fast.received);
            release.complete(Unit.INSTANCE);
            assertTrue(sender.isCompleted());
            assertEquals(Collections.singletonList(53), slow.received);

            slowSubscription.cancel(null);
            fastSubscription.cancel(null);
            sender.cancel(null);
            return Unit.INSTANCE;
        });

        assertTrue(flow.getReplayCache().isEmpty());
    }

    /**
     * 记录型收集者先保存值，再按可选闸门挂起，模拟尚未确认消费的活动观察者。
     */
    private static final class RecordingCollector implements FlowCollector<Integer> {
        final List<Integer> received = Collections.synchronizedList(new ArrayList<>());
        private final CompletableDeferred<Unit> gate;

        RecordingCollector() {
            this(null);
        }

        RecordingCollector(CompletableDeferred<Unit> gate) {
            this.gate = gate;
        }

        @Override
        public Object emit(Integer value, Continuation<? super Unit> continuation) {
            received.add(value);
            return gate == null ? Unit.INSTANCE : gate.await(continuation);
        }
    }

    /**
     * 断言固定投递值并核对重放缓存为空。
     */
    private static void assertDeliveredOnce(
            AcknowledgedIntentFlow<Integer> flow, List<Integer> received, int value) {
        assertEquals(Collections.singletonList(value), received);
        assertTrue(flow.getReplayCache().isEmpty());
    }
}
