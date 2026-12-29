/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 20:00
 * @version 2.0.0
 * @description: 强类型跨 Activity 契约
 *
 * 入参出参统一走 `kotlinx.serialization` 编译期序列化，彻底取代 1.x 的 EventBus
 * 与手工 `putExtra`；`Unit` 入参或回传由契约内部特判，不需要额外序列化器。
 */
package com.lzq.dusk.core.system

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract
import com.lzq.dusk.core.i18n.DuskErrorText
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * 以序列化器描述入参与回传结果的强类型契约。
 *
 * @param targetActivity 目标页面，用于构建显式 `Intent`。
 * @param inputSerializer 入参序列化器；入参为 [Unit] 时传 `null`。
 * @param outputSerializer 回传结果序列化器；无回传时传 `null`。
 */
open class DuskActivityContract<I : Any, O>(
    private val targetActivity: Class<out Activity>,
    private val inputSerializer: KSerializer<I>? = null,
    private val outputSerializer: KSerializer<O>? = null,
) : ActivityResultContract<I, O>() {

    /** 构建目标页面 `Intent`，入参序列化后写入固定扩展字段。 */
    override fun createIntent(context: Context, input: I): Intent {
        val intent = Intent(context, targetActivity)
        val payload = encodeInput(input)
        if (payload != null) intent.putExtra(EXTRA_INPUT, payload)
        return intent
    }

    /**
     * 解析回传结果。
     *
     * 结果码非 [Activity.RESULT_OK] 时返回空值，调用方据此区分取消与成功；
     * 回传类型为 [Unit] 时该分支在 Kotlin 侧恒表现为 Unit，需要区分取消请使用带回传类型的契约。
     */
    override fun parseResult(resultCode: Int, intent: Intent?): O {
        if (resultCode != Activity.RESULT_OK) return canceledValue()
        if (intent == null) return if (outputSerializer == null) unitValue() else canceledValue()
        return parseOutput(intent)
    }

    /**
     * 从目标页面收到的 `Intent` 中还原入参。
     *
     * 无序列化器时视为 [Unit] 入参；字段缺失或反序列化失败时返回空值。
     */
    open fun parseInput(intent: Intent): I? {
        val serializer = inputSerializer ?: return unitValue()
        val raw = intent.getStringExtra(EXTRA_INPUT) ?: return null
        return runCatching { json.decodeFromString(serializer, raw) }.getOrNull()
    }

    /**
     * 构建回传 `Intent`。
     *
     * 无回传结果时返回不带数据的 `Intent`，供目标页面 `setResult(RESULT_OK, intent)`。
     */
    open fun createResultIntent(output: O): Intent {
        val intent = Intent()
        val serializer = outputSerializer
        if (serializer != null) {
            intent.putExtra(EXTRA_OUTPUT, json.encodeToString(serializer, output))
        } else {
            require(output is Unit) {
                DuskErrorText.resolveKey("dusk_error_activity_contract_output_unit_only")
            }
        }
        return intent
    }

    private fun encodeInput(input: I): String? {
        val serializer = inputSerializer
        if (serializer == null) {
            require(input is Unit) {
                DuskErrorText.resolveKey("dusk_error_activity_contract_input_unit_only")
            }
            return null
        }
        return json.encodeToString(serializer, input)
    }

    private fun parseOutput(intent: Intent): O {
        val serializer = outputSerializer ?: return unitValue()
        val raw = intent.getStringExtra(EXTRA_OUTPUT) ?: return canceledValue()
        return runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(canceledValue())
    }

    /** 生成 [Unit] 占位值，仅在契约未提供序列化器时使用。 */
    @Suppress("UNCHECKED_CAST")
    private fun <T> unitValue(): T = Unit as T

    /** 生成取消分支的占位值；泛型擦除后不会产生空指针检查。 */
    @Suppress("UNCHECKED_CAST")
    private fun canceledValue(): O = null as O

    private companion object {
        /** 入参在 `Intent` 中的固定扩展键。 */
        const val EXTRA_INPUT = "com.lzq.dusk.extra.contract.input"

        /** 回传结果在 `Intent` 中的固定扩展键。 */
        const val EXTRA_OUTPUT = "com.lzq.dusk.extra.contract.output"

        /** 契约内部使用的宽松 JSON 配置。 */
        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
