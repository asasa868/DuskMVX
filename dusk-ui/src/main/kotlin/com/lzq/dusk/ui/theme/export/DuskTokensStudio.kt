/**
 * @projectName com.lzq.dusk.ui.theme.export
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 10:15"
 * @version 2.11.0
 * @description 原生设计工具令牌的确定性投影
 *
 * 固定设计契约并独立验证运行解析、序列化与预览作用域。
 */
package com.lzq.dusk.ui.theme.export

private fun fields(node: DuskDesignToken): Map<String, Any> {
    @Suppress("UNCHECKED_CAST")
    return node.value as Map<String, Any>
}

private fun px(value: Any): String {
    val dimension = value as Map<*, *>
    return canonicalDesignNumber(dimension["amount"] as Number) + "px"
}

internal fun tokensStudioJson(snapshot: DuskThemeSnapshot): String {
    val root = linkedMapOf<String, Any>()
    snapshot.nodes.forEach { (id, node) ->
        val path: String
        val type: String
        val value: Any
        val description: String
        when (node.type) {
            "color" -> {
                path = id; type = "color"; value = node.value
                description = "Dusk ${snapshot.skinId} ${if (snapshot.dark) "dark" else "light"}; sRGB RGBA"
            }
            "dimension" -> {
                path = id
                type = when { id.startsWith("dusk.shape.") -> "borderRadius"; id.startsWith("dusk.spacing.") -> "spacing"; id.startsWith("dusk.density.") -> "sizing"; else -> "dimension" }
                value = px(node.value)
                description = "Dusk ${canonicalDesignNumber((node.value as Map<*, *>)["amount"] as Number)}dp at designDensity=1; sourceUnit=dp"
            }
            "typography" -> {
                path = id; type = "typography"
                val text = fields(node)
                val fontId = text.getValue("fontFamily") as String
                val font = fields(snapshot.nodes.getValue("dusk.font.$fontId"))
                value = mapOf("fontFamily" to font.getValue("designFamily"), "fontSize" to px(text.getValue("fontSize")),
                    "lineHeight" to px(text.getValue("lineHeight")), "letterSpacing" to px(text.getValue("letterSpacing")),
                    "fontWeight" to canonicalDesignNumber(text.getValue("fontWeight") as Number))
                description = "Dusk typography; sourceUnit=sp; designDensity=1; fontScale=1; fontId=$fontId; " +
                    if (fontId == "system-default") "SystemDefault design proxy=Roboto; runtime system font may differ" else "Named designFamily; runtime font is not serialized"
            }
            else -> {
                path = "dusk.extension." + id.removePrefix("dusk."); type = "other"
                value = when (node.type) {
                    "duration" -> canonicalDesignNumber(fields(node).getValue("amount") as Number) + "ms"
                    "spring" -> fields(node).let { "dampingRatio=" + canonicalDesignNumber(it.getValue("dampingRatio") as Number) + ";stiffness=" + canonicalDesignNumber(it.getValue("stiffness") as Number) }
                    "cubicBezier" -> fields(node).let { map -> listOf("x1", "y1", "x2", "y2").joinToString(";") { key -> key + "=" + canonicalDesignNumber(map.getValue(key) as Number) } }
                    "font" -> fields(node).let { font ->
                        if (font["kind"] == "system-default") "kind=system-default;designFamily=Roboto"
                        else "id=" + designQuote(font.getValue("id") as String) + ";designFamily=" + designQuote(font.getValue("designFamily") as String)
                    }
                    "boolean" -> if (node.value as Boolean) "true" else "false"
                    "string" -> (node.value as String).lowercase(java.util.Locale.ROOT)
                    "number" -> canonicalDesignNumber(node.value as Number)
                    else -> throw IllegalArgumentException("$id 无法投影")
                }
                description = "dusk-extension: ${node.type}; semanticId=$id; no runtime behavior or Figma variable mapping"
            }
        }
        var destination = root
        val pieces = path.split('.')
        pieces.dropLast(1).forEach { piece ->
            val existing = destination[piece]
            if (existing == null) {
                val next = linkedMapOf<String, Any>()
                destination[piece] = next
                destination = next
            } else {
                require(existing is LinkedHashMap<*, *> && "type" !in existing) { "$path 投影路径冲突" }
                @Suppress("UNCHECKED_CAST")
                destination = existing as LinkedHashMap<String, Any>
            }
        }
        require(destination.put(pieces.last(), mapOf("type" to type, "value" to value, "description" to description)) == null) { "$path 投影标识重复" }
    }
    return canonicalDesignJson(root)
}

