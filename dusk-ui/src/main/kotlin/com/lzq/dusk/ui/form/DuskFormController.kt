/**
 * @projectName com.lzq.dusk.ui.form
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:42
 * @version 2.6.0
 * @description: 表单注册与提交校验
 *
 * 按注册顺序返回首个错误，提交时重新校验未编辑字段。
 */
package com.lzq.dusk.ui.form

import androidx.annotation.MainThread
import androidx.annotation.UiThread
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import com.lzq.dusk.ui.component.input.DuskTextField
import com.lzq.dusk.ui.token.resolveDuskUiError

/** 规则返回错误文案，空值表示通过。 */
fun interface DuskFormRule {
    fun validate(value: String): String?

    companion object {
        fun required(message: String) = DuskFormRule { value -> message.takeIf { value.isBlank() } }

        fun matches(pattern: Regex, message: String) = DuskFormRule { value ->
            message.takeUnless { pattern.matches(value) }
        }
    }
}

/** 在主线程创建并持有，字段生命周期独立于滚动容器中的输入框。 */
@MainThread
class DuskFormController {
    private val rules = linkedMapOf<String, List<DuskFormRule>>()
    private val values = mutableStateMapOf<String, String>()
    private val errors = mutableStateMapOf<String, String>()

    /** 拒绝重名和空键，防止误覆盖已输入的值。 */
    fun register(key: String, initial: String = "", vararg validators: DuskFormRule) {
        require(key.isNotBlank() && key !in rules) {
            resolveDuskUiError(
                null,
                "dusk_ui_error_form_field_name_blank_duplicated",
                key,
            )
        }
        rules[key] = validators.toList()
        values[key] = initial
    }

    fun value(key: String): String = values.getValue(key)

    fun error(key: String): String? = errors[key]

    fun update(key: String, value: String) {
        require(key in rules) {
            resolveDuskUiError(null, "dusk_ui_error_form_field_not_registered", key)
        }
        values[key] = value
        validate(key)
    }

    private fun validate(key: String) {
        val error = rules.getValue(key).firstNotNullOfOrNull { it.validate(value(key)) }
        if (error == null) errors.remove(key) else errors[key] = error
    }

    val firstInvalid: String? get() = rules.keys.firstOrNull { it in errors }

    internal fun index(key: String): Float = rules.keys.indexOf(key).toFloat()

    /** 仅在所有规则通过时提交独立快照。 */
    fun submit(onValid: (Map<String, String>) -> Unit): Boolean {
        rules.keys.forEach(::validate)
        if (rules.isEmpty() || errors.isNotEmpty()) return false
        onValid(values.toMap())
        return true
    }
}

/** 将字段错误同时交给辅助文案与读屏服务。 */
@UiThread
@Composable
fun DuskFormField(
    controller: DuskFormController,
    key: String,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
) {
    val message = controller.error(key)
    DuskTextField(
        value = controller.value(key),
        onValueChange = { controller.update(key, it) },
        modifier = modifier.semantics {
            traversalIndex = controller.index(key)
            if (message != null) {
                error(message)
                liveRegion = LiveRegionMode.Polite
            }
        },
        label = label,
        errorText = message,
        singleLine = singleLine,
    )
}
