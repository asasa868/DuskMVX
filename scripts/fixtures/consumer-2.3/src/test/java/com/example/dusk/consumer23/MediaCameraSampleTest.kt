/**
 * @projectName com.example.dusk.consumer23
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:30
 * @version 2.3.0
 * @description: 媒体与相机契约的外部消费单元测试
 *
 * 覆盖 2.3 公开契约的模型默认值、错误分类映射与插件配置边界，
 * 全部为纯 JVM 用例，不依赖 Android 框架或 Robolectric。
 */
package com.example.dusk.consumer23

import com.lzq.dusk.camera.capture.DuskCameraError
import com.lzq.dusk.camera.capture.DuskCameraState
import com.lzq.dusk.camera.config.DuskCameraConfig
import com.lzq.dusk.camera.config.DuskFlashMode
import com.lzq.dusk.camera.config.DuskLens
import com.lzq.dusk.camera.config.DuskVideoQuality
import com.lzq.dusk.media.config.DuskMediaConfig
import com.lzq.dusk.media.player.DuskMediaError
import com.lzq.dusk.media.player.DuskMediaItem
import com.lzq.dusk.media.player.DuskPlaybackSnapshot
import com.lzq.dusk.media.player.DuskPlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 媒体与相机公开契约的纯 JVM 消费测试。 */
class MediaCameraSampleTest {
    @Test
    fun mediaItemPreservesHeadersAndRejectsBlankUri() {
        val item = DuskMediaItem(
            uri = "https://example.com/video.m3u8",
            title = "测试流",
            headers = mapOf("Authorization" to "Bearer token"),
        )
        assertEquals("https://example.com/video.m3u8", item.uri)
        assertEquals("测试流", item.title)
        assertEquals("Bearer token", item.headers["Authorization"])

        var thrown = false
        try {
            DuskMediaItem(uri = "   ")
        } catch (_: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun playbackSnapshotAndErrorMappingCoverAllVariants() {
        val defaultSnapshot = DuskPlaybackSnapshot()
        assertEquals(DuskPlaybackState.Idle, defaultSnapshot.state)
        assertFalse(defaultSnapshot.isPlaying)
        assertEquals(0L, defaultSnapshot.positionMs)
        assertEquals(1f, defaultSnapshot.speed, 0.0001f)

        val readySnapshot = DuskPlaybackSnapshot(
            state = DuskPlaybackState.Ready,
            isPlaying = true,
            positionMs = 1_200L,
            durationMs = 10_000L,
            bufferedMs = 4_000L,
            speed = 1.5f,
        )
        assertTrue(describePlaybackState(readySnapshot).contains("1200/10000ms"))

        val mapped = DuskMediaError.entries.map { mediaErrorMessage(it) }
        assertEquals(5, mapped.distinct().size)
    }

    @Test
    fun cameraStateAndErrorMappingCoverAllVariants() {
        assertEquals("未启动", describeCameraState(DuskCameraState.Idle))
        assertEquals("启动中", describeCameraState(DuskCameraState.Starting))
        assertTrue(
            describeCameraState(
                DuskCameraState.Ready(DuskLens.BACK, 1.5f, DuskFlashMode.AUTO),
            ).contains("BACK"),
        )
        assertTrue(describeCameraState(DuskCameraState.Recording(2_000L)).contains("2000ms"))
        assertEquals(
            "缺少相机或录音权限",
            describeCameraState(DuskCameraState.Error(DuskCameraError.PERMISSION_DENIED)),
        )

        val mapped = DuskCameraError.entries.map { cameraErrorMessage(it) }
        assertEquals(5, mapped.distinct().size)
    }

    @Test
    fun mediaAndCameraConfigsProvideSafeDefaults() {
        val mediaConfig = DuskMediaConfig()
        assertNull(mediaConfig.cacheDir)
        assertEquals(DuskMediaConfig.DEFAULT_CACHE_BYTES, mediaConfig.cacheBytes)
        assertNull(mediaConfig.okHttpClient)
        assertTrue(mediaConfig.handleAudioFocus)
        assertTrue(mediaConfig.pauseOnHeadsetUnplug)
        assertTrue(mediaConfig.pauseOnBackground)

        val cameraConfig = DuskCameraConfig()
        assertEquals(DuskCameraConfig.DEFAULT_PHOTO_QUALITY, cameraConfig.photoQuality)
        assertEquals(DuskVideoQuality.HD, cameraConfig.videoQuality)
        assertNull(cameraConfig.analyzerExecutor)
    }
}
