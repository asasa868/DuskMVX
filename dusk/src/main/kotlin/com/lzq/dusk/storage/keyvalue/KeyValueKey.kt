/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 21:42
 * @version 2.0.0
 * @description: 类型化键与编解码器
 *
 * 键值存储只保存文本，类型化键把编解码责任收敛到调用点，
 * 避免各处自行 `toString()` / `toInt()` 造成读写不一致。
 */
package com.lzq.dusk.storage.keyvalue

import android.content.Context
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.i18n.DuskLocalizedException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val KEY_VALUE_DECODE_ERROR_KEY = DuskErrorKey("dusk_error_storage_cannot_decode_value_key")

/** 类型化值的编解码器。 */
interface KeyValueCodec<T> {
    /** 把类型值编码为文本。 */
    fun encode(value: T): String

    /** 把文本解码为类型值，非法文本应抛出异常。 */
    fun decode(raw: String): T
}

/** 类型化键。 */
class KeyValueKey<T>(
    /** 存储层实际使用的键名。 */
    val name: String,
    /** 值编解码器。 */
    val codec: KeyValueCodec<T>,
) {
    init {
        require(name.isNotBlank()) { DuskErrorText.resolveKey("dusk_error_storage_key_required") }
    }
}

/** 常用编解码器。 */
object KeyValueCodecs {
    /** 文本原样存取。 */
    val string: KeyValueCodec<String> = object : KeyValueCodec<String> {
        override fun encode(value: String): String = value
        override fun decode(raw: String): String = raw
    }

    /** 整数编解码。 */
    val int: KeyValueCodec<Int> = object : KeyValueCodec<Int> {
        override fun encode(value: Int): String = value.toString()
        override fun decode(raw: String): Int = raw.toInt()
    }

    /** 长整数编解码。 */
    val long: KeyValueCodec<Long> = object : KeyValueCodec<Long> {
        override fun encode(value: Long): String = value.toString()
        override fun decode(raw: String): Long = raw.toLong()
    }

    /** 布尔编解码。 */
    val boolean: KeyValueCodec<Boolean> = object : KeyValueCodec<Boolean> {
        override fun encode(value: Boolean): String = value.toString()
        override fun decode(raw: String): Boolean = raw.toBooleanStrict()
    }

    /** 单精度浮点编解码。 */
    val float: KeyValueCodec<Float> = object : KeyValueCodec<Float> {
        override fun encode(value: Float): String = value.toString()
        override fun decode(raw: String): Float = raw.toFloat()
    }

    /** 双精度浮点编解码。 */
    val double: KeyValueCodec<Double> = object : KeyValueCodec<Double> {
        override fun encode(value: Double): String = value.toString()
        override fun decode(raw: String): Double = raw.toDouble()
    }
}

/** 按类型化键读取。 */
suspend fun <T> KeyValueStore.read(key: KeyValueKey<T>): T? =
    read(key.name)?.let { raw -> decodeOrThrow(key, raw) }

/** 按类型化键写入。 */
suspend fun <T> KeyValueStore.write(key: KeyValueKey<T>, value: T) {
    write(key.name, key.codec.encode(value))
}

/** 按类型化键移除。 */
suspend fun <T> KeyValueStore.remove(key: KeyValueKey<T>) {
    remove(key.name)
}

/** 按类型化键观察。 */
fun <T> KeyValueStore.observe(key: KeyValueKey<T>): Flow<T?> =
    observe(key.name).map { raw -> raw?.let { decodeOrThrow(key, it) } }

private fun <T> decodeOrThrow(key: KeyValueKey<T>, raw: String): T = try {
    key.codec.decode(raw)
} catch (error: RuntimeException) {
    throw KeyValueDecodeException(key.name, raw, error)
}

/**
 * 解码失败。
 *
 * 异常消息只包含键名：原始文本可能就是令牌或会话等敏感值，不能随异常消息进入日志与崩溃上报；
 * 需要排查原始内容时通过 [raw] 属性按需读取。
 */
class KeyValueDecodeException(
    /** 出错的键名。 */
    val key: String,
    /** 无法解码的原始文本，仅供程序内排查，不要整体写入日志。 */
    val raw: String,
    cause: Throwable,
) : IllegalStateException(
    DuskErrorText.resolveMessage(KEY_VALUE_DECODE_ERROR_KEY, key),
    cause,
), DuskLocalizedException {
    /** 稳定的解码失败资源键。 */
    @get:JvmName("getErrorKey")
    override val errorKey: DuskErrorKey = KEY_VALUE_DECODE_ERROR_KEY

    /** 按当前语言重新解析解码失败文案，仍只携带键名，不暴露原始文本。 */
    override fun localizedMessage(context: Context?): String =
        DuskErrorText.resolve(context, errorKey, key)
}
