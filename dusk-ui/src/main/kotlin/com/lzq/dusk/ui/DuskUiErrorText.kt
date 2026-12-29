/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date Created by Lzq on 2026/12/29 15:40
 * @version 2.11.5
 * @description 界面库错误与文本资源的独立多语言解析入口
 */
package com.lzq.dusk.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorKey

/**
 * 界面库错误与文本资源解析器。
 *
 * 复用主库的 [DuskErrorKey]，但只读取界面库自己的资源表；每个调用按当前语言重新解析，不缓存最终字符串。
 */
object DuskUiErrorText {
    /**
     * 解析界面库资源键。
     *
     * [context] 必须是当前界面上下文；应用语言覆盖沿用 `DuskContainer` 中
     * `DuskAppearanceController.appLocales` 的配置，覆盖 API 26–32。
     * 未知键、跨库键、资源缺失或格式失败时返回 [DuskErrorKey.value]，不抛出异常。
     *
     * @param context 当前界面上下文。
     * @param key 稳定的资源键。
     * @param args 与译文位置占位符对应的参数。
     * @return 当前语言的文案，失败时返回资源键本身。
     */
    @JvmStatic
    @JvmName("resolve")
    fun resolve(
        context: Context,
        key: DuskErrorKey,
        vararg args: Any?,
    ): String {
        val resourceId = resourceId(key.value) ?: return key.value
        return runCatching {
            val resources = localizedResources(context)
            resources.getString(resourceId, *args)
        }.getOrDefault(key.value)
    }

    private fun localizedResources(context: Context): Resources {
        val tags = DuskContainer.current().appearanceController.appLocales.value
        if (tags.isEmpty()) return context.resources
        val configuration = Configuration(context.resources.configuration).apply {
            setLocales(LocaleList.forLanguageTags(tags.joinToString(",")))
        }
        return context.createConfigurationContext(configuration).resources
    }

    private fun resourceId(key: String): Int? = when (key) {
        "dusk_ui_error_gallery_provide_image_description" -> R.string.dusk_ui_error_gallery_provide_image_description
        "dusk_ui_error_form_field_name_blank_duplicated" -> R.string.dusk_ui_error_form_field_name_blank_duplicated
        "dusk_ui_error_form_field_not_registered" -> R.string.dusk_ui_error_form_field_not_registered
        "dusk_ui_error_preview_font_scale_must_positive_finite" -> R.string.dusk_ui_error_preview_font_scale_must_positive_finite
        "dusk_ui_error_skin_dusk_color_missing_invalid" -> R.string.dusk_ui_error_skin_dusk_color_missing_invalid
        "dusk_ui_error_skin_color_opaque_required" -> R.string.dusk_ui_error_skin_color_opaque_required
        "dusk_ui_error_design_number_must_finite" -> R.string.dusk_ui_error_design_number_must_finite
        "dusk_ui_error_design_unsupported_design_number_type" -> R.string.dusk_ui_error_design_unsupported_design_number_type
        "dusk_ui_error_design_color_missing_non_finite" -> R.string.dusk_ui_error_design_color_missing_non_finite
        "dusk_ui_error_design_object_keys_must_strings" -> R.string.dusk_ui_error_design_object_keys_must_strings
        "dusk_ui_error_design_value_cannot_serialized" -> R.string.dusk_ui_error_design_value_cannot_serialized
        "dusk_ui_error_design_duplicate_design_token_id" -> R.string.dusk_ui_error_design_duplicate_design_token_id
        "dusk_ui_error_design_missing_design_font_declaration" -> R.string.dusk_ui_error_design_missing_design_font_declaration
        "dusk_ui_error_design_token_set_missing_has_unknown_ids" -> R.string.dusk_ui_error_design_token_set_missing_has_unknown_ids
        "dusk_ui_error_design_has_wrong_type" -> R.string.dusk_ui_error_design_has_wrong_type
        "dusk_ui_error_design_color_must_uppercase_8_digit_rgba" -> R.string.dusk_ui_error_design_color_must_uppercase_8_digit_rgba
        "dusk_ui_error_design_dimension_must_non_negative_finite" -> R.string.dusk_ui_error_design_dimension_must_non_negative_finite
        "dusk_ui_error_design_duration_must_not_negative" -> R.string.dusk_ui_error_design_duration_must_not_negative
        "dusk_ui_error_design_ratio_out_range" -> R.string.dusk_ui_error_design_ratio_out_range
        "dusk_ui_error_design_font_declaration_invalid" -> R.string.dusk_ui_error_design_font_declaration_invalid
        "dusk_ui_error_design_font_reference_missing_inconsistent" -> R.string.dusk_ui_error_design_font_reference_missing_inconsistent
        "dusk_ui_error_design_inherited_fields_are_invalid" -> R.string.dusk_ui_error_design_inherited_fields_are_invalid
        "dusk_ui_error_design_inherited_source_role_invalid" -> R.string.dusk_ui_error_design_inherited_source_role_invalid
        "dusk_ui_error_design_unreferenced_font_declarations_exist" -> R.string.dusk_ui_error_design_unreferenced_font_declarations_exist
        "dusk_ui_error_design_dusk_color_dynamic_color_missing_invalid" -> R.string.dusk_ui_error_design_dusk_color_dynamic_color_missing_invalid
        "dusk_ui_error_design_projection_path_conflict" -> R.string.dusk_ui_error_design_projection_path_conflict
        "dusk_ui_error_design_duplicate_projection_id" -> R.string.dusk_ui_error_design_duplicate_projection_id
        "dusk_ui_error_tokens_must_non_negative_finite_dimension" -> R.string.dusk_ui_error_tokens_must_non_negative_finite_dimension
        "dusk_ui_error_tokens_spacing" -> R.string.dusk_ui_error_tokens_spacing
        "dusk_ui_error_tokens_semantic_dimension" -> R.string.dusk_ui_error_tokens_semantic_dimension
        "dusk_ui_error_tokens_glass_theme_base_content_colors_must_opaque" -> R.string.dusk_ui_error_tokens_glass_theme_base_content_colors_must_opaque
        "dusk_ui_error_token_glass_contrast_unsatisfiable" -> R.string.dusk_ui_error_token_glass_contrast_unsatisfiable
        "dusk_ui_error_tokens_must_between_0_1" -> R.string.dusk_ui_error_tokens_must_between_0_1
        "dusk_ui_error_tokens_dusk_glass_config_pressscale_must_not_less" -> R.string.dusk_ui_error_tokens_dusk_glass_config_pressscale_must_not_less
        "dusk_ui_error_tokens_spring_damping_ratio_must_positive_finite" -> R.string.dusk_ui_error_tokens_spring_damping_ratio_must_positive_finite
        "dusk_ui_error_tokens_spring_stiffness_must_positive_finite" -> R.string.dusk_ui_error_tokens_spring_stiffness_must_positive_finite
        "dusk_ui_error_tokens_bezier_control_points_are_invalid" -> R.string.dusk_ui_error_tokens_bezier_control_points_are_invalid
        "dusk_ui_error_tokens_motion_durations_must_not_negative" -> R.string.dusk_ui_error_tokens_motion_durations_must_not_negative
        "dusk_ui_error_tokens_glass_policy_read_key_already_bound" -> R.string.dusk_ui_error_tokens_glass_policy_read_key_already_bound
        "dusk_ui_error_token_id_format_invalid" -> R.string.dusk_ui_error_token_id_format_invalid
        "dusk_ui_error_token_font_declaration_required" -> R.string.dusk_ui_error_token_font_declaration_required
        "dusk_ui_error_tokens_font_size_must_non_negative_finite_sp" -> R.string.dusk_ui_error_tokens_font_size_must_non_negative_finite_sp
        "dusk_ui_error_tokens_line_height_must_non_negative_finite_sp" -> R.string.dusk_ui_error_tokens_line_height_must_non_negative_finite_sp
        "dusk_ui_error_tokens_letter_spacing_must_finite_sp" -> R.string.dusk_ui_error_tokens_letter_spacing_must_finite_sp
        "dusk_ui_error_tokens_font_weight_must_between_1_1000" -> R.string.dusk_ui_error_tokens_font_weight_must_between_1_1000
        "dusk_ui_error_tokens_font_dusk_typography_not_registered" -> R.string.dusk_ui_error_tokens_font_dusk_typography_not_registered
        "dusk_ui_error_token_typography_inheritance_unresolved" -> R.string.dusk_ui_error_token_typography_inheritance_unresolved
        "dusk_ui_error_token_font_id_conflict" -> R.string.dusk_ui_error_token_font_id_conflict
        "dusk_ui_error_link_widget_title_description_must_not_empty" -> R.string.dusk_ui_error_link_widget_title_description_must_not_empty
        "dusk_ui_error_link_widget_select_explicit_target_destination" -> R.string.dusk_ui_error_link_widget_select_explicit_target_destination
        "dusk_ui_text_preview_dusk_ui" -> R.string.dusk_ui_text_preview_dusk_ui
        "dusk_ui_text_preview_dynamic_color_fallback" -> R.string.dusk_ui_text_preview_dynamic_color_fallback
        "dusk_ui_text_preview_static_glass_notice" -> R.string.dusk_ui_text_preview_static_glass_notice
        "dusk_ui_text_preview_gallery_colors" -> R.string.dusk_ui_text_preview_gallery_colors
        "dusk_ui_text_preview_gallery_typography" -> R.string.dusk_ui_text_preview_gallery_typography
        "dusk_ui_text_preview_gallery_dimensions" -> R.string.dusk_ui_text_preview_gallery_dimensions
        "dusk_ui_text_preview_gallery_motion" -> R.string.dusk_ui_text_preview_gallery_motion
        "dusk_ui_text_preview_gallery_glass" -> R.string.dusk_ui_text_preview_gallery_glass
        "dusk_ui_text_preview_gallery_components" -> R.string.dusk_ui_text_preview_gallery_components
        "dusk_ui_text_preview_gallery_forms" -> R.string.dusk_ui_text_preview_gallery_forms
        "dusk_ui_text_preview_gallery_settings" -> R.string.dusk_ui_text_preview_gallery_settings
        "dusk_ui_text_preview_gallery_theme_typography_aa_0123" -> R.string.dusk_ui_text_preview_gallery_theme_typography_aa_0123
        "dusk_ui_text_preview_gallery_play_settle_instantly_comparison" -> R.string.dusk_ui_text_preview_gallery_play_settle_instantly_comparison
        "dusk_ui_text_preview_gallery_play" -> R.string.dusk_ui_text_preview_gallery_play
        "dusk_ui_text_preview_gallery_settle_instantly" -> R.string.dusk_ui_text_preview_gallery_settle_instantly
        "dusk_ui_text_preview_gallery_static_material_live_sampling_off" -> R.string.dusk_ui_text_preview_gallery_static_material_live_sampling_off
        "dusk_ui_text_preview_gallery_glass_appearance_off" -> R.string.dusk_ui_text_preview_gallery_glass_appearance_off
        "dusk_ui_text_preview_gallery_high_contrast_fallback" -> R.string.dusk_ui_text_preview_gallery_high_contrast_fallback
        "dusk_ui_text_preview_gallery_reduced_motion" -> R.string.dusk_ui_text_preview_gallery_reduced_motion
        "dusk_ui_text_preview_gallery_fixed_color_blending" -> R.string.dusk_ui_text_preview_gallery_fixed_color_blending
        "dusk_ui_text_preview_gallery_preview_text" -> R.string.dusk_ui_text_preview_gallery_preview_text
        "dusk_ui_text_preview_gallery_action_button" -> R.string.dusk_ui_text_preview_gallery_action_button
        "dusk_ui_text_preview_gallery_neutral_card" -> R.string.dusk_ui_text_preview_gallery_neutral_card
        "dusk_ui_text_preview_gallery_text" -> R.string.dusk_ui_text_preview_gallery_text
        "dusk_ui_text_preview_gallery_error" -> R.string.dusk_ui_text_preview_gallery_error
        "dusk_ui_text_preview_gallery_enter_valid_content" -> R.string.dusk_ui_text_preview_gallery_enter_valid_content
        "dusk_ui_text_preview_gallery_disabled" -> R.string.dusk_ui_text_preview_gallery_disabled
        "dusk_ui_text_preview_gallery_switch" -> R.string.dusk_ui_text_preview_gallery_switch
        "dusk_ui_text_preview_gallery_checkbox" -> R.string.dusk_ui_text_preview_gallery_checkbox
        "dusk_ui_text_preview_gallery_preview_slider" -> R.string.dusk_ui_text_preview_gallery_preview_slider
        "dusk_ui_text_preview_gallery_option_1" -> R.string.dusk_ui_text_preview_gallery_option_1
        "dusk_ui_text_preview_gallery_option_2" -> R.string.dusk_ui_text_preview_gallery_option_2
        "dusk_ui_text_preview_gallery_neutral_form" -> R.string.dusk_ui_text_preview_gallery_neutral_form
        "dusk_ui_text_preview_gallery_save" -> R.string.dusk_ui_text_preview_gallery_save
        "dusk_ui_text_preview_gallery_name" -> R.string.dusk_ui_text_preview_gallery_name
        "dusk_ui_text_preview_gallery_enter_name" -> R.string.dusk_ui_text_preview_gallery_enter_name
        "dusk_ui_text_preview_gallery_description" -> R.string.dusk_ui_text_preview_gallery_description
        "dusk_ui_text_preview_gallery_required" -> R.string.dusk_ui_text_preview_gallery_required
        "dusk_ui_text_preview_gallery_neutral_settings" -> R.string.dusk_ui_text_preview_gallery_neutral_settings
        "dusk_ui_text_preview_gallery_notifications" -> R.string.dusk_ui_text_preview_gallery_notifications
        "dusk_ui_text_preview_gallery_show_helper_text" -> R.string.dusk_ui_text_preview_gallery_show_helper_text
        "dusk_ui_text_preview_gallery_components_note" -> R.string.dusk_ui_text_preview_gallery_components_note
        else -> null
    }
}
