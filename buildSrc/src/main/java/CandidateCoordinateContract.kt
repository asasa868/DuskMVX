import java.io.File
import java.util.jar.JarOutputStream
import java.util.jar.Manifest

/**
 * 双制品候选报告中的坐标契约。
 *
 * 用于确认主库与 UI 版本一致，并验证 UI POM 确实依赖当前候选主库。
 */
object CandidateCoordinateContract {
    const val MODULE_GROUP = "com.github.asasa868.DuskMVX"

    data class Coordinates(val main: String, val ui: String)

    fun validate(mainReport: String, uiReport: String, version: String): Coordinates {
        require(version.isNotBlank()) { "候选版本不得为空" }
        val main = reportValue(mainReport, "坐标")
        val ui = reportValue(uiReport, "坐标")
        val uiMain = reportValue(uiReport, "主库依赖")
        require(main.endsWith(":$version")) { "主库候选版本不匹配：$main" }
        require(ui.endsWith(":$version")) { "UI 候选版本不匹配：$ui" }
        require(main != ui) { "主库与 UI 候选坐标必须不同" }
        require(uiMain == main) { "UI POM 必须依赖本次主库候选：期望 $main，实际 $uiMain" }
        return Coordinates(main, ui)
    }

    /** 仅在候选目录模拟渠道生成的聚合入口，不参与发布。 */
    fun stageAggregate(repository: File, coordinates: Coordinates, version: String) {
        require(coordinates == Coordinates("$MODULE_GROUP:dusk:$version", "$MODULE_GROUP:ui:$version")) {
            "聚合入口必须使用两个同版模块坐标，实际为 $coordinates"
        }
        val base = repository.resolve("com/github/asasa868/DuskMVX/$version").apply { mkdirs() }
        val dependencies = listOf("dusk", "ui").joinToString("\n") { artifact ->
            """<dependency><groupId>$MODULE_GROUP</groupId><artifactId>$artifact</artifactId>
                |<version>$version</version><type>aar</type><scope>compile</scope></dependency>""".trimMargin()
        }
        base.resolve("DuskMVX-$version.pom").writeText(
            """<project xmlns="http://maven.apache.org/POM/4.0.0">
                |<modelVersion>4.0.0</modelVersion>
                |<groupId>com.github.asasa868</groupId><artifactId>DuskMVX</artifactId>
                |<version>$version</version><packaging>jar</packaging>
                |<dependencies>$dependencies</dependencies>
                |</project>""".trimMargin(),
        )
        val manifest = Manifest().apply { mainAttributes.putValue("Manifest-Version", "1.0") }
        JarOutputStream(base.resolve("DuskMVX-$version.jar").outputStream(), manifest).use { }
    }

    private fun reportValue(report: String, key: String): String =
        report.lineSequence()
            .singleOrNull { it.startsWith("$key=") }
            ?.removePrefix("$key=")
            ?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("候选报告缺少 $key")
}
