package com.example.duskmvx.catalog.remaining49.network;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertSame;

import android.os.Looper;
import com.lzq.dawn.DawnBridge;
import com.lzq.dawn.util.network.NetworkChangedReceiver;
import com.lzq.dawn.util.network.NetworkType;
import com.lzq.dawn.util.network.OnNetworkStatusChangedListener;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

/**
 * @projectName DuskMVX
 * @author Git🤖
 * @date 2026-11-30 04:00:06
 * @version 待审草稿
 * @description 用隔离的Dusk应用状态注册监听，再直接调用候选JVM入口验证连接、去重、断开和清理。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = android.app.Application.class)
@LooperMode(LooperMode.Mode.PAUSED)
public final class RemainingNetworkDispatchContractTest extends DawnBridgeStateFixture {
    @Before
    public void initializeDawnBridgeWithExactJavaInstanceSignature() {
        DawnBridge.INSTANCE.init(app, true);
        assertSame(app, DawnBridge.getApp());
    }

    @Test
    public void dispatchNotifiesOwnersAndSuppressesDuplicateType() {
        NetworkChangedReceiver receiver = new NetworkChangedReceiver();
        List<NetworkType> connected = new ArrayList<>();
        AtomicInteger disconnected = new AtomicInteger();
        OnNetworkStatusChangedListener listener = new OnNetworkStatusChangedListener() {
            @Override
            public void onConnected(NetworkType networkType) {
                connected.add(networkType);
            }

            @Override
            public void onDisconnected() {
                disconnected.incrementAndGet();
            }
        };
        try {
            receiver.registerListener(listener);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertTrue(receiver.isRegistered(listener));

            receiver.dispatchNetworkTypeChanged$dawn(NetworkType.NETWORK_WIFI);
            receiver.dispatchNetworkTypeChanged$dawn(NetworkType.NETWORK_WIFI);
            receiver.dispatchNetworkTypeChanged$dawn(NetworkType.NETWORK_NO);

            assertEquals(Collections.singletonList(NetworkType.NETWORK_WIFI), connected);
            assertEquals(1, disconnected.get());
        } finally {
            receiver.unregisterListener(listener);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
        assertFalse(receiver.isRegistered(listener));
    }
}
