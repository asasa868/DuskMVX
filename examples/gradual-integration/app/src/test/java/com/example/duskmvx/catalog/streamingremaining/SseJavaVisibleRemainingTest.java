package com.example.duskmvx.catalog.streamingremaining;

import com.lzq.dawn.sseClient.SseCallback;
import com.lzq.dawn.sseClient.SseEvent;
import com.lzq.dawn.sseClient.SseEventReader;
import com.lzq.dawn.sseClient.SseState;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import kotlin.Unit;
import org.junit.Test;
import static org.junit.Assert.*;

public class SseJavaVisibleRemainingTest {
    /** 此读取器在语言元数据中为内部声明，但依赖字节码真实公开，可由外部使用方调用。 */
    @Test public void javaVisibleReaderParsesFixedFramesAndDropsTheUnterminatedTail() throws Exception {
        SseEventReader reader = SseEventReader.INSTANCE;
        List<String> ids = new ArrayList<>();
        List<SseEvent> events = new ArrayList<>();
        byte[] payload = ("\uFEFF: keepalive\r\nid: 7\r\nevent: notice\r\ndata: first\r\ndata: second\r\n\r\n" +
                "id:\rdata: done\r\rdata: unterminated").getBytes(StandardCharsets.UTF_8);
        try (ByteArrayInputStream input = new ByteArrayInputStream(payload)) {
            reader.read(input, id -> { ids.add(id); return Unit.INSTANCE; }, event -> { events.add(event); return Unit.INSTANCE; });
        }
        assertEquals(Arrays.asList("7", ""), ids);
        assertEquals(Arrays.asList(new SseEvent("notice", "first\nsecond", "7"), new SseEvent("message", "done", "")), events);
        assertEquals("com.lzq.dawn.sseClient.SseEventReader", reader.getClass().getName());
        assertEquals(2, events.size());
    }

    @Test public void staticCallbackInterfaceReceivesTheExactStateSequence() {
        List<SseState> states = new ArrayList<>();
        SseCallback callback = state -> states.add(state);
        callback.onStateChanged(SseState.Connecting.INSTANCE);
        callback.onStateChanged(new SseState.Reconnecting(5));
        callback.onStateChanged(SseState.Disconnected.INSTANCE);
        assertEquals(Arrays.asList(SseState.Connecting.INSTANCE, new SseState.Reconnecting(5), SseState.Disconnected.INSTANCE), states);
        assertSame(SseState.Connecting.INSTANCE, states.get(0));
        assertEquals(5, ((SseState.Reconnecting) states.get(1)).getCount());
        assertSame(SseState.Disconnected.INSTANCE, states.get(2));
    }
}
