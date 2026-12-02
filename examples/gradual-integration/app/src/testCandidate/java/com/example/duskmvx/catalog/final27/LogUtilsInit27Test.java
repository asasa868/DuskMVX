package com.example.duskmvx.catalog.final27;

import android.app.Application;
import com.lzq.dawn.DawnBridge;
import com.lzq.dawn.util.log.LogUtils;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLog;

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T23:45:00+08:00
 * @version 1.0.0
 * @description 以 Java 消费者调用 LogUtils 的 JVM 可见初始化入口，并验证初始化后日志仍可输出。
 *
 * 前置条件：Robolectric API 28 宿主；先以调试标记初始化 DawnBridge，再调用初始化入口。
 * 限制：该入口在 Kotlin 侧为 internal，仅 Java 消费者可通过 JVM 名称调用；不验证真实文件落盘。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class LogUtilsInit27Test {
    private Application app;

    @Before
    public void initializeBridge() {
        app = RuntimeEnvironment.getApplication();
        DawnBridge.INSTANCE.init(app, true);
    }

    /** 调用初始化入口后重新输出日志，仍能在控制台观察到正文。 */
    @Test
    public void initEntryResetsConfigurationAndKeepsConsoleOutput() {
        LogUtils.INSTANCE.init$dawn(new LogUtils.Config());
        ShadowLog.clear();
        LogUtils.INSTANCE.v("初始化复位");
        assertTrue(ShadowLog.getLogs().stream().anyMatch(item -> item.msg.contains("初始化复位")));
    }
}
