/**
 * @projectName com.lzq.dusk.ui.theme.export
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 11:35"
 * @version 2.11.0
 * @description 由专用 Gradle 测试任务调用的产物入口
 *
 * 编译后的导出器是唯一数值来源；生成与只读比对互相独立。
 */
package com.lzq.dusk.ui.theme.export

import com.lzq.dusk.ui.theme.DuskSkins
import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskDesignArtifactTaskTest {
    @Test fun verifierRejectsEveryCorruptFileVariant() {
        val expected = documents()
        val path = "neutral/light/normal/dusk.tokens.json"
        val original = expected.getValue(path).toString(Charsets.UTF_8)
        val invalid = mapOf(
            "missing" to expected.filterKeys { it != path },
            "extra" to (expected + ("unknown.json" to "{}\n".toByteArray())),
            "empty" to (expected + (path to byteArrayOf())),
            "unknown-id" to (expected + (path to original.replace("dusk.color.primary", "dusk.color.unknown").toByteArray())),
            "duplicate-id" to (expected + (path to original.replaceFirst("\"tokens\": {", "\"tokens\": {\n    \"dusk.color.primary\": {\"type\":\"color\",\"value\":\"#000000FF\"},").toByteArray())),
            "non-finite" to (expected + (path to original.replaceFirst("\"amount\": 32", "\"amount\": NaN").toByteArray())),
            "noncanonical" to (expected + (path to (original + "\n").toByteArray())),
        )
        val module = File(System.getProperty("dusk.designExportModule") ?: System.getProperty("user.dir"))
        invalid.forEach { (name, documents) ->
            val root = File(module, "build/reports/design-tokens/negative-fixtures/$name")
            documents.forEach { (file, bytes) -> File(root, file).apply { requireNotNull(parentFile).mkdirs(); writeBytes(bytes) } }
            assertThrows(name, IllegalArgumentException::class.java) { verifyDocuments(root, expected) }
        }
    }

    @Test fun executeRequestedArtifactAction() {
        val action = System.getProperty("dusk.designExportAction") ?: return
        val module = File(requireNotNull(System.getProperty("dusk.designExportModule")))
        val root = File(module, "build/outputs/design-tokens")
        val expected = documents()
        when (action) {
            "export" -> expected.forEach { (path, bytes) ->
                File(root, path).apply { requireNotNull(parentFile).mkdirs(); writeBytes(bytes) }
            }
            "check" -> verifyDocuments(File(module, "src/test/resources/design-tokens"), expected)
            else -> error("未知产物操作：$action")
        }
        // 比对任务从不生成或修复输出，因此已有损坏产物一定失败。
        verifyDocuments(root, expected)
        val report = File(module, "build/reports/design-tokens/$action.txt")
        requireNotNull(report.parentFile).mkdirs()
        report.writeText("schema=dusk.design-tokens\nschemaVersion=1\nprofiles=4\nfiles=8+manifest\nidsPerProfile=158\ncanonical/runtime/schema/file-set=passed\ngolden=" +
            (if (action == "check") "passed" else "not-checked") + "\n", Charsets.UTF_8)
    }

    private fun documents(): Map<String, ByteArray> {
        val result = sortedMapOf<String, ByteArray>()
        val manifest = mutableListOf<Map<String, Any>>()
        for (dark in listOf(false, true)) for (high in listOf(false, true)) {
            val snapshot = DuskThemeExport.snapshot(DuskSkins.Neutral, dark, high)
            val mode = if (dark) "dark" else "light"
            val profile = if (high) "high-contrast" else "normal"
            val base = "neutral/$mode/$profile"
            val files = listOf("$base/dusk.tokens.json", "$base/dusk.tokens-studio.json")
            result[files[0]] = DuskThemeExport.toJson(snapshot).toByteArray(Charsets.UTF_8)
            result[files[1]] = DuskThemeExport.toTokensStudioJson(snapshot).toByteArray(Charsets.UTF_8)
            assertEquals(158, snapshot.nodes.size)
            manifest += mapOf("skinId" to "neutral", "mode" to mode, "profile" to profile, "files" to files,
                "tokenIdCount" to snapshot.nodes.size, "inputs" to mapOf("dark" to dark, "dynamicColor" to false,
                    "dynamicColorScheme" to null, "highContrast" to high, "reducedMotion" to false, "glassEnabled" to false))
        }
        result["manifest.json"] = canonicalDesignJson(mapOf("schemaVersion" to 1, "profiles" to manifest)).toByteArray(Charsets.UTF_8)
        return result
    }

    private fun verifyDocuments(root: File, expected: Map<String, ByteArray>) {
        require(root.isDirectory) { "设计产物目录不存在：$root；请先运行 exportDesignTokens" }
        val actual = root.walkTopDown().filter { it.isFile }.map { it.relativeTo(root).invariantSeparatorsPath }.toSet()
        require(expected.keys == actual) { "设计文件集合不匹配：缺失 ${expected.keys - actual}；额外 ${actual - expected.keys}" }
        expected.forEach { (path, bytes) ->
            val file = File(root, path)
            require(file.length() > 0L) { "空设计文件：$path" }
            val read = file.readBytes()
            require(read.contentEquals(bytes)) { "设计文件不符合规范快照：$path" }
            val parsed = JSONObject(read.toString(Charsets.UTF_8))
            if (path.endsWith("dusk.tokens.json")) {
                require(parsed.getString("schema") == "dusk.design-tokens" && parsed.getInt("schemaVersion") == 1)
                require(parsed.getJSONObject("tokens").length() == 158)
            }
        }
    }
}
