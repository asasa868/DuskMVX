package com.example.duskmvx.catalog.remaining49.notification;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import com.lzq.dawn.DawnBridge;
import com.lzq.dawn.util.notification.NotificationUtils;
import com.example.duskmvx.catalog.remaining49.network.DawnBridgeStateFixture;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * @projectName DuskMVX
 * @author Git🤖
 * @date 2026-11-30 04:00:06
 * @version 待审草稿
 * @description 通过缺服务平台夹具调用公开入口并断言不会误派发；未执行。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = MissingStatusBarApplication.class,
        shadows = StatusBarManagerShadow.class)
public final class RemainingNotificationMissingServiceContractTest extends DawnBridgeStateFixture {
    @Before
    public void resetStatusBarPlatformFixture() {
        StatusBarManagerShadow.reset();
        DawnBridge.INSTANCE.init(app, true);
        assertSame(app, DawnBridge.getApp());
    }

    @After
    public void releaseStatusBarPlatformFixture() {
        StatusBarManagerShadow.reset();
    }

    @Test
    public void missingServiceDoesNotDispatchEitherPanelOperation() {
        assertNull(app.getSystemService("statusbar"));
        NotificationUtils.INSTANCE.setNotificationBarVisibility(false);
        assertEquals(0, StatusBarManagerShadow.expandCalls());
        assertEquals(0, StatusBarManagerShadow.collapseCalls());
    }
}
