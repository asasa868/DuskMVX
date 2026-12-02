package com.example.duskmvx.catalog.final27;

import android.app.Application;
import com.lzq.dawn.DawnBridge;
import com.lzq.dawn.util.file.SDCardInfo;
import java.io.File;
import static org.junit.Assert.assertEquals;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-02T00:05:00+08:00
 * @version 1.0.0
 * @description SDCardInfo 路径与状态字段的 Java 消费者示例；构造器在 Kotlin 侧为 internal，Java 通过 JVM 构造器创建。
 *
 * 前置条件：Robolectric API 28 宿主并初始化 DawnBridge；路径使用宿主缓存目录，避免访问真实存储。
 * 限制：字段读写只证明对象契约，真实存储卷枚举由设备测试覆盖。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class SDCardInfoRemaining27Test {
    private Application app;

    @Before
    public void initializeBridge() {
        app = RuntimeEnvironment.getApplication();
        DawnBridge.INSTANCE.init(app, true);
    }

    /** 路径与状态字段可写可读。 */
    @Test
    public void pathAndStatePropertiesRoundTrip() {
        File cache = app.getCacheDir();
        SDCardInfo info = new SDCardInfo(cache.getAbsolutePath(), "mounted", true);
        String initialPath = info.path;
        assertEquals(cache.getAbsolutePath(), initialPath);
        info.path = "/data";
        String path = info.path;
        assertEquals("/data", path);
        info.state = "removed";
        String state = info.state;
        assertEquals("removed", state);
    }
}
