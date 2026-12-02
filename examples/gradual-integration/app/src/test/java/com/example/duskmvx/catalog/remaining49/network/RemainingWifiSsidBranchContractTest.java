package com.example.duskmvx.catalog.remaining49.network;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import android.net.wifi.ScanResult;
import android.net.wifi.WifiSsid;
import com.lzq.dawn.util.network.WifiScanResultsKt;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * @projectName DuskMVX
 * @author Git🤖
 * @date 2026-11-30 04:00:06
 * @version 待审草稿
 * @description 通过平台getter影子提供真实WifiSsid对象，验证SDK33分支和旧SSID回退；未执行。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE, shadows = WifiSsidScanResultShadow.class)
public final class RemainingWifiSsidBranchContractTest {
    @Test
    public void publicScanResultGetterUsesWifiSsidBytesAndFallsBackWhenAbsent() {
        String expected = "网络-東京";
        WifiSsid wifiSsid = WifiSsid.fromBytes(expected.getBytes(StandardCharsets.UTF_8));
        assertNotNull(wifiSsid);
        ScanResult result = new ScanResult();
        result.SSID = "legacy-fallback";
        try {
            WifiSsidScanResultShadow.provide(wifiSsid);
            assertEquals(expected, WifiScanResultsKt.getNetworkName(result));
            WifiSsidScanResultShadow.provide(null);
            assertEquals("legacy-fallback", WifiScanResultsKt.getNetworkName(result));
        } finally {
            WifiSsidScanResultShadow.reset();
        }
    }
}
