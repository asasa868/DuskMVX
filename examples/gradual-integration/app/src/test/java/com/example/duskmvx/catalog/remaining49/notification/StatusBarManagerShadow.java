package com.example.duskmvx.catalog.remaining49.notification;

import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.Resetter;

/**
 * @projectName DuskMVX
 * @author Git🤖
 * @date 2026-11-30 04:00:06
 * @version 待审草稿
 * @description 记录隐藏状态栏平台方法调用，并可模拟平台权限拒绝；不替代真实系统UI验证。
 */
@Implements(className = "android.app.StatusBarManager", isInAndroidSdk = false)
public final class StatusBarManagerShadow {
    private static int expandCalls;
    private static int collapseCalls;
    private static int rejectedExpandCalls;
    private static int rejectedCollapseCalls;
    private static boolean rejectExpand;
    private static boolean rejectCollapse;

    @Implementation
    protected void expandNotificationsPanel() {
        expandCalls++;
        if (rejectExpand) {
            rejectedExpandCalls++;
            throw new SecurityException("平台测试夹具模拟EXPAND_STATUS_BAR拒绝");
        }
    }

    @Implementation
    protected void collapsePanels() {
        collapseCalls++;
        if (rejectCollapse) {
            rejectedCollapseCalls++;
            throw new SecurityException("平台测试夹具模拟EXPAND_STATUS_BAR拒绝");
        }
    }

    public static int expandCalls() { return expandCalls; }
    public static int collapseCalls() { return collapseCalls; }
    public static int rejectedExpandCalls() { return rejectedExpandCalls; }
    public static int rejectedCollapseCalls() { return rejectedCollapseCalls; }
    public static void rejectExpand(boolean reject) { rejectExpand = reject; }
    public static void rejectCollapse(boolean reject) { rejectCollapse = reject; }

    @Resetter
    public static void reset() {
        expandCalls = 0;
        collapseCalls = 0;
        rejectedExpandCalls = 0;
        rejectedCollapseCalls = 0;
        rejectExpand = false;
        rejectCollapse = false;
    }
}
