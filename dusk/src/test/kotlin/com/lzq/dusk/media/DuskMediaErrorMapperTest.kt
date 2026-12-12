/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 10:02
 * @version 2.3.0
 * @description: 播放错误映射测试
 *
 * 覆盖网络、来源、解码、DRM 与未知五个分类的典型错误码，
 * 保证公开错误枚举与 Media3 错误码的对应关系稳定。
 */
package com.lzq.dusk.media

import androidx.media3.common.PlaybackException
import com.lzq.dusk.media.player.DuskMediaError
import com.lzq.dusk.media.player.DuskMediaErrorMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskMediaErrorMapperTest {
    @Test
    fun networkCodesMapToNetwork() {
        listOf(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
            PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED,
            PlaybackException.ERROR_CODE_TIMEOUT,
        ).forEach { code ->
            assertEquals("错误码 $code 应归类为网络", DuskMediaError.NETWORK, DuskMediaErrorMapper.mapCode(code))
        }
    }

    @Test
    fun sourceCodesMapToSource() {
        listOf(
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        ).forEach { code ->
            assertEquals("错误码 $code 应归类为来源", DuskMediaError.SOURCE, DuskMediaErrorMapper.mapCode(code))
        }
    }

    @Test
    fun decoderCodesMapToDecoder() {
        listOf(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_INIT_FAILED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_WRITE_FAILED,
        ).forEach { code ->
            assertEquals("错误码 $code 应归类为解码", DuskMediaError.DECODER, DuskMediaErrorMapper.mapCode(code))
        }
    }

    @Test
    fun drmCodesMapToDrm() {
        listOf(
            PlaybackException.ERROR_CODE_DRM_UNSPECIFIED,
            PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DRM_PROVISIONING_FAILED,
            PlaybackException.ERROR_CODE_DRM_CONTENT_ERROR,
            PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED,
            PlaybackException.ERROR_CODE_DRM_DISALLOWED_OPERATION,
            PlaybackException.ERROR_CODE_DRM_SYSTEM_ERROR,
            PlaybackException.ERROR_CODE_DRM_DEVICE_REVOKED,
            PlaybackException.ERROR_CODE_DRM_LICENSE_EXPIRED,
        ).forEach { code ->
            assertEquals("错误码 $code 应归类为 DRM", DuskMediaError.DRM, DuskMediaErrorMapper.mapCode(code))
        }
    }

    @Test
    fun unknownCodesFallBackToUnknown() {
        assertEquals(DuskMediaError.UNKNOWN, DuskMediaErrorMapper.mapCode(PlaybackException.ERROR_CODE_UNSPECIFIED))
        assertEquals(DuskMediaError.UNKNOWN, DuskMediaErrorMapper.mapCode(Int.MAX_VALUE))
    }

    @Test
    fun exceptionMappingReadsErrorCodeOnly() {
        val exception = PlaybackException(
            "网络不可达",
            IllegalStateException("底层连接失败"),
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        )

        assertSame(DuskMediaError.NETWORK, DuskMediaErrorMapper.map(exception))
    }
}
