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

import com.lzq.dusk.ui.theme.export.DuskDesignToken.*
import com.lzq.dusk.ui.token.DuskFontToken
import com.lzq.dusk.ui.token.resolveDuskUiError
import java.util.Locale

private class StudioGroup : LinkedHashMap<String, Any>()

internal fun tokensStudioJson(snapshot: DuskThemeSnapshot): String {
    val root = StudioGroup()
    snapshot.nodes.forEach { (id, node) ->
        fun leaf(path: String, type: String, value: Any, description: String) {
            var destination = root
            val pieces = path.split('.')
            for (piece in pieces.dropLast(1)) {
                val child = destination.getOrPut(piece) { StudioGroup() }
                require(child is StudioGroup) {
                    resolveDuskUiError(null, "dusk_ui_error_design_projection_path_conflict", path)
                }
                destination = child
            }
            val fields = mapOf("type" to type, "value" to value, "description" to description)
            require(destination.put(pieces.last(), fields) == null) {
                resolveDuskUiError(null, "dusk_ui_error_design_duplicate_projection_id", path)
            }
        }

        fun extension(value: String) = leaf(
            "dusk.extension." + id.removePrefix("dusk."), "other", value,
            "dusk-extension: ${node.type.wireName}; semanticId=$id; no runtime behavior or Figma variable mapping",
        )

        when (node) {
            is Rgba -> leaf(id, "color", node.hex,
                "Dusk ${snapshot.skinId} ${if (snapshot.dark) "dark" else "light"}; sRGB RGBA")
            is Dimension -> {
                val type = when {
                    id.startsWith("dusk.shape.") -> "borderRadius"
                    id.startsWith("dusk.spacing.") -> "spacing"
                    id.startsWith("dusk.density.") -> "sizing"
                    else -> "dimension"
                }
                val amount = canonicalDesignNumber(node.size.value)
                leaf(id, type, "${amount}px", "Dusk ${amount}dp at designDensity=1; sourceUnit=dp")
            }
            is Typography -> with(node.text) {
                val value = mapOf(
                    "fontFamily" to fontFamily.designName,
                    "fontSize" to canonicalDesignNumber(fontSize.value) + "px",
                    "lineHeight" to canonicalDesignNumber(lineHeight.value) + "px",
                    "letterSpacing" to canonicalDesignNumber(letterSpacing.value) + "px",
                    "fontWeight" to canonicalDesignNumber(fontWeight),
                )
                val description = "Dusk typography; sourceUnit=sp; designDensity=1; fontScale=1; fontId=${fontFamily.designId}; " +
                    if (fontFamily == DuskFontToken.SystemDefault) "SystemDefault design proxy=Roboto; runtime system font may differ"
                    else "Named designFamily; runtime font is not serialized"
                leaf(id, "typography", value, description)
            }
            is Duration -> extension(canonicalDesignNumber(node.millis) + "ms")
            is Spring -> with(node.spring) {
                extension("dampingRatio=${canonicalDesignNumber(dampingRatio)};stiffness=${canonicalDesignNumber(stiffness)}")
            }
            is Bezier -> with(node.curve) {
                extension("x1=${canonicalDesignNumber(x1)};y1=${canonicalDesignNumber(y1)};" +
                    "x2=${canonicalDesignNumber(x2)};y2=${canonicalDesignNumber(y2)}")
            }
            is Font -> extension(when (val font = node.family) {
                DuskFontToken.SystemDefault -> "kind=system-default;designFamily=Roboto"
                is DuskFontToken.Named -> "id=${designQuote(font.id)};designFamily=${designQuote(font.designFamily)}"
            })
            is Policy -> extension(node.enabled.toString())
            is Base -> extension(node.color.name.lowercase(Locale.ROOT))
            is Ratio -> extension(canonicalDesignNumber(node.amount))
        }
    }
    return canonicalDesignJson(root)
}
