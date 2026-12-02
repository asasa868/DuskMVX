package com.example.duskmvx.catalog.remaining49.network;

import static org.junit.Assert.assertEquals;

import android.net.wifi.ScanResult;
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
 * @description 保留ASCII、非法编码、全零和SDK28旧SSID断言，并补固定非ASCII预期；未执行。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public final class RemainingWifiNameContractTest {
    @Test
    public void internalSsidDecoderPreservesUtf8EmptyAndMalformedCases() {
        assertEquals("Dusk Wi-Fi", WifiScanResultsKt.decodeNetworkName(
                "Dusk Wi-Fi".getBytes(StandardCharsets.UTF_8)));
        assertEquals("网络-東京", WifiScanResultsKt.decodeNetworkName(
                "网络-東京".getBytes(StandardCharsets.UTF_8)));
        assertEquals("", WifiScanResultsKt.decodeNetworkName(new byte[] {0, 0}));
        assertEquals("<unknown ssid>", WifiScanResultsKt.decodeNetworkName(new byte[] {(byte) 0xC3}));
    }

    @Test
    public void internalScanResultNameGetterReadsLegacySsidOnApi28() {
        ScanResult result = new ScanResult();
        result.SSID = "catalog-wifi";
        assertEquals("catalog-wifi", WifiScanResultsKt.getNetworkName(result));
        result.SSID = "";
        assertEquals("", WifiScanResultsKt.getNetworkName(result));
    }
}
