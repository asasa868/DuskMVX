/**
 * @projectName com.lzq.dusk.core.i18n
 * @author Lzq
 * @date Created by Lzq on 2026/12/29 15:45
 * @version 2.11.5
 * @description 框架公开异常本地化增量、旧构造兼容与内部工厂测试
 */
package com.lzq.dusk.core.i18n

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.camera.capture.DuskCameraError
import com.lzq.dusk.camera.capture.DuskCameraException
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.update.DuskUpdateError
import com.lzq.dusk.core.update.DuskUpdateException
import com.lzq.dusk.media.player.DuskMediaException
import com.lzq.dusk.network.http.DuskHttpStatusException
import com.lzq.dusk.network.http.DuskNetworkTimeoutException
import com.lzq.dusk.storage.crypto.DuskCryptoException
import com.lzq.dusk.storage.keyvalue.KeyValueDecodeException
import com.lzq.dusk.work.runtime.DuskWorkException
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "zh-rCN")
class DuskLocalizedExceptionTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        originalLocale = Locale.getDefault()
        DuskContainer.reset()
        DuskContainer.current().application = application
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
        Locale.setDefault(originalLocale)
    }

    @Test
    fun updatePublicConstructorsPreserveMessagesAndMapEveryReason() {
        val cases = listOf(
            GenericCase(
                DuskUpdateError.VERIFICATION_FAILED,
                "dusk_error_update_verification_failed",
                "更新包校验失败",
                "Update verification failed.",
            ),
            GenericCase(
                DuskUpdateError.PACKAGE_MISMATCH,
                "dusk_error_update_package_mismatch",
                "安装包与当前应用不匹配",
                "APK package does not match this app.",
            ),
            GenericCase(
                DuskUpdateError.VERSION_TOO_LOW,
                "dusk_error_update_version_too_low",
                "安装包版本低于更新要求",
                "APK version is lower than required.",
            ),
            GenericCase(
                DuskUpdateError.INSTALLER_MISSING,
                "dusk_error_update_installer_missing",
                "系统没有可处理 APK 安装的应用",
                "No application is available to install APKs.",
            ),
            GenericCase(
                DuskUpdateError.DOWNLOAD_FAILED,
                "dusk_error_update_download_failed",
                "更新包下载失败",
                "Failed to download the update.",
            ),
        )
        val cause = IllegalStateException("update root")

        assertEquals(
            listOf(
                "VERIFICATION_FAILED",
                "PACKAGE_MISMATCH",
                "VERSION_TOO_LOW",
                "INSTALLER_MISSING",
                "DOWNLOAD_FAILED",
            ),
            DuskUpdateError.entries.map { it.name },
        )
        cases.forEach { case ->
            val error = DuskUpdateException(case.value as DuskUpdateError, "自定义更新说明", cause)

            assertEquals("自定义更新说明", error.message)
            assertEquals(cause, error.cause)
            assertLocalized(error, case)
        }
    }

    @Test
    fun cameraPublicConstructorsPreserveMessagesAndMapEveryReason() {
        val cases = listOf(
            GenericCase(
                DuskCameraError.PERMISSION_DENIED,
                "dusk_error_camera_permission_denied",
                "缺少相机权限",
                "Camera permission denied.",
            ),
            GenericCase(
                DuskCameraError.UNAVAILABLE,
                "dusk_error_camera_unavailable",
                "相机不可用",
                "Camera unavailable.",
            ),
            GenericCase(
                DuskCameraError.CAPTURE_FAILED,
                "dusk_error_camera_capture_failed",
                "拍照失败",
                "Photo capture failed.",
            ),
            GenericCase(
                DuskCameraError.RECORDING_FAILED,
                "dusk_error_camera_recording_failed",
                "录像失败",
                "Recording failed.",
            ),
            GenericCase(
                DuskCameraError.UNKNOWN,
                "dusk_error_camera_unknown",
                "相机发生未知错误",
                "Unknown camera error.",
            ),
        )
        val cause = IllegalArgumentException("camera root")

        assertEquals(
            listOf(
                "PERMISSION_DENIED",
                "UNAVAILABLE",
                "CAPTURE_FAILED",
                "RECORDING_FAILED",
                "UNKNOWN",
            ),
            DuskCameraError.entries.map { it.name },
        )
        cases.forEach { case ->
            val error = DuskCameraException(case.value as DuskCameraError, "自定义相机说明", cause)

            assertEquals("自定义相机说明", error.message)
            assertEquals(cause, error.cause)
            assertLocalized(error, case)
        }
    }

    @Test
    fun simplePublicExceptionsPreserveMessagesAndExposeGenericKeys() {
        val cause = IllegalStateException("root")
        val work = DuskWorkException("自定义后台说明", cause)
        val media = DuskMediaException("自定义媒体说明", cause)
        val timeout = DuskNetworkTimeoutException("自定义超时说明", cause)

        assertEquals("自定义后台说明", work.message)
        assertEquals("自定义媒体说明", media.message)
        assertEquals("自定义超时说明", timeout.message)
        assertEquals(cause, work.cause)
        assertEquals(cause, media.cause)
        assertEquals(cause, timeout.cause)

        assertLocalized(
            work,
            GenericCase(DuskWorkException::class.java.simpleName, "dusk_error_work_failed", "后台任务失败", "Background task failed."),
        )
        assertLocalized(
            media,
            GenericCase(DuskMediaException::class.java.simpleName, "dusk_error_media_failed", "媒体操作失败", "Media operation failed."),
        )
        assertLocalized(
            timeout,
            GenericCase(
                DuskNetworkTimeoutException::class.java.simpleName,
                "dusk_error_network_timeout",
                "网络请求超时",
                "Network request timed out.",
            ),
        )
    }

    @Test
    fun httpStatusDefaultsToLocalizedStatusAndPreservesCustomMessage() {
        val defaultError = DuskHttpStatusException(503)
        val customError = DuskHttpStatusException(404, "自定义 HTTP 状态")

        assertEquals("HTTP 状态码 503", defaultError.message)
        assertEquals("自定义 HTTP 状态", customError.message)
        assertLocalized(
            defaultError,
            GenericCase(
                defaultError.statusCode,
                "dusk_error_http_result_http_status_code",
                "HTTP 状态码 503",
                "HTTP status code 503",
            ),
        )
    }

    @Test
    fun cryptoPublicConstructorsKeepLegacyMessagesAndMapExactKeys() {
        val cause = SecurityException("crypto root")
        val cases = listOf(
            DuskCryptoException.KeysetUnavailable(cause) to GenericCase(
                "keyset",
                "dusk_error_crypto_encryption_keyset_unavailable",
                "加密密钥集不可用",
                "Encryption keyset is unavailable.",
            ),
            DuskCryptoException.EncryptFailed(cause) to GenericCase(
                "encrypt",
                "dusk_error_crypto_failed_encrypt_sensitive_data",
                "敏感数据加密失败",
                "Failed to encrypt sensitive data.",
            ),
            DuskCryptoException.DecryptFailed(cause) to GenericCase(
                "decrypt",
                "dusk_error_crypto_failed_decrypt_sensitive_data",
                "敏感数据解密失败",
                "Failed to decrypt sensitive data.",
            ),
            DuskCryptoException.CorruptedPayload(cause) to GenericCase(
                "corrupt",
                "dusk_error_crypto_encrypted_sensitive_data_corrupted",
                "敏感数据密文已损坏",
                "Encrypted sensitive data is corrupted.",
            ),
        )

        cases.forEach { (error, case) ->
            assertEquals(case.chinese, error.message)
            assertEquals(cause, error.cause)
            assertLocalized(error, case)
        }
        DuskCryptoException.KeysetUnavailable()
        DuskCryptoException.EncryptFailed()
        DuskCryptoException.DecryptFailed()
        DuskCryptoException.CorruptedPayload()
    }

    @Test
    fun keyValueDecodeExceptionSetsStableKeyAndKeepsRawOutOfMessage() {
        val cause = IllegalArgumentException("decode root")
        val error = KeyValueDecodeException("token", "raw-secret-value", cause)

        assertEquals("键 token 的值无法解码", error.message)
        assertFalse(error.message!!.contains("raw-secret-value"))
        assertEquals("raw-secret-value", error.raw)
        assertLocalized(
            error,
            GenericCase(
                "token",
                "dusk_error_storage_cannot_decode_value_key",
                "键 token 的值无法解码",
                "Cannot decode the value for key token.",
            ),
        )
    }

    @Test
    fun internalFactoriesBuildLocalizedMessagesAndExactKeys() {
        val cause = IllegalStateException("factory root")
        val update = DuskUpdateException.fromKey(
            DuskUpdateError.VERIFICATION_FAILED,
            DuskErrorKey("dusk_error_update_url_must_use_https"),
            "http://example.com",
            cause = cause,
        )
        val camera = DuskCameraException.fromKey(
            DuskCameraError.PERMISSION_DENIED,
            DuskErrorKey("dusk_error_camera_missing_permission"),
            "CAMERA",
            cause = cause,
        )
        val work = DuskWorkException.fromKey(
            DuskErrorKey("dusk_error_work_download_failed"),
            "marker",
            cause = cause,
        )
        val media = DuskMediaException.fromKey(
            DuskErrorKey("dusk_error_media_cache_bytes_positive"),
            0,
            cause = cause,
        )
        val timeout = DuskNetworkTimeoutException.fromKey(
            DuskErrorKey("dusk_error_network_timeout"),
            cause = cause,
        )
        val http = DuskHttpStatusException.fromKey(
            503,
            DuskErrorKey("dusk_error_sse_connection_failed_http"),
            503,
            cause = cause,
        )
        val keyset = DuskCryptoException.KeysetUnavailable.fromKey(cause = cause)
        val encrypt = DuskCryptoException.EncryptFailed.fromKey(cause = cause)
        val decrypt = DuskCryptoException.DecryptFailed.fromKey(cause = cause)
        val corrupted = DuskCryptoException.CorruptedPayload.fromKey(cause = cause)

        assertEquals("更新地址必须使用 https：http://example.com", update.message)
        assertEquals("缺少权限：CAMERA", camera.message)
        assertEquals("下载失败：marker", work.message)
        assertEquals("cacheBytes 必须大于 0，实际为 0", media.message)
        assertEquals("网络请求超时", timeout.message)
        assertEquals("SSE 连接失败：HTTP 503", http.message)
        assertEquals("加密密钥集不可用", keyset.message)
        assertEquals("敏感数据加密失败", encrypt.message)
        assertEquals("敏感数据解密失败", decrypt.message)
        assertEquals("敏感数据密文已损坏", corrupted.message)
        assertEquals(cause, update.cause)
        assertEquals(cause, camera.cause)
        assertEquals(cause, work.cause)
        assertEquals(cause, media.cause)
        assertEquals(cause, timeout.cause)
        assertEquals(cause, http.cause)
        assertEquals(503, http.statusCode)

        assertLocalized(
            update,
            GenericCase(
                DuskUpdateError.VERIFICATION_FAILED,
                "dusk_error_update_url_must_use_https",
                "更新地址必须使用 https：http://example.com",
                "Update URL must use https: http://example.com.",
            ),
        )
        assertLocalized(
            camera,
            GenericCase(
                DuskCameraError.PERMISSION_DENIED,
                "dusk_error_camera_missing_permission",
                "缺少权限：CAMERA",
                "Missing permission: CAMERA",
            ),
        )
        assertLocalized(
            work,
            GenericCase(
                DuskWorkException::class.java.simpleName,
                "dusk_error_work_download_failed",
                "下载失败：marker",
                "Download failed: marker.",
            ),
        )
        assertLocalized(
            media,
            GenericCase(
                DuskMediaException::class.java.simpleName,
                "dusk_error_media_cache_bytes_positive",
                "cacheBytes 必须大于 0，实际为 0",
                "cacheBytes must be greater than 0 (actual: 0).",
            ),
        )
        assertLocalized(
            timeout,
            GenericCase(
                DuskNetworkTimeoutException::class.java.simpleName,
                "dusk_error_network_timeout",
                "网络请求超时",
                "Network request timed out.",
            ),
        )
        assertLocalized(
            http,
            GenericCase(
                503,
                "dusk_error_sse_connection_failed_http",
                "SSE 连接失败：HTTP 503",
                "SSE connection failed: HTTP 503.",
            ),
        )
        assertLocalized(
            keyset,
            GenericCase(
                "keyset",
                "dusk_error_crypto_encryption_keyset_unavailable",
                "加密密钥集不可用",
                "Encryption keyset is unavailable.",
            ),
        )
        assertLocalized(
            encrypt,
            GenericCase(
                "encrypt",
                "dusk_error_crypto_failed_encrypt_sensitive_data",
                "敏感数据加密失败",
                "Failed to encrypt sensitive data.",
            ),
        )
        assertLocalized(
            decrypt,
            GenericCase(
                "decrypt",
                "dusk_error_crypto_failed_decrypt_sensitive_data",
                "敏感数据解密失败",
                "Failed to decrypt sensitive data.",
            ),
        )
        assertLocalized(
            corrupted,
            GenericCase(
                "corrupt",
                "dusk_error_crypto_encrypted_sensitive_data_corrupted",
                "敏感数据密文已损坏",
                "Encrypted sensitive data is corrupted.",
            ),
        )
    }

    @Test
    fun internalFactoriesKeepArgumentsWhenApplicationIsUnavailable() {
        DuskContainer.current().application = null
        val cause = IllegalStateException("root")

        val work = DuskWorkException.fromKey(
            DuskErrorKey("dusk_error_work_download_failed"),
            "marker",
            cause = cause,
        )
        val http = DuskHttpStatusException(503)
        val decode = KeyValueDecodeException("token", "raw-secret", cause)

        assertEquals("dusk_error_work_download_failed: marker", work.message)
        assertEquals("dusk_error_work_download_failed", work.localizedMessage())
        assertEquals("dusk_error_http_result_http_status_code: 503", http.message)
        assertEquals("dusk_error_http_result_http_status_code", http.localizedMessage())
        assertEquals("dusk_error_storage_cannot_decode_value_key: token", decode.message)
        assertFalse(decode.message!!.contains("raw-secret"))
        assertEquals("dusk_error_storage_cannot_decode_value_key", decode.localizedMessage())
    }

    private fun assertLocalized(error: DuskLocalizedException, case: GenericCase) {
        assertEquals(case.key, error.errorKey.value)
        assertEquals(case.chinese, error.localizedMessage(application))

        DuskContainer.current().appearanceController.setAppLocales(listOf("en"))
        assertEquals(case.english, error.localizedMessage(application))

        DuskContainer.current().appearanceController.setAppLocales(emptyList())
        assertEquals(case.chinese, error.localizedMessage(application))
    }

    private data class GenericCase(
        val value: Any,
        val key: String,
        val chinese: String,
        val english: String,
    )
}
