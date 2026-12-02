package com.example.duskmvx.catalog.streamingremaining;

import com.lzq.dawn.webSocket.WebSocketConfig;
import org.junit.Test;
import static org.junit.Assert.*;

/** 显式构造绑定真实无参重载，不用默认参数桥接替代。 */
public class WebSocketNoArgDefaultsTest {
    @Test public void javaNoArgConnectionConfigKeepsSeconds() {
        WebSocketConfig.ConnectionConfig value = new WebSocketConfig.ConnectionConfig();
        assertEquals(10L, value.getConnectTimeout());
        assertEquals(3L, value.getReadTimeout());
        assertEquals(3L, value.getWriteTimeout());
    }

    @Test public void javaNoArgRetryConfigKeepsMillisecondsCountAndMultiplier() {
        WebSocketConfig.RetryConfig value = new WebSocketConfig.RetryConfig();
        assertEquals(5000L, value.getRetryInterval());
        assertEquals(3, value.getMaxRetries());
        assertEquals(2.0, value.getBackoffMultiplier(), 0.0);
    }

    @Test public void javaNoArgWebSocketConfigKeepsNestedDefaultsAndQueueCapacity() {
        WebSocketConfig value = new WebSocketConfig();
        assertEquals(Integer.MAX_VALUE, value.getMessageQueueCapacity());
        assertEquals(10L, value.getConnectionConfig().getConnectTimeout());
        assertEquals(3L, value.getConnectionConfig().getReadTimeout());
        assertEquals(3L, value.getConnectionConfig().getWriteTimeout());
        assertEquals(5000L, value.getRetryConfig().getRetryInterval());
        assertEquals(3, value.getRetryConfig().getMaxRetries());
        assertEquals(2.0, value.getRetryConfig().getBackoffMultiplier(), 0.0);
    }
}
