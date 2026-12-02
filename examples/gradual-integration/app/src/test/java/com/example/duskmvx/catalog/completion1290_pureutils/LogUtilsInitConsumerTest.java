package com.example.duskmvx.catalog.completion1290_pureutils;

import android.app.Application;
import android.util.Log;
import com.lzq.dawn.DawnBridge;
import com.lzq.dawn.util.log.LogUtils;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLog;

/**
 * LogUtils 的内部初始化函数在 JVM 上是公开字节码（{@code init$dawn}），
 * 且无法从 Kotlin 消费者直接调用；本类用 Java 精确绑定两个 JVM 重载，并通过
 * 实际日志输出的标签变化验证配置替换语义。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
public final class LogUtilsInitConsumerTest {
    private Application app;

    /** 仅初始化公开应用上下文；用例自身决定随后安装哪一份日志配置。 */
    @Before public void initializePublishedConsumer() {
        app = RuntimeEnvironment.getApplication();
        DawnBridge.INSTANCE.init(app, true);
    }

    /** 恢复默认日志配置，避免影响同 JVM 内的其他用例。 */
    @After public void restoreDefaultConfig() {
        if (app != null) {
            LogUtils.INSTANCE.init$dawn();
        }
    }

    /** 单参数初始化重载替换为调用方配置，并让后续日志使用该配置的全局标签。 */
    @Test public void configInitializerReplacesTheActiveGlobalTag() {
        LogUtils.Config custom = new LogUtils.Config()
                .setGlobalTag("完成域")
                .setConsoleFilter(Log.VERBOSE);

        LogUtils.INSTANCE.init$dawn(custom);
        ShadowLog.clear();
        LogUtils.INSTANCE.v("自定义配置日志");

        Assert.assertTrue(hasLog(Log.VERBOSE, "完成域", "自定义配置日志"));
    }

    /** 无参初始化重载把配置重置为默认值，标签改由调用类名推导。 */
    @Test public void noArgumentInitializerRestoresTheDefaultConfig() {
        LogUtils.Config custom = new LogUtils.Config().setGlobalTag("完成域");
        LogUtils.INSTANCE.init$dawn(custom);

        LogUtils.INSTANCE.init$dawn();
        ShadowLog.clear();
        LogUtils.INSTANCE.v("默认配置日志");

        Assert.assertTrue(
                hasLog(Log.VERBOSE, "LogUtilsInitConsumerTest", "默认配置日志"));
        for (ShadowLog.LogItem item : ShadowLog.getLogs()) {
            Assert.assertNotEquals("完成域", item.tag);
        }
    }

    /** 在已捕获的真实日志中查找指定级别、标签与内容的记录。 */
    private static boolean hasLog(int type, String tag, String message) {
        for (ShadowLog.LogItem item : ShadowLog.getLogs()) {
            if (item.type == type
                    && tag.equals(item.tag)
                    && item.msg != null
                    && item.msg.contains(message)) {
                return true;
            }
        }
        return false;
    }
}
