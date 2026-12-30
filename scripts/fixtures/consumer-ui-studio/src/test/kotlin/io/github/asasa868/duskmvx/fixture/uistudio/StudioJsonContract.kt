/**
 * @projectName io.github.asasa868.duskmvx.fixture.uistudio
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 12:20"
 * @version 2.11.0
 * @description 
 *
 * 仅消费公开 UI API，作为独立非阅读场景验证。
 */
package io.github.asasa868.duskmvx.fixture.uistudio

import java.math.BigDecimal
import org.json.JSONTokener

/** 独立严格 JSON 解析器，拒绝重复键、尾随内容和非有限值。 */
internal class StudioJsonReader(private val source: String) {
    private var position = 0
    fun parse(): Any? { val value = read(); space(); require(position == source.length) { "尾随 JSON 内容" }; return value }
    private fun space() { while (position < source.length && source[position].isWhitespace()) position++ }
    private fun read(): Any? {
        space(); require(position < source.length)
        return when (source[position]) {
            '{' -> obj()
            '[' -> array()
            '"' -> string()
            else -> {
                val start = position
                while (position < source.length && source[position] !in ",]} \r\n\t") position++
                val value = source.substring(start, position)
                when (value) { "true" -> true; "false" -> false; "null" -> null
                    else -> { require(Regex("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?").matches(value)) { "非法数字：$value" }; BigDecimal(value).stripTrailingZeros() }
                }
            }
        }
    }
    private fun string(): String {
        val start = position++
        while (position < source.length) {
            val character = source[position++]
            if (character == '\\') { require(position < source.length); position++ }
            else if (character == '"') return JSONTokener(source.substring(start, position)).nextValue() as String
            else require(character.code >= 32)
        }
        error("字符串未结束")
    }
    private fun obj(): Map<String, Any?> {
        position++; space(); val map = linkedMapOf<String, Any?>()
        if (source.getOrNull(position) == '}') { position++; return map }
        while (true) {
            space(); require(source.getOrNull(position) == '"'); val key = string(); space()
            require(source.getOrNull(position++) == ':'); require(key !in map) { "重复 JSON 路径：$key" }
            map[key] = read(); space()
            when (source.getOrNull(position++)) { '}' -> return map; ',' -> Unit; else -> error("非法对象") }
        }
    }
    private fun array(): List<Any?> {
        position++; space(); val values = mutableListOf<Any?>()
        if (source.getOrNull(position) == ']') { position++; return values }
        while (true) { values += read(); space(); when (source.getOrNull(position++)) { ']' -> return values; ',' -> Unit; else -> error("非法数组") } }
    }
}
internal fun Any?.objectValue(): Map<String, Any?> {
    val source = this as? Map<*, *> ?: throw IllegalArgumentException("预期对象")
    val result = LinkedHashMap<String, Any?>(source.size)
    source.forEach { (key, value) ->
        val name = key as? String ?: throw IllegalArgumentException("预期对象键必须为字符串")
        result[name] = value
    }
    return result
}

internal fun genericDocument(text: String, expectedIds: Set<String>? = null): Map<String, Any?> {
    val root = StudioJsonReader(text).parse().objectValue()
    require(root.keys == setOf("schema", "schemaVersion", "skinId", "mode", "profile", "tokens"))
    require(root["schema"] == "dusk.design-tokens" && root["schemaVersion"] == BigDecimal.ONE) { "不支持的格式或版本" }
    require(root["mode"] in setOf("light", "dark") && Regex("[a-z][a-z0-9-]*").matches(root["skinId"] as String))
    val profile = root["profile"].objectValue()
    require(profile.keys == setOf("dynamicColorRequested", "dynamicColorApplied", "highContrast", "reducedMotion", "glassEnabled") && profile.values.all { it is Boolean })
    val nodes = root["tokens"].objectValue()
    require(nodes.size >= 158 && (expectedIds == null || nodes.keys == expectedIds)) { "缺失或未知令牌集合" }
    val fonts = nodes.filterKeys { it.startsWith("dusk.font.") }
    nodes.forEach { (id, item) ->
        require(id.startsWith("dusk.") && !id.contains(".."))
        val leaf = item.objectValue(); require(leaf.keys.containsAll(setOf("type", "value")) && leaf.keys.all { it in setOf("type", "value", "extensions") })
        val type = leaf["type"]; val value = leaf["value"]
        when (type) {
            "color" -> require(value is String && Regex("#[0-9A-F]{8}").matches(value))
            "boolean" -> require(value is Boolean)
            "number" -> require(value is BigDecimal)
            "string" -> require(value in setOf("SURFACE", "PRIMARY"))
            "dimension", "duration" -> dimensionValue(value, if (type == "duration") "ms" else "dp")
            "typography" -> {
                val fields = value.objectValue()
                require(fields.keys == setOf("fontSize", "lineHeight", "letterSpacing", "fontWeight", "fontFamily"))
                listOf("fontSize", "lineHeight", "letterSpacing").forEach { dimensionValue(fields[it], "sp", it == "letterSpacing") }
                require(fields["fontWeight"] is BigDecimal && "dusk.font." + fields["fontFamily"] in fonts)
            }
            "font" -> require(value.objectValue().keys == setOf("kind", "id", "designFamily"))
            "spring" -> require(value.objectValue().keys == setOf("dampingRatio", "stiffness"))
            "cubicBezier" -> require(value.objectValue().keys == setOf("x1", "y1", "x2", "y2"))
            else -> throw IllegalArgumentException("未知令牌类型：$type")
        }
    }
    return root
}
private fun dimensionValue(value: Any?, unit: String, negative: Boolean = false) {
    val fields = value.objectValue(); require(fields.keys == setOf("amount", "unit") && fields["unit"] == unit)
    val amount = fields["amount"] as? BigDecimal ?: throw IllegalArgumentException("尺寸必须有限")
    require(negative || amount.signum() >= 0)
}
internal fun nativeDocument(text: String): Map<String, Any?> {
    val root = StudioJsonReader(text).parse().objectValue(); require(root.keys == setOf("dusk")) { "必须是单一原生集合" }
    val leaves = linkedMapOf<String, Any?>()
    fun walk(path: String, node: Map<String, Any?>) {
        if ("type" in node) {
            require(node.keys == setOf("type", "value", "description"))
            require(node["type"] in setOf("color", "borderRadius", "spacing", "sizing", "dimension", "typography", "other"))
            require(node["description"] is String)
            require(if (node["type"] == "typography") node["value"] is Map<*, *> else node["value"] is String)
            require(leaves.put(path, node) == null)
        } else node.forEach { (key, value) -> walk(if (path.isEmpty()) key else "$path.$key", value.objectValue()) }
    }
    walk("", root); require(leaves.size >= 158)
    return leaves
}

