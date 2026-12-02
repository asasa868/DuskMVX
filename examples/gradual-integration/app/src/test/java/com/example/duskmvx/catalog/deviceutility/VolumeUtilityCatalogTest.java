package com.example.duskmvx.catalog.deviceutility;

import android.content.Context;
import android.media.AudioManager;
import com.example.duskmvx.catalog.servicenotification.ServiceNotificationApplication;
import com.lzq.dawn.util.device.VolumeUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowAudioManager;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

/**
 * @projectName DuskMVX
 * @author Codex
 * @date 2026-11-30 03:53:10
 * @version 1.0
 * @description 保留原音量草稿全部用例，新增平台查询流记录和非媒体流正常写入辨别
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {26, 28, 34}, application = ServiceNotificationApplication.class, shadows = VolumeUtilityCatalogTest.ControlledAudioShadow.class)
public class VolumeUtilityCatalogTest {
    @Test public void volumeReaderDistinguishesMusicAndAlarmAndRetainsZeroBoundary() {
        try (AudioState fixture = new AudioState()) {
            fixture.state.setStreamMinVolume(0);
            fixture.state.setStreamMaxVolume(13);
            fixture.audio.setStreamVolume(AudioManager.STREAM_MUSIC, 4, 0);
            fixture.audio.setStreamVolume(AudioManager.STREAM_ALARM, 7, 0);
            assertEquals(4, VolumeUtils.INSTANCE.getVolume(AudioManager.STREAM_MUSIC));
            assertEquals(7, VolumeUtils.INSTANCE.getVolume(AudioManager.STREAM_ALARM));
            fixture.audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);
            assertEquals(0, VolumeUtils.INSTANCE.getVolume(AudioManager.STREAM_MUSIC));
            assertEquals(7, VolumeUtils.INSTANCE.getVolume(AudioManager.STREAM_ALARM));
        }
    }

    @Test public void maximumReaderFollowsTwoConfiguredPlatformLimits() {
        try (AudioState fixture = new AudioState()) {
            fixture.state.setStreamMaxVolume(13);
            assertEquals(13, VolumeUtils.INSTANCE.getMaxVolume(AudioManager.STREAM_MUSIC));
            assertEquals(13, VolumeUtils.INSTANCE.getMaxVolume(AudioManager.STREAM_ALARM));
            fixture.state.setStreamMaxVolume(21);
            assertEquals(21, VolumeUtils.INSTANCE.getMaxVolume(AudioManager.STREAM_MUSIC));
        }
    }

    @Test @Config(sdk = {28, 34})
    public void minimumReaderOnModernApiUsesConfiguredNonzeroPlatformMinimum() {
        try (AudioState fixture = new AudioState()) {
            fixture.state.setStreamMinVolume(2);
            assertEquals(2, VolumeUtils.INSTANCE.getMinVolume(AudioManager.STREAM_MUSIC));
            fixture.state.setStreamMinVolume(4);
            assertEquals(4, VolumeUtils.INSTANCE.getMinVolume(AudioManager.STREAM_ALARM));
        }
    }

    @Test @Config(sdk = 26)
    public void minimumReaderOnLegacyApiReturnsZeroWithoutUsingModernPlatformMinimum() {
        try (AudioState fixture = new AudioState()) {
            fixture.state.setStreamMinVolume(3);
            // 只有这段真实公开调用开启记录，夹具输入和最终清理均不计入平台查询。
            try (LibraryQueryScope ignored = fixture.observeLibraryQueries()) {
                assertEquals(0, VolumeUtils.INSTANCE.getMinVolume(AudioManager.STREAM_MUSIC));
                assertEquals(0, VolumeUtils.INSTANCE.getMinVolume(AudioManager.STREAM_ALARM));
            }
            assertTrue(fixture.state.minimumQueries.isEmpty());
            assertTrue(fixture.state.maximumQueries.isEmpty());
        }
    }

    /** 独立读取平台最终音量，并核对实际收到的完整参数，不用工具读取器互相验证。 */
    @Test public void writerForwardsAllParametersAndPlatformClampsBothOutOfRangeValues() {
        try (AudioState fixture = new AudioState()) {
            fixture.state.setStreamMinVolume(1);
            fixture.state.setStreamMaxVolume(12);
            fixture.audio.setStreamVolume(AudioManager.STREAM_MUSIC, 5, 0);
            fixture.audio.setStreamVolume(AudioManager.STREAM_ALARM, 3, 0);
            fixture.state.requests.clear();
            int flags = AudioManager.FLAG_REMOVE_SOUND_AND_VIBRATE | AudioManager.FLAG_ALLOW_RINGER_MODES;
            VolumeUtils.INSTANCE.setVolume(AudioManager.STREAM_MUSIC, 6, flags);
            assertEquals(6, fixture.audio.getStreamVolume(AudioManager.STREAM_MUSIC));
            assertEquals(3, fixture.audio.getStreamVolume(AudioManager.STREAM_ALARM));
            assertArrayEquals(new int[] {AudioManager.STREAM_MUSIC, 6, flags}, fixture.state.requests.get(0));
            VolumeUtils.INSTANCE.setVolume(AudioManager.STREAM_MUSIC, 100, 0);
            assertEquals(12, fixture.audio.getStreamVolume(AudioManager.STREAM_MUSIC));
            assertArrayEquals(new int[] {AudioManager.STREAM_MUSIC, 100, 0}, fixture.state.requests.get(1));
            VolumeUtils.INSTANCE.setVolume(AudioManager.STREAM_MUSIC, -9, 0);
            assertEquals(1, fixture.audio.getStreamVolume(AudioManager.STREAM_MUSIC));
            assertArrayEquals(new int[] {AudioManager.STREAM_MUSIC, -9, 0}, fixture.state.requests.get(2));
            assertEquals(3, fixture.state.requests.size());
        }
    }

    /** 平台拒绝由影子服务输入，工具应按既有契约捕获并保留原值。 */
    @Test public void securityDeniedWriterRetainsPreviousVolumeWithoutEscapingException() {
        try (AudioState fixture = new AudioState()) {
            fixture.state.setStreamMinVolume(0);
            fixture.state.setStreamMaxVolume(12);
            fixture.audio.setStreamVolume(AudioManager.STREAM_MUSIC, 5, 0);
            fixture.state.requests.clear();
            fixture.state.rejectWrites = true;
            VolumeUtils.INSTANCE.setVolume(AudioManager.STREAM_MUSIC, 9, 0);
            assertEquals(5, fixture.audio.getStreamVolume(AudioManager.STREAM_MUSIC));
            assertArrayEquals(new int[] {AudioManager.STREAM_MUSIC, 9, 0}, fixture.state.requests.get(0));
            assertEquals(1, fixture.state.requests.size());
        }
    }

    /** 返回值继续委派真实平台影子，独立核对查询序列才能辨别写死媒体流的错误。 */
    @Test public void maximumReaderQueriesAlarmThenMusicWithoutReplacingTheArgument() {
        try (AudioState fixture = new AudioState()) {
            fixture.state.setStreamMaxVolume(13);
            try (LibraryQueryScope ignored = fixture.observeLibraryQueries()) {
                assertEquals(13, VolumeUtils.INSTANCE.getMaxVolume(AudioManager.STREAM_ALARM));
                assertEquals(13, VolumeUtils.INSTANCE.getMaxVolume(AudioManager.STREAM_MUSIC));
            }
            assertEquals(Arrays.asList(AudioManager.STREAM_ALARM, AudioManager.STREAM_MUSIC), fixture.state.maximumQueries);
            assertTrue(fixture.state.minimumQueries.isEmpty());
        }
    }

    /** 新系统仍验证非零返回值，并且闹钟流、媒体流的查询必须按调用参数原样到达边界。 */
    @Test @Config(sdk = {28, 34})
    public void minimumReaderQueriesAlarmThenMusicWithoutReplacingTheArgument() {
        try (AudioState fixture = new AudioState()) {
            fixture.state.setStreamMinVolume(2);
            try (LibraryQueryScope ignored = fixture.observeLibraryQueries()) {
                assertEquals(2, VolumeUtils.INSTANCE.getMinVolume(AudioManager.STREAM_ALARM));
                assertEquals(2, VolumeUtils.INSTANCE.getMinVolume(AudioManager.STREAM_MUSIC));
            }
            assertEquals(Arrays.asList(AudioManager.STREAM_ALARM, AudioManager.STREAM_MUSIC), fixture.state.minimumQueries);
            assertTrue(fixture.state.maximumQueries.isEmpty());
        }
    }

    /** 非媒体流必须真正改变，另一流保持原值，完整请求也必须保留流、数值和标记。 */
    @Test public void writerChangesAlarmAndPreservesMusicAndTheCompleteRequest() {
        try (AudioState fixture = new AudioState()) {
            fixture.state.setStreamMinVolume(0);
            fixture.state.setStreamMaxVolume(12);
            fixture.audio.setStreamVolume(AudioManager.STREAM_MUSIC, 5, 0);
            fixture.audio.setStreamVolume(AudioManager.STREAM_ALARM, 3, 0);
            // 前面的记录全部属于平台夹具设置；清空后只观察接下来的真实库调用。
            fixture.state.requests.clear();
            int flags = AudioManager.FLAG_REMOVE_SOUND_AND_VIBRATE | AudioManager.FLAG_ALLOW_RINGER_MODES;
            VolumeUtils.INSTANCE.setVolume(AudioManager.STREAM_ALARM, 7, flags);
            assertEquals(7, fixture.audio.getStreamVolume(AudioManager.STREAM_ALARM));
            assertEquals(5, fixture.audio.getStreamVolume(AudioManager.STREAM_MUSIC));
            assertArrayEquals(new int[] {AudioManager.STREAM_ALARM, 7, flags}, fixture.state.requests.get(0));
            assertEquals(1, fixture.state.requests.size());
        }
    }

    /** 仅扩展平台输入和调用记录，正常行为仍委派既有音频影子实现。 */
    @Implements(AudioManager.class)
    public static class ControlledAudioShadow extends ShadowAudioManager {
        final List<int[]> requests = new ArrayList<>();
        final List<Integer> maximumQueries = new ArrayList<>();
        final List<Integer> minimumQueries = new ArrayList<>();
        boolean rejectWrites;
        boolean recordLibraryQueries;

        @Override @Implementation protected int getStreamMaxVolume(int stream) {
            if (recordLibraryQueries) maximumQueries.add(stream);
            return super.getStreamMaxVolume(stream);
        }

        @Override @Implementation(minSdk = 28) protected int getStreamMinVolume(int stream) {
            if (recordLibraryQueries) minimumQueries.add(stream);
            return super.getStreamMinVolume(stream);
        }

        @Override @Implementation protected void setStreamVolume(int stream, int index, int flags) {
            requests.add(new int[] {stream, index, flags});
            if (rejectWrites) throw new SecurityException("受控平台拒绝音量修改");
            super.setStreamVolume(stream, index, flags);
        }
    }

    /** 此层恢复全部平台音频流；应用初始化仍复用包含库私态隔离的既有夹具。 */
    private static final class AudioState implements AutoCloseable {
        final DeviceUtilitySandbox sandbox = new DeviceUtilitySandbox();
        final AudioManager audio;
        final ControlledAudioShadow state;

        AudioState() {
            try {
                audio = (AudioManager) sandbox.app.getSystemService(Context.AUDIO_SERVICE);
                state = Shadow.extract(audio);
                Map<Integer, Object> streams = ReflectionHelpers.getField(state, "streamStatus");
                for (Object stream : streams.values()) {
                    for (String field : new String[] {"minVolume", "maxVolume", "currentVolume", "flag"}) {
                        Object previous = ReflectionHelpers.getField(stream, field);
                        sandbox.restoreWith(() -> ReflectionHelpers.setField(stream, field, previous));
                    }
                }
                boolean previousRejection = state.rejectWrites;
                List<int[]> previousRequests = new ArrayList<>(state.requests);
                sandbox.restoreWith(() -> { state.rejectWrites = previousRejection; state.requests.clear(); state.requests.addAll(previousRequests); });
                state.rejectWrites = false;
                state.requests.clear();
                boolean previousRecording = state.recordLibraryQueries;
                List<Integer> previousMaximumQueries = new ArrayList<>(state.maximumQueries);
                List<Integer> previousMinimumQueries = new ArrayList<>(state.minimumQueries);
                sandbox.restoreWith(() -> {
                    state.recordLibraryQueries = previousRecording;
                    state.maximumQueries.clear();
                    state.maximumQueries.addAll(previousMaximumQueries);
                    state.minimumQueries.clear();
                    state.minimumQueries.addAll(previousMinimumQueries);
                });
                state.recordLibraryQueries = false;
                state.maximumQueries.clear();
                state.minimumQueries.clear();
            } catch (Throwable failure) {
                try { sandbox.close(); } catch (Throwable restoration) { failure.addSuppressed(restoration); }
                throw failure;
            }
        }

        LibraryQueryScope observeLibraryQueries() { return new LibraryQueryScope(state); }

        @Override public void close() { sandbox.close(); }
    }

    /** 明确限定真实库调用的观察窗口，退出后恢复记录开关，不记录夹具设置或清理。 */
    private static final class LibraryQueryScope implements AutoCloseable {
        private final ControlledAudioShadow state;
        private final boolean previous;
        private boolean closed;

        LibraryQueryScope(ControlledAudioShadow state) {
            if (state.recordLibraryQueries) throw new IllegalStateException("拒绝嵌套平台查询观察窗口");
            this.state = state;
            previous = state.recordLibraryQueries;
            state.recordLibraryQueries = true;
        }

        @Override public void close() {
            if (closed) return;
            closed = true;
            state.recordLibraryQueries = previous;
        }
    }
}
