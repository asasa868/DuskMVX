/**
 * @projectName com.lzq.dusk.core.i18n
 * @author Lzq
 * @date Created by Lzq on 2026/12/29 15:40
 * @version 2.11.5
 * @description 框架错误与文本资源的稳定键和多语言解析入口
 */
package com.lzq.dusk.core.i18n

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.annotation.AnyThread
import com.lzq.dusk.R
import com.lzq.dusk.core.di.DuskContainer

/**
 * 稳定的框架资源键。
 *
 * [value] 是资源名，可用于日志和崩溃上报；不要把它当作业务错误码，也不要依赖文案内容判分支。
 */
@JvmInline
value class DuskErrorKey(val value: String)

/**
 * 可提供稳定资源键并按当前语言重新解析文案的异常。
 *
 * [localizedMessage] 每次调用都会重新选择语言资源，不受异常构造时 `message` 快照影响。
 */
@AnyThread
interface DuskLocalizedException {
    /** 稳定的资源键。 */
    val errorKey: DuskErrorKey

    /**
     * 按当前语言解析异常文案。
     *
     * @param context 显式上下文；为空时使用框架容器保存的应用上下文。
     * @return 无法解析时返回 [DuskErrorKey.value]。
     */
    fun localizedMessage(context: Context? = null): String
}

/**
 * 主库错误与文本资源解析器。
 *
 * 每次调用按当前语言重新解析，不缓存最终字符串；只读取主库自己的资源表。
 */
@AnyThread
object DuskErrorText {
    /** 初始化配置冻结期间的临时应用上下文，只对当前线程生效。 */
    private val initializationContext = ThreadLocal<Context?>()

    /**
     * 解析主库资源键。
     *
     * 显式 [context] 优先；为空时使用当前容器保存的应用上下文。应用语言的资源覆盖与
     * `DuskAppearanceController.localizer` 和 `DuskAppTheme` 保持一致，覆盖 API 26–32。
     * 无上下文、未初始化、未知键、资源缺失或格式失败时返回 [DuskErrorKey.value]，不抛出异常。
     *
     * @param context 可选的显式上下文。
     * @param key 稳定的资源键。
     * @param args 与译文位置占位符对应的参数。
     * @return 当前语言的文案，失败时返回资源键本身。
     */
    @JvmStatic
    @JvmName("resolve")
    fun resolve(
        context: Context? = null,
        key: DuskErrorKey,
        vararg args: Any?,
    ): String = resolveOrNull(context, key, args) ?: key.value

    /**
     * 返回已应用当前应用语言配置的应用上下文，供框架伴随模块解析自身资源。
     *
     * 返回值只用于资源解析，不应被宿主长期持有或当作业务上下文使用；应用未初始化、
     * 容器未绑定应用或创建本地化上下文失败时返回空值，不抛出异常。
     */
    @JvmStatic
    fun localizedApplicationContext(): Context? = runCatching {
        val host = DuskContainer.current().application ?: return@runCatching null
        localizedContext(host)
    }.getOrNull()

    /**
     * 供后续调用点替换使用的窄入口。
     *
     * @param key 稳定的资源键名。
     * @param args 与译文位置占位符对应的参数。
     * @return 当前语言的文案，失败时返回键名。
     */
    internal fun resolveKey(key: String, vararg args: Any?): String =
        resolve(null, DuskErrorKey(key), *args)

    /**
     * 供后续调用点替换使用的带上下文窄入口。
     *
     * @param context 可选的显式上下文。
     * @param key 稳定的资源键名。
     * @param args 与译文位置占位符对应的参数。
     * @return 当前语言的文案，失败时返回键名。
     */
    internal fun resolveKey(context: Context?, key: String, vararg args: Any?): String =
        resolve(context, DuskErrorKey(key), *args)

    /**
     * 生成异常构造时的文案快照。
     *
     * 资源不可用时保留稳定键和动态参数，避免 `message` 丢失定位所需的值；需要严格回退键时使用 [resolve]。
     */
    internal fun resolveMessage(key: DuskErrorKey, vararg args: Any?): String =
        resolveMessage(null, key, *args)

    /**
     * 生成异常构造时的文案快照，并允许显式指定上下文。
     */
    internal fun resolveMessage(
        context: Context?,
        key: DuskErrorKey,
        vararg args: Any?,
    ): String = resolveOrNull(context, key, args) ?: fallbackMessage(key, args)

    /**
     * 在初始化配置冻结期间临时提供应用上下文。
     *
     * 配置校验早于 Core 插件装配应用上下文，若没有该临时上下文，插件冲突与依赖错误的动态参数会丢失。
     */
    internal fun <T> withInitializationContext(context: Context, block: () -> T): T {
        val previous = initializationContext.get()
        initializationContext.set(context)
        return try {
            block()
        } finally {
            if (previous == null) initializationContext.remove() else initializationContext.set(previous)
        }
    }

    private fun resolveOrNull(
        context: Context?,
        key: DuskErrorKey,
        args: Array<out Any?>,
    ): String? {
        val resourceId = resourceId(key.value) ?: return null
        return runCatching {
            val host = context
                ?: initializationContext.get()
                ?: DuskContainer.current().application
                ?: return@runCatching null
            val resources = localizedResources(host)
            resources.getString(resourceId, *args)
        }.getOrNull()
    }

    private fun localizedResources(context: Context): Resources {
        return localizedContext(context).resources
    }

    private fun localizedContext(context: Context): Context {
        val tags = DuskContainer.current().appearanceController.appLocales.value
        if (tags.isEmpty()) return context
        val configuration = Configuration(context.resources.configuration).apply {
            setLocales(LocaleList.forLanguageTags(tags.joinToString(",")))
        }
        return context.createConfigurationContext(configuration)
    }

    private fun fallbackMessage(key: DuskErrorKey, args: Array<out Any?>): String {
        if (args.isEmpty()) return key.value
        return "${key.value}: ${args.joinToString(", ") { it?.toString() ?: "null" }}"
    }

    private fun resourceId(key: String): Int? = when (key) {
        "dusk_error_framework_not_initialized" -> R.string.dusk_error_framework_not_initialized
        "dusk_error_auth_passkey_sign_requires_requestjson" -> R.string.dusk_error_auth_passkey_sign_requires_requestjson
        "dusk_error_camera_startup_was_cancelled" -> R.string.dusk_error_camera_startup_was_cancelled
        "dusk_error_camera_duskcamera_not_started_call_start_first" -> R.string.dusk_error_camera_duskcamera_not_started_call_start_first
        "dusk_error_camera_cannot_take_photo_while_recording" -> R.string.dusk_error_camera_cannot_take_photo_while_recording
        "dusk_error_camera_failed_take_photo" -> R.string.dusk_error_camera_failed_take_photo
        "dusk_error_camera_recording_requires_camera_audio_permissions" -> R.string.dusk_error_camera_recording_requires_camera_audio_permissions
        "dusk_error_camera_not_ready_cannot_start_recording" -> R.string.dusk_error_camera_not_ready_cannot_start_recording
        "dusk_error_camera_failed_start_recording" -> R.string.dusk_error_camera_failed_start_recording
        "dusk_error_camera_there_no_active_recording" -> R.string.dusk_error_camera_there_no_active_recording
        "dusk_error_camera_failed_stop_recording" -> R.string.dusk_error_camera_failed_stop_recording
        "dusk_error_camera_missing_permission" -> R.string.dusk_error_camera_missing_permission
        "dusk_error_camera_released" -> R.string.dusk_error_camera_released
        "dusk_error_camera_engine_has_been_released" -> R.string.dusk_error_camera_engine_has_been_released
        "dusk_error_camera_not_ready_cannot_take_photo" -> R.string.dusk_error_camera_not_ready_cannot_take_photo
        "dusk_error_camera_photo_capture_result_missing_saved_uri" -> R.string.dusk_error_camera_photo_capture_result_missing_saved_uri
        "dusk_error_camera_not_ready_cannot_record" -> R.string.dusk_error_camera_not_ready_cannot_record
        "dusk_error_camera_recording_failed_error_code" -> R.string.dusk_error_camera_recording_failed_error_code
        "dusk_error_camera_recording_result_missing_saved_uri" -> R.string.dusk_error_camera_recording_result_missing_saved_uri
        "dusk_error_camera_yuv_planes_required" -> R.string.dusk_error_camera_yuv_planes_required
        "dusk_error_camera_dimensions_positive" -> R.string.dusk_error_camera_dimensions_positive
        "dusk_error_camera_has_been_released_cannot_record" -> R.string.dusk_error_camera_has_been_released_cannot_record
        "dusk_error_camera_previous_recording_unfinished" -> R.string.dusk_error_camera_previous_recording_unfinished
        "dusk_error_camera_photo_quality_range" -> R.string.dusk_error_camera_photo_quality_range
        "dusk_error_camera_not_installed" -> R.string.dusk_error_camera_not_installed
        "dusk_error_adaptive_bounded_size_required" -> R.string.dusk_error_adaptive_bounded_size_required
        "dusk_error_di_dependency_binding_not_found_type_tag_register" -> R.string.dusk_error_di_dependency_binding_not_found_type_tag_register
        "dusk_error_notification_channel_id_required" -> R.string.dusk_error_notification_channel_id_required
        "dusk_error_notification_channel_name_required" -> R.string.dusk_error_notification_channel_name_required
        "dusk_error_notification_sound_uri_required" -> R.string.dusk_error_notification_sound_uri_required
        "dusk_error_notification_group_id_required" -> R.string.dusk_error_notification_group_id_required
        "dusk_error_notification_group_name_required" -> R.string.dusk_error_notification_group_name_required
        "dusk_error_notification_core_not_initialized" -> R.string.dusk_error_notification_core_not_initialized
        "dusk_error_notification_channels_unsupported" -> R.string.dusk_error_notification_channels_unsupported
        "dusk_error_notification_initialize_core_plugin_first" -> R.string.dusk_error_notification_initialize_core_plugin_first
        "dusk_error_notification_icon_title_required" -> R.string.dusk_error_notification_icon_title_required
        "dusk_error_notification_image_recycled" -> R.string.dusk_error_notification_image_recycled
        "dusk_error_notification_progress_out_of_range" -> R.string.dusk_error_notification_progress_out_of_range
        "dusk_error_plugin_replace_id_mismatch" -> R.string.dusk_error_plugin_replace_id_mismatch
        "dusk_error_plugin_disable_id_required" -> R.string.dusk_error_plugin_disable_id_required
        "dusk_error_plugin_install_id_required" -> R.string.dusk_error_plugin_install_id_required
        "dusk_error_plugin_duplicate_install" -> R.string.dusk_error_plugin_duplicate_install
        "dusk_error_plugin_install_replace_conflict" -> R.string.dusk_error_plugin_install_replace_conflict
        "dusk_error_plugin_install_disable_conflict" -> R.string.dusk_error_plugin_install_disable_conflict
        "dusk_error_plugin_duplicate_replace" -> R.string.dusk_error_plugin_duplicate_replace
        "dusk_error_plugin_replace_disable_conflict" -> R.string.dusk_error_plugin_replace_disable_conflict
        "dusk_error_plugin_replace_not_default" -> R.string.dusk_error_plugin_replace_not_default
        "dusk_error_plugin_self_dependency" -> R.string.dusk_error_plugin_self_dependency
        "dusk_error_plugin_dependency_unregistered" -> R.string.dusk_error_plugin_dependency_unregistered
        "dusk_error_plugin_startup_depends_on_deferred" -> R.string.dusk_error_plugin_startup_depends_on_deferred
        "dusk_error_plugin_dependency_cycle" -> R.string.dusk_error_plugin_dependency_cycle
        "dusk_error_plugin_builtin_id_required" -> R.string.dusk_error_plugin_builtin_id_required
        "dusk_error_plugin_dependency_skipped" -> R.string.dusk_error_plugin_dependency_skipped
        "dusk_error_plugin_initialization_incomplete" -> R.string.dusk_error_plugin_initialization_incomplete
        "dusk_error_share_files_required" -> R.string.dusk_error_share_files_required
        "dusk_error_share_file_path_invalid" -> R.string.dusk_error_share_file_path_invalid
        "dusk_error_share_file_not_found" -> R.string.dusk_error_share_file_not_found
        "dusk_error_share_directory_path_invalid" -> R.string.dusk_error_share_directory_path_invalid
        "dusk_error_share_file_outside_directory" -> R.string.dusk_error_share_file_outside_directory
        "dusk_error_shortcut_fields_required" -> R.string.dusk_error_shortcut_fields_required
        "dusk_error_shortcut_target_required" -> R.string.dusk_error_shortcut_target_required
        "dusk_error_shortcut_id_required" -> R.string.dusk_error_shortcut_id_required
        "dusk_error_feature_flag_key_required" -> R.string.dusk_error_feature_flag_key_required
        "dusk_error_offline_ttl_negative" -> R.string.dusk_error_offline_ttl_negative
        "dusk_error_page_list_maximum_restore_page_count_must_positive" -> R.string.dusk_error_page_list_maximum_restore_page_count_must_positive
        "dusk_error_retry_max_attempts_low" -> R.string.dusk_error_retry_max_attempts_low
        "dusk_error_retry_initial_delay_negative" -> R.string.dusk_error_retry_initial_delay_negative
        "dusk_error_retry_max_delay_below_initial" -> R.string.dusk_error_retry_max_delay_below_initial
        "dusk_error_retry_multiplier_low" -> R.string.dusk_error_retry_multiplier_low
        "dusk_error_retry_jitter_range" -> R.string.dusk_error_retry_jitter_range
        "dusk_error_activity_contract_output_unit_only" -> R.string.dusk_error_activity_contract_output_unit_only
        "dusk_error_activity_contract_input_unit_only" -> R.string.dusk_error_activity_contract_input_unit_only
        "dusk_error_scoped_storage_input_open_failed" -> R.string.dusk_error_scoped_storage_input_open_failed
        "dusk_error_scoped_storage_output_open_failed" -> R.string.dusk_error_scoped_storage_output_open_failed
        "dusk_error_update_apk_size_mismatch_expected_bytes_actual_bytes" -> R.string.dusk_error_update_apk_size_mismatch_expected_bytes_actual_bytes
        "dusk_error_update_no_update_record_found_apk_obtain_through" -> R.string.dusk_error_update_no_update_record_found_apk_obtain_through
        "dusk_error_update_apk_outside_fileprovider_shared_directories" -> R.string.dusk_error_update_apk_outside_fileprovider_shared_directories
        "dusk_error_update_no_application_available_install_apks" -> R.string.dusk_error_update_no_application_available_install_apks
        "dusk_error_update_url_must_use_https" -> R.string.dusk_error_update_url_must_use_https
        "dusk_error_update_sha256_must_64_character_hexadecimal_string" -> R.string.dusk_error_update_sha256_must_64_character_hexadecimal_string
        "dusk_error_update_versioncode_must_greater_than_0" -> R.string.dusk_error_update_versioncode_must_greater_than_0
        "dusk_error_update_sizebytes_must_not_negative" -> R.string.dusk_error_update_sizebytes_must_not_negative
        "dusk_error_update_apk_does_not_exist" -> R.string.dusk_error_update_apk_does_not_exist
        "dusk_error_update_failed_compute_apk_sha_256" -> R.string.dusk_error_update_failed_compute_apk_sha_256
        "dusk_error_update_apk_sha_256_mismatch_expected_actual" -> R.string.dusk_error_update_apk_sha_256_mismatch_expected_actual
        "dusk_error_update_cannot_parse_apk_metadata" -> R.string.dusk_error_update_cannot_parse_apk_metadata
        "dusk_error_update_apk_package_does_not_match_application" -> R.string.dusk_error_update_apk_package_does_not_match_application
        "dusk_error_update_apk_version_code_lower_than_update_information" -> R.string.dusk_error_update_apk_version_code_lower_than_update_information
        "dusk_error_update_failed_download_apk" -> R.string.dusk_error_update_failed_download_apk
        "dusk_error_download_target_has_no_parent_directory" -> R.string.dusk_error_download_target_has_no_parent_directory
        "dusk_error_download_cannot_create_download_directory" -> R.string.dusk_error_download_cannot_create_download_directory
        "dusk_error_download_cannot_clean_up_temporary_download_file" -> R.string.dusk_error_download_cannot_clean_up_temporary_download_file
        "dusk_error_media_cache_bytes_positive" -> R.string.dusk_error_media_cache_bytes_positive
        "dusk_error_media_not_installed" -> R.string.dusk_error_media_not_installed
        "dusk_error_image_source_cache_key_required" -> R.string.dusk_error_image_source_cache_key_required
        "dusk_error_image_target_dimensions_positive" -> R.string.dusk_error_image_target_dimensions_positive
        "dusk_error_image_loader_recycled_bitmap" -> R.string.dusk_error_image_loader_recycled_bitmap
        "dusk_error_image_max_dimension_positive" -> R.string.dusk_error_image_max_dimension_positive
        "dusk_error_image_quality_range" -> R.string.dusk_error_image_quality_range
        "dusk_error_image_not_decodable" -> R.string.dusk_error_image_not_decodable
        "dusk_error_image_decode_failed" -> R.string.dusk_error_image_decode_failed
        "dusk_error_image_encode_failed" -> R.string.dusk_error_image_encode_failed
        "dusk_error_image_file_uri_missing_path" -> R.string.dusk_error_image_file_uri_missing_path
        "dusk_error_image_input_stream_open_failed" -> R.string.dusk_error_image_input_stream_open_failed
        "dusk_error_media_uri_must_not_blank" -> R.string.dusk_error_media_uri_must_not_blank
        "dusk_error_player_volume_must_finite" -> R.string.dusk_error_player_volume_must_finite
        "dusk_error_player_released" -> R.string.dusk_error_player_released
        "dusk_error_route_config_configuration_version_must_not_negative" -> R.string.dusk_error_route_config_configuration_version_must_not_negative
        "dusk_error_route_config_route_id_must_not_blank" -> R.string.dusk_error_route_config_route_id_must_not_blank
        "dusk_error_route_config_duplicate_route_id" -> R.string.dusk_error_route_config_duplicate_route_id
        "dusk_error_route_config_invalid_minimum_version_format" -> R.string.dusk_error_route_config_invalid_minimum_version_format
        "dusk_error_route_config_invalid_h5_host" -> R.string.dusk_error_route_config_invalid_h5_host
        "dusk_error_route_config_invalid_deep_link_scheme" -> R.string.dusk_error_route_config_invalid_deep_link_scheme
        "dusk_error_route_config_invalid_deep_link_host" -> R.string.dusk_error_route_config_invalid_deep_link_host
        "dusk_error_route_config_deep_link_path_must_start" -> R.string.dusk_error_route_config_deep_link_path_must_start
        "dusk_error_route_config_invalid_fallback_h5_url" -> R.string.dusk_error_route_config_invalid_fallback_h5_url
        "dusk_error_route_config_fallback_h5_url_must_use_https" -> R.string.dusk_error_route_config_fallback_h5_url_must_use_https
        "dusk_error_route_config_remote_version_lower" -> R.string.dusk_error_route_config_remote_version_lower
        "dusk_error_route_config_failed_read_route_configuration_cache" -> R.string.dusk_error_route_config_failed_read_route_configuration_cache
        "dusk_error_route_config_cache_invalid" -> R.string.dusk_error_route_config_cache_invalid
        "dusk_error_route_config_failed_fetch_remote_route_configuration" -> R.string.dusk_error_route_config_failed_fetch_remote_route_configuration
        "dusk_error_route_config_remote_route_configuration_empty" -> R.string.dusk_error_route_config_remote_route_configuration_empty
        "dusk_error_route_config_remote_invalid" -> R.string.dusk_error_route_config_remote_invalid
        "dusk_error_route_config_failed_write_route_configuration_cache" -> R.string.dusk_error_route_config_failed_write_route_configuration_cache
        "dusk_error_navigation_stack_empty_call_reset_root_set" -> R.string.dusk_error_navigation_stack_empty_call_reset_root_set
        "dusk_error_h5_page_not_allowed_h5_allowlist" -> R.string.dusk_error_h5_page_not_allowed_h5_allowlist
        "dusk_error_route_payload_page_id_must_not_blank" -> R.string.dusk_error_route_payload_page_id_must_not_blank
        "dusk_error_request_cancelled" -> R.string.dusk_error_request_cancelled
        "dusk_error_failover_no_url" -> R.string.dusk_error_failover_no_url
        "dusk_error_request_already_executed" -> R.string.dusk_error_request_already_executed
        "dusk_error_failover_least_one_backup_url_required" -> R.string.dusk_error_failover_least_one_backup_url_required
        "dusk_error_failover_backup_url_must_not_contain_leading_trailing" -> R.string.dusk_error_failover_backup_url_must_not_contain_leading_trailing
        "dusk_error_failover_backup_url_must_valid_http_https_url" -> R.string.dusk_error_failover_backup_url_must_valid_http_https_url
        "dusk_error_failover_failure_type_set_must_not_empty" -> R.string.dusk_error_failover_failure_type_set_must_not_empty
        "dusk_error_failover_cooldown_duration_must_not_negative" -> R.string.dusk_error_failover_cooldown_duration_must_not_negative
        "dusk_error_failover_probe_interval_must_not_negative" -> R.string.dusk_error_failover_probe_interval_must_not_negative
        "dusk_error_failover_attempts_at_least_two" -> R.string.dusk_error_failover_attempts_at_least_two
        "dusk_error_failover_idempotency_header_name_must_not_blank" -> R.string.dusk_error_failover_idempotency_header_name_must_not_blank
        "dusk_error_envelope_business_code_field_name_must_not" -> R.string.dusk_error_envelope_business_code_field_name_must_not
        "dusk_error_envelope_message_field_required" -> R.string.dusk_error_envelope_message_field_required
        "dusk_error_envelope_data_field_name_must_not_blank" -> R.string.dusk_error_envelope_data_field_name_must_not_blank
        "dusk_error_http_business_data_null_for_non_nullable" -> R.string.dusk_error_http_business_data_null_for_non_nullable
        "dusk_error_http_result_response_envelope_must_json_object" -> R.string.dusk_error_http_result_response_envelope_must_json_object
        "dusk_error_http_envelope_code_missing" -> R.string.dusk_error_http_envelope_code_missing
        "dusk_error_http_envelope_code_not_integer" -> R.string.dusk_error_http_envelope_code_not_integer
        "dusk_error_http_missing_business_data" -> R.string.dusk_error_http_missing_business_data
        "dusk_error_http_result_http_status_code" -> R.string.dusk_error_http_result_http_status_code
        "dusk_error_network_configure_non_blank_base_url_before_calling" -> R.string.dusk_error_network_configure_non_blank_base_url_before_calling
        "dusk_error_network_connect_timeout_must_greater_than_zero" -> R.string.dusk_error_network_connect_timeout_must_greater_than_zero
        "dusk_error_network_read_timeout_must_greater_than_zero" -> R.string.dusk_error_network_read_timeout_must_greater_than_zero
        "dusk_error_network_write_timeout_must_greater_than_zero" -> R.string.dusk_error_network_write_timeout_must_greater_than_zero
        "dusk_error_network_call_timeout_must_greater_than_zero" -> R.string.dusk_error_network_call_timeout_must_greater_than_zero
        "dusk_error_network_success_business_code_set_must_not_empty" -> R.string.dusk_error_network_success_business_code_set_must_not_empty
        "dusk_error_network_base_url_must_not_contain_leading_trailing" -> R.string.dusk_error_network_base_url_must_not_contain_leading_trailing
        "dusk_error_network_base_url_must_start_http_https" -> R.string.dusk_error_network_base_url_must_start_http_https
        "dusk_error_update_download_invalid_download_url" -> R.string.dusk_error_update_download_invalid_download_url
        "dusk_error_update_download_failed_create_download_client" -> R.string.dusk_error_update_download_failed_create_download_client
        "dusk_error_update_download_failed_http" -> R.string.dusk_error_update_download_failed_http
        "dusk_error_download_incomplete" -> R.string.dusk_error_download_incomplete
        "dusk_error_network_concrete_business_type_required" -> R.string.dusk_error_network_concrete_business_type_required
        "dusk_error_network_kotlin_metadata_required" -> R.string.dusk_error_network_kotlin_metadata_required
        "dusk_error_network_return_type_unreadable" -> R.string.dusk_error_network_return_type_unreadable
        "dusk_error_network_business_type_unresolved" -> R.string.dusk_error_network_business_type_unresolved
        "dusk_error_network_concrete_generic_signature_required" -> R.string.dusk_error_network_concrete_generic_signature_required
        "dusk_error_network_generic_signature_unsupported" -> R.string.dusk_error_network_generic_signature_unsupported
        "dusk_error_network_service_call_missing" -> R.string.dusk_error_network_service_call_missing
        "dusk_error_request_cancelled_2" -> R.string.dusk_error_request_cancelled_2
        "dusk_error_auth_max_refresh_attempts_positive" -> R.string.dusk_error_auth_max_refresh_attempts_positive
        "dusk_error_sse_connection_failed_http" -> R.string.dusk_error_sse_connection_failed_http
        "dusk_error_sse_read_timed_out" -> R.string.dusk_error_sse_read_timed_out
        "dusk_error_sse_call_timed_out" -> R.string.dusk_error_sse_call_timed_out
        "dusk_error_sse_line_limit_exceeded" -> R.string.dusk_error_sse_line_limit_exceeded
        "dusk_error_sse_event_data_limit_exceeded" -> R.string.dusk_error_sse_event_data_limit_exceeded
        "dusk_error_sse_field_name_limit_exceeded" -> R.string.dusk_error_sse_field_name_limit_exceeded
        "dusk_error_sse_field_value_limit_exceeded" -> R.string.dusk_error_sse_field_value_limit_exceeded
        "dusk_error_transfer_cannot_open_target_output_stream" -> R.string.dusk_error_transfer_cannot_open_target_output_stream
        "dusk_error_transfer_upload_request_must_include_request_body" -> R.string.dusk_error_transfer_upload_request_must_include_request_body
        "dusk_error_transfer_upload_failed_http" -> R.string.dusk_error_transfer_upload_failed_http
        "dusk_error_transfer_upload_timed_out" -> R.string.dusk_error_transfer_upload_timed_out
        "dusk_error_transfer_download_timed_out" -> R.string.dusk_error_transfer_download_timed_out
        "dusk_error_transfer_download_call_timed_out" -> R.string.dusk_error_transfer_download_call_timed_out
        "dusk_error_push_not_installed" -> R.string.dusk_error_push_not_installed
        "dusk_error_session_storage_name_must_not_blank" -> R.string.dusk_error_session_storage_name_must_not_blank
        "dusk_error_crypto_encryption_keyset_unavailable" -> R.string.dusk_error_crypto_encryption_keyset_unavailable
        "dusk_error_crypto_failed_encrypt_sensitive_data" -> R.string.dusk_error_crypto_failed_encrypt_sensitive_data
        "dusk_error_crypto_failed_decrypt_sensitive_data" -> R.string.dusk_error_crypto_failed_decrypt_sensitive_data
        "dusk_error_crypto_encrypted_sensitive_data_corrupted" -> R.string.dusk_error_crypto_encrypted_sensitive_data_corrupted
        "dusk_error_storage_key_required" -> R.string.dusk_error_storage_key_required
        "dusk_error_storage_cannot_decode_value_key" -> R.string.dusk_error_storage_cannot_decode_value_key
        "dusk_error_storage_feature_flag_cache_key_required" -> R.string.dusk_error_storage_feature_flag_cache_key_required
        "dusk_error_storage_database_name_must_not_blank" -> R.string.dusk_error_storage_database_name_must_not_blank
        "dusk_error_storage_room_builder_not_configured" -> R.string.dusk_error_storage_room_builder_not_configured
        "dusk_error_storage_plugin_not_installed" -> R.string.dusk_error_storage_plugin_not_installed
        "dusk_error_storage_auto_close_timeout_must_not_negative" -> R.string.dusk_error_storage_auto_close_timeout_must_not_negative
        "dusk_error_storage_default_datastore_close_failed" -> R.string.dusk_error_storage_default_datastore_close_failed
        "dusk_error_storage_configuration_reset_discard_stale_datastore" -> R.string.dusk_error_storage_configuration_reset_discard_stale_datastore
        "dusk_error_storage_default_datastore_close_timed_out" -> R.string.dusk_error_storage_default_datastore_close_timed_out
        "dusk_error_room_release_builds_cannot_enable_main_thread_queries" -> R.string.dusk_error_room_release_builds_cannot_enable_main_thread_queries
        "dusk_error_room_release_builds_cannot_use_destructive_migration" -> R.string.dusk_error_room_release_builds_cannot_use_destructive_migration
        "dusk_error_room_safety_guard_rejected_configuration" -> R.string.dusk_error_room_safety_guard_rejected_configuration
        "dusk_error_testing_advancing_time_must_not_negative" -> R.string.dusk_error_testing_advancing_time_must_not_negative
        "dusk_error_testing_state_sequence_mismatch_actual_expected" -> R.string.dusk_error_testing_state_sequence_mismatch_actual_expected
        "dusk_error_webview_message_type_unregistered" -> R.string.dusk_error_webview_message_type_unregistered
        "dusk_error_webview_data_directory_suffix_must_not_blank" -> R.string.dusk_error_webview_data_directory_suffix_must_not_blank
        "dusk_error_webview_data_directory_suffix_must_not_contain_path" -> R.string.dusk_error_webview_data_directory_suffix_must_not_contain_path
        "dusk_error_webview_timeout_must_greater_than_zero" -> R.string.dusk_error_webview_timeout_must_greater_than_zero
        "dusk_error_webview_only_secure_network_schemes_are_allowed" -> R.string.dusk_error_webview_only_secure_network_schemes_are_allowed
        "dusk_error_webview_source_unavailable" -> R.string.dusk_error_webview_source_unavailable
        "dusk_error_webview_source_server_returned_please_try_again" -> R.string.dusk_error_webview_source_server_returned_please_try_again
        "dusk_error_webview_certificate_invalid" -> R.string.dusk_error_webview_certificate_invalid
        "dusk_error_webview_recovery_exhausted" -> R.string.dusk_error_webview_recovery_exhausted
        "dusk_error_work_download_failed" -> R.string.dusk_error_work_download_failed
        "dusk_error_download_resume_range_rejected" -> R.string.dusk_error_download_resume_range_rejected
        "dusk_error_download_range_missing" -> R.string.dusk_error_download_range_missing
        "dusk_error_download_range_start_mismatch" -> R.string.dusk_error_download_range_start_mismatch
        "dusk_error_download_range_length_mismatch" -> R.string.dusk_error_download_range_length_mismatch
        "dusk_error_download_sha256_mismatch" -> R.string.dusk_error_download_sha256_mismatch
        "dusk_error_work_download_url_must_use_http_https" -> R.string.dusk_error_work_download_url_must_use_http_https
        "dusk_error_work_download_url_too_long" -> R.string.dusk_error_work_download_url_too_long
        "dusk_error_work_download_target_uri_must_include_scheme" -> R.string.dusk_error_work_download_target_uri_must_include_scheme
        "dusk_error_work_download_target_uri_too_long" -> R.string.dusk_error_work_download_target_uri_too_long
        "dusk_error_download_sha256_format_invalid" -> R.string.dusk_error_download_sha256_format_invalid
        "dusk_error_work_download_request_header_count_must_not_exceed" -> R.string.dusk_error_work_download_request_header_count_must_not_exceed
        "dusk_error_work_download_request_header_name_must_not_blank" -> R.string.dusk_error_work_download_request_header_name_must_not_blank
        "dusk_error_work_download_invalid_request_header_name" -> R.string.dusk_error_work_download_invalid_request_header_name
        "dusk_error_download_header_value_newline" -> R.string.dusk_error_download_header_value_newline
        "dusk_error_download_range_header_reserved" -> R.string.dusk_error_download_range_header_reserved
        "dusk_error_download_headers_too_large" -> R.string.dusk_error_download_headers_too_large
        "dusk_error_work_download_missing_download_url" -> R.string.dusk_error_work_download_missing_download_url
        "dusk_error_work_download_missing_target_uri" -> R.string.dusk_error_work_download_missing_target_uri
        "dusk_error_work_download_cannot_open_target_uri" -> R.string.dusk_error_work_download_cannot_open_target_uri
        "dusk_error_work_download_failed_write_target_uri" -> R.string.dusk_error_work_download_failed_write_target_uri
        "dusk_error_work_operation_idempotency_key_must_not_blank" -> R.string.dusk_error_work_operation_idempotency_key_must_not_blank
        "dusk_error_work_operation_idempotency_key_too_long" -> R.string.dusk_error_work_operation_idempotency_key_too_long
        "dusk_error_work_operation_handler_id_must_not_blank" -> R.string.dusk_error_work_operation_handler_id_must_not_blank
        "dusk_error_work_operation_handler_id_too_long" -> R.string.dusk_error_work_operation_handler_id_too_long
        "dusk_error_work_payload_too_large" -> R.string.dusk_error_work_payload_too_large
        "dusk_error_work_operation_missing_handler_id" -> R.string.dusk_error_work_operation_missing_handler_id
        "dusk_error_work_operation_unregistered_handler" -> R.string.dusk_error_work_operation_unregistered_handler
        "dusk_error_work_not_installed" -> R.string.dusk_error_work_not_installed
        "dusk_error_work_unknown_error" -> R.string.dusk_error_work_unknown_error
        "dusk_error_work_max_download_retries_range" -> R.string.dusk_error_work_max_download_retries_range
        "dusk_error_work_operation_max_attempts_range" -> R.string.dusk_error_work_operation_max_attempts_range
        "dusk_error_update_verification_failed" -> R.string.dusk_error_update_verification_failed
        "dusk_error_update_package_mismatch" -> R.string.dusk_error_update_package_mismatch
        "dusk_error_update_version_too_low" -> R.string.dusk_error_update_version_too_low
        "dusk_error_update_installer_missing" -> R.string.dusk_error_update_installer_missing
        "dusk_error_update_download_failed" -> R.string.dusk_error_update_download_failed
        "dusk_error_camera_permission_denied" -> R.string.dusk_error_camera_permission_denied
        "dusk_error_camera_capture_failed" -> R.string.dusk_error_camera_capture_failed
        "dusk_error_camera_recording_failed" -> R.string.dusk_error_camera_recording_failed
        "dusk_error_camera_unavailable" -> R.string.dusk_error_camera_unavailable
        "dusk_error_camera_unknown" -> R.string.dusk_error_camera_unknown
        "dusk_error_work_failed" -> R.string.dusk_error_work_failed
        "dusk_error_media_failed" -> R.string.dusk_error_media_failed
        "dusk_error_network_timeout" -> R.string.dusk_error_network_timeout
        "dusk_text_auth_authentication" -> R.string.dusk_text_auth_authentication
        "dusk_text_action_cancel" -> R.string.dusk_text_action_cancel
        "dusk_text_scan_camera_permission_required_you_can_also_choose" -> R.string.dusk_text_scan_camera_permission_required_you_can_also_choose
        "dusk_text_scan_no_camera_available" -> R.string.dusk_text_scan_no_camera_available
        "dusk_text_scan_recognition_failed_please_try_again" -> R.string.dusk_text_scan_recognition_failed_please_try_again
        "dusk_text_scan_starting_camera" -> R.string.dusk_text_scan_starting_camera
        "dusk_text_scan_place_qr_code_inside_frame" -> R.string.dusk_text_scan_place_qr_code_inside_frame
        "dusk_text_scan_recognition_result" -> R.string.dusk_text_scan_recognition_result
        "dusk_text_scan_allow_camera_access" -> R.string.dusk_text_scan_allow_camera_access
        "dusk_text_scan_again" -> R.string.dusk_text_scan_again
        "dusk_text_action_retry" -> R.string.dusk_text_action_retry
        "dusk_text_scan_turn_flashlight_off" -> R.string.dusk_text_scan_turn_flashlight_off
        "dusk_text_scan_turn_flashlight" -> R.string.dusk_text_scan_turn_flashlight
        "dusk_text_scan_pick_gallery" -> R.string.dusk_text_scan_pick_gallery
        "dusk_text_action_confirm" -> R.string.dusk_text_action_confirm
        "dusk_text_overlay_loading" -> R.string.dusk_text_overlay_loading
        "dusk_text_notification_calls" -> R.string.dusk_text_notification_calls
        "dusk_text_notification_incoming_call_status_alerts" -> R.string.dusk_text_notification_incoming_call_status_alerts
        "dusk_text_notification_messages" -> R.string.dusk_text_notification_messages
        "dusk_text_channel_messages_description" -> R.string.dusk_text_channel_messages_description
        "dusk_text_notification_media_playback" -> R.string.dusk_text_notification_media_playback
        "dusk_text_notification_audio_video_playback_controls" -> R.string.dusk_text_notification_audio_video_playback_controls
        "dusk_text_notification_downloads" -> R.string.dusk_text_notification_downloads
        "dusk_text_notification_download_offline_task_progress_alerts" -> R.string.dusk_text_notification_download_offline_task_progress_alerts
        "dusk_text_share_dusk_shared_file" -> R.string.dusk_text_share_dusk_shared_file
        "dusk_text_share_file" -> R.string.dusk_text_share_file
        "dusk_text_debug_panel_local_data" -> R.string.dusk_text_debug_panel_local_data
        "dusk_text_debug_panel_refresh" -> R.string.dusk_text_debug_panel_refresh
        "dusk_text_debug_panel_show_sensitive_values" -> R.string.dusk_text_debug_panel_show_sensitive_values
        "dusk_text_debug_no_local_data" -> R.string.dusk_text_debug_no_local_data
        "dusk_text_debug_panel_datastore_read_failed" -> R.string.dusk_text_debug_panel_datastore_read_failed
        "dusk_text_debug_panel_room_read_failed" -> R.string.dusk_text_debug_panel_room_read_failed
        "dusk_text_debug_panel_datastore_entries" -> R.string.dusk_text_debug_panel_datastore_entries
        "dusk_text_debug_local_entry" -> R.string.dusk_text_debug_local_entry
        "dusk_text_debug_panel_room_tables" -> R.string.dusk_text_debug_panel_room_tables
        "dusk_text_debug_panel_table" -> R.string.dusk_text_debug_panel_table
        "dusk_text_debug_panel_read_failed" -> R.string.dusk_text_debug_panel_read_failed
        "dusk_text_debug_panel_no_data" -> R.string.dusk_text_debug_panel_no_data
        "dusk_text_debug_panel_data_exceeds_panel_limit_only_first_part" -> R.string.dusk_text_debug_panel_data_exceeds_panel_limit_only_first_part
        "dusk_text_debug_panel_hidden" -> R.string.dusk_text_debug_panel_hidden
        "dusk_text_debug_export_duskmvx_debugging_disabled_n" -> R.string.dusk_text_debug_export_duskmvx_debugging_disabled_n
        "dusk_text_debug_export_duskmvx_diagnostic_report" -> R.string.dusk_text_debug_export_duskmvx_diagnostic_report
        "dusk_text_debug_export_exported" -> R.string.dusk_text_debug_export_exported
        "dusk_text_debug_export_debugging_enabled_yes" -> R.string.dusk_text_debug_export_debugging_enabled_yes
        "dusk_text_debug_export_capture_active" -> R.string.dusk_text_debug_export_capture_active
        "dusk_text_debug_export_plugins" -> R.string.dusk_text_debug_export_plugins
        "dusk_text_debug_export_di_bindings" -> R.string.dusk_text_debug_export_di_bindings
        "dusk_text_debug_export_featureflags_overrides" -> R.string.dusk_text_debug_export_featureflags_overrides
        "dusk_text_debug_export_none" -> R.string.dusk_text_debug_export_none
        "dusk_text_debug_export_network_capture_records" -> R.string.dusk_text_debug_export_network_capture_records
        "dusk_text_debug_export_status_duration_ms_time" -> R.string.dusk_text_debug_export_status_duration_ms_time
        "dusk_text_debug_export_failed" -> R.string.dusk_text_debug_export_failed
        "dusk_text_debug_export_request_headers" -> R.string.dusk_text_debug_export_request_headers
        "dusk_text_debug_export_response_headers" -> R.string.dusk_text_debug_export_response_headers
        "dusk_text_debug_export_response_preview" -> R.string.dusk_text_debug_export_response_preview
        "dusk_text_debug_export_local_data_names_table_names_counts_only" -> R.string.dusk_text_debug_export_local_data_names_table_names_counts_only
        "dusk_text_debug_export_datastore_stores" -> R.string.dusk_text_debug_export_datastore_stores
        "dusk_text_debug_export_keys" -> R.string.dusk_text_debug_export_keys
        "dusk_text_debug_export_not_ready" -> R.string.dusk_text_debug_export_not_ready
        "dusk_text_debug_export_room_databases" -> R.string.dusk_text_debug_export_room_databases
        "dusk_text_debug_export_tables_names" -> R.string.dusk_text_debug_export_tables_names
        "dusk_text_diagnostics_length" -> R.string.dusk_text_diagnostics_length
        "dusk_text_diagnostics_unparseable_url_length" -> R.string.dusk_text_diagnostics_unparseable_url_length
        "dusk_text_player_controls_playback_failed" -> R.string.dusk_text_player_controls_playback_failed
        "dusk_text_player_controls_buffering" -> R.string.dusk_text_player_controls_buffering
        "dusk_text_player_controls_playback_progress" -> R.string.dusk_text_player_controls_playback_progress
        "dusk_text_player_controls_pause" -> R.string.dusk_text_player_controls_pause
        "dusk_text_player_controls_play" -> R.string.dusk_text_player_controls_play
        "dusk_text_player_controls_mute" -> R.string.dusk_text_player_controls_mute
        "dusk_text_player_controls_unmute" -> R.string.dusk_text_player_controls_unmute
        "dusk_text_player_controls_exit_fullscreen" -> R.string.dusk_text_player_controls_exit_fullscreen
        "dusk_text_player_controls_fullscreen" -> R.string.dusk_text_player_controls_fullscreen
        "dusk_text_player_controls_playback_volume" -> R.string.dusk_text_player_controls_playback_volume
        "dusk_text_work_download_downloading" -> R.string.dusk_text_work_download_downloading
        "dusk_text_work_download_downloaded" -> R.string.dusk_text_work_download_downloaded
        "dusk_text_work_download_downloading_2" -> R.string.dusk_text_work_download_downloading_2
        "dusk_text_work_channel_description" -> R.string.dusk_text_work_channel_description
        "dusk_text_work_background_tasks" -> R.string.dusk_text_work_background_tasks
        else -> null
    }
}
