package com.lzq.dawn.webSocket;

import com.lzq.dawn.sseClient.SseClient;
import com.lzq.dawn.sseClient.SseConfig;
import java.util.Collections;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.Test;
import static org.junit.Assert.*;

/** 验证两个静态工厂及默认参数重载可供普通源码调用。 */
public class BorrowedFactoriesJavaTest {
    @Test public void javaCanCallBothFactoriesAndTheirOverloads() throws Exception {
        MockWebServer server = new MockWebServer();
        server.enqueue(new MockResponse().setResponseCode(401));
        server.enqueue(new MockResponse().setResponseCode(401));
        server.enqueue(new MockResponse().setResponseCode(401));
        server.start();
        OkHttpClient host = new OkHttpClient();
        String url = server.url("/java").toString();
        SseConfig config = new SseConfig(url, Collections.emptyMap(), 0, 0);
        WebSocketClient first = WebSocketClient.withClient(url, host);
        WebSocketClient second = WebSocketClient.withClient(url, host, new WebSocketConfig());
        WebSocketClient third = WebSocketClient.withClient(url, host, new WebSocketConfig(), new DefaultWebSocketStrategy());
        try {
            assertNotNull(SseClient.withClient(config, host));
            assertNotNull(SseClient.withClient(config, host, null));
            assertNotNull(first); assertNotNull(second); assertNotNull(third);
            first.close(); second.close(); third.close();
            assertFalse(host.dispatcher().executorService().isShutdown());
        } finally {
            first.close(); second.close(); third.close();
            host.dispatcher().cancelAll(); server.shutdown();
            host.connectionPool().evictAll(); host.dispatcher().executorService().shutdown();
        }
    }
}
