package com.example.duskmvx.catalog.javaextras;

import android.app.Application;
import com.lzq.dawn.DawnBridge;
import com.lzq.dawn.util.execution.shell.CommandResult;
import com.lzq.dawn.util.execution.shell.ShellUtils;
import com.lzq.dawn.util.execution.thread.LinkedBlockingQueue4Util;
import com.lzq.dawn.util.execution.thread.Task;
import com.lzq.dawn.util.execution.thread.ThreadPoolExecutor4Util;
import com.lzq.dawn.util.execution.thread.UtilsThreadFactory;
import com.lzq.dawn.util.log.LogFormatter;
import com.lzq.dawn.util.log.LogUtils;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLog;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * @projectName DuskMVX
 * @version 1.0.0候选
 * @description 由独立Java消费者验证执行、线程工厂与日志工具的实际重载。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
public final class JavaExecutionLogExtrasCatalogTest {
    private static final Runnable NO_OP = () -> { };

    @Before
    public void initializePublishedConsumer() {
        DawnBridge.INSTANCE.init(RuntimeEnvironment.getApplication(), true);
    }

    @Test
    public void shellArrayOverloadReturnsFixedEmptyCommandResult() {
        CommandResult result = ShellUtils.INSTANCE.execCmd(new String[0], false);

        assertEquals(-1, result.getResult());
        assertEquals("result: -1\nsuccessMsg: \nerrorMsg: ", result.toString());
    }

    @Test
    public void queueConstructorsAndExecutorConstructorKeepTheirQueuePolicy() throws InterruptedException {
        LinkedBlockingQueue4Util defaultQueue = new LinkedBlockingQueue4Util();
        assertTrue(defaultQueue.offer(NO_OP));
        assertEquals(1, defaultQueue.size());

        LinkedBlockingQueue4Util capacityQueue = new LinkedBlockingQueue4Util(2);
        ThreadPoolExecutor4Util capacityPool = new ThreadPoolExecutor4Util(0, 1, 1L, TimeUnit.SECONDS,
                capacityQueue, new UtilsThreadFactory("capacity-pool", Thread.NORM_PRIORITY));
        try {
            assertSame(capacityPool, capacityQueue.getmPool());
            assertTrue(capacityQueue.offer(NO_OP));
            assertEquals(1, capacityQueue.size());
        } finally {
            capacityPool.shutdownNow();
            assertTrue(capacityPool.awaitTermination(2L, TimeUnit.SECONDS));
        }

        LinkedBlockingQueue4Util handoffQueue = new LinkedBlockingQueue4Util(true);
        ThreadPoolExecutor4Util handoffPool = new ThreadPoolExecutor4Util(0, 1, 1L, TimeUnit.SECONDS,
                handoffQueue, new UtilsThreadFactory("handoff-pool", Thread.NORM_PRIORITY));
        try {
            assertSame(handoffPool, handoffQueue.getmPool());
            assertFalse(handoffQueue.offer(NO_OP));
            assertEquals(0, handoffQueue.size());
        } finally {
            handoffPool.shutdownNow();
            assertTrue(handoffPool.awaitTermination(2L, TimeUnit.SECONDS));
        }
    }

    @Test
    public void taskNoArgumentCancelOverloadDeliversCancellationOnce() {
        AtomicInteger cancellations = new AtomicInteger();
        Task<String> task = new Task<String>() {
            @Override public String doInBackground() { return "unused"; }
            @Override public void onSuccess(String result) { throw new AssertionError("取消任务不应成功完成"); }
            @Override public void onCancel() { cancellations.incrementAndGet(); }
            @Override public void onFail(Throwable error) { throw new AssertionError("取消任务不应失败", error); }
        };
        task.setDeliver(Runnable::run);

        task.cancel();
        task.cancel();

        assertTrue(task.isCanceled());
        assertTrue(task.isDone());
        assertEquals(1, cancellations.get());
    }

    @Test
    public void threadFactoryJavaConstructorsSetNamePriorityAndDaemonState() {
        AtomicInteger runs = new AtomicInteger();
        ThreadFactory regularFactory = new UtilsThreadFactory("java-extras", Thread.NORM_PRIORITY);
        Thread regular = regularFactory.newThread(runs::incrementAndGet);
        assertTrue(regular.getName().startsWith("java-extras-pool-"));
        assertTrue(regular.getName().endsWith("-thread-0"));
        assertEquals(Thread.NORM_PRIORITY, regular.getPriority());
        assertFalse(regular.isDaemon());
        regular.run();
        assertEquals(1, runs.get());

        Thread daemon = new UtilsThreadFactory("java-extras-daemon", Thread.MIN_PRIORITY, true)
                .newThread(runs::incrementAndGet);
        assertTrue(daemon.getName().startsWith("java-extras-daemon-pool-"));
        assertTrue(daemon.getName().endsWith("-thread-0"));
        assertEquals(Thread.MIN_PRIORITY, daemon.getPriority());
        assertTrue(daemon.isDaemon());
        daemon.run();
        assertEquals(2, runs.get());
    }

    @Test
    public void logFormatterNoArgumentTypeOverloadUsesStableObjectText() {
        assertEquals("目录值=7", LogFormatter.object2String(new FixedLogValue()));
    }

    @Test
    public void logInitJavaOverloadsUseApplicationDebugSwitchAndRestoreDefaults() {
        try {
            ShadowLog.clear();
            LogUtils.INSTANCE.init$dawn();
            LogUtils.INSTANCE.dTag("java-extras", "default-config-probe");
            boolean wroteWithDefaultConfig = ShadowLog.getLogsForTag("java-extras").stream()
                    .anyMatch(item -> item.msg.contains("default-config-probe"));
            assertEquals(DawnBridge.INSTANCE.isDebug(), wroteWithDefaultConfig);

            LogUtils.Config config = new LogUtils.Config();
            config.setLogSwitch(true);
            LogUtils.INSTANCE.init$dawn(config);
            assertEquals(DawnBridge.INSTANCE.isDebug(), config.isLogSwitch());
        } finally {
            LogUtils.INSTANCE.init$dawn();
        }
    }

    private static final class FixedLogValue {
        @Override public String toString() { return "目录值=7"; }
    }
}
