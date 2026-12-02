package com.example.duskmvx.catalog.remaining49.network;

import android.net.wifi.ScanResult;
import android.net.wifi.WifiSsid;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.Resetter;

/**
 * @projectName DuskMVX
 * @author Git🤖
 * @date 2026-11-30 04:00:06
 * @version 待审草稿
 * @description 仅为平台ScanResult公开getter提供用例自有WifiSsid输入；不读取或修改Dusk私态。
 */
@Implements(ScanResult.class)
public final class WifiSsidScanResultShadow {
    private static WifiSsid suppliedWifiSsid;

    public static void provide(WifiSsid value) {
        suppliedWifiSsid = value;
    }

    @Implementation
    protected WifiSsid getWifiSsid() {
        return suppliedWifiSsid;
    }

    @Resetter
    public static void reset() {
        suppliedWifiSsid = null;
    }
}
