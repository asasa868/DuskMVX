/**
 * @projectName DuskMVX.consumer-ui-core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 14:20
 * @version 2.10.0
 * @description: 非阅读 UI 核心消费夹具构建
 *
 * 覆盖当前工作树 dusk-ui 的编译、单测、依赖身份与 Roborazzi 截图验证。
 */
import org.gradle.api.artifacts.component.ProjectComponentIdentifier

plugins {
    id("com.android.application") version "9.5.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
}

android {
    namespace = "io.github.asasa868.duskmvx.fixture.uicore"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"
    defaultConfig {
        applicationId = "io.github.asasa868.duskmvx.fixture.uicore"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    // 唯一实现依赖来自当前工作树；主库经 dusk-ui 的 api(project(":dusk")) 传递进入。
    implementation("io.github.asasa868:Dusk-ui")
    testImplementation("junit:junit:4.13.2")
    testImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.82.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.82.0")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

val recordUiCore = providers.gradleProperty("recordUiCore").orNull == "true"
tasks.withType<Test>().configureEach {
    inputs.files(fileTree("src/test/screenshots"))
    systemProperty("roborazzi.test.record", recordUiCore)
    systemProperty("roborazzi.test.verify", !recordUiCore)
    systemProperty("user.timezone", "UTC")
    maxHeapSize = "2g"
    if (recordUiCore) {
        outputs.upToDateWhen { false }
    }
}


// 两个配置分别闭合，避免合并结果掩盖某条 classpath 缺边。
data class FixtureGraph(val name: String, val requested: List<String>, val projects: Set<String>,
    val uiIdentity: String?, val duskIdentity: String?, val edges: Set<String>, val published: Set<String>)
fun verifyFixtureGraphs(graphs: List<FixtureGraph>) {
    check(graphs.map { it.name }.toSet() == setOf("debugCompileClasspath", "debugRuntimeClasspath")) { "classpath 集合不完整" }
    graphs.forEach { graph ->
        check(graph.requested == listOf("io.github.asasa868:Dusk-ui")) { graph.name + " 只允许直接请求 UI：" + graph.requested }
        val ui = requireNotNull(graph.uiIdentity) { graph.name + " 缺当前 UI" }
        val dusk = requireNotNull(graph.duskIdentity) { graph.name + " 缺传递 dusk" }
        check(ui.substringBefore('|') != ":" && ui.substringBefore('|') == dusk.substringBefore('|')) { "included-build 身份不匹配" }
        check(graph.projects == setOf(":", ":dusk-ui", ":dusk")) { "额外或缺失项目：" + graph.projects }
        check("$ui->$dusk" in graph.edges) { graph.name + " 缺 UI 到 dusk 解析边" }
        check(graph.published.isEmpty()) { graph.name + " 回落已发布 Dusk：" + graph.published }
    }
}
val verifyDependencyContract = tasks.register("verifyDependencyContract") {
    group = "verification"
    doLast {
        val good = listOf("debugCompileClasspath", "debugRuntimeClasspath").map { name ->
            FixtureGraph(name, listOf("io.github.asasa868:Dusk-ui"), setOf(":", ":dusk-ui", ":dusk"),
                ":Dusk|:dusk-ui", ":Dusk|:dusk", setOf(":Dusk|:dusk-ui->:Dusk|:dusk"), emptySet())
        }
        verifyFixtureGraphs(good)
        val corrupt = listOf(
            "direct-dusk" to good.map { it.copy(requested = it.requested + "io.github.asasa868:Dusk") },
            "published-ui" to good.map { it.copy(uiIdentity = null, published = setOf("io.github.asasa868:Dusk-ui:2.10.0")) },
            "example-project" to good.map { it.copy(projects = it.projects + ":examples:app") },
            "one-classpath-only" to listOf(good.first(), good.last().copy(uiIdentity = null)),
            "missing-ui-edge" to good.map { it.copy(edges = emptySet()) },
            "wrong-build" to good.map { it.copy(duskIdentity = ":other|:dusk") },
        )
        corrupt.forEach { (name, graphs) -> check(runCatching { verifyFixtureGraphs(graphs) }.isFailure) { "负例漏判：$name" } }
        val report = layout.buildDirectory.file("reports/dependency-contract-negatives.txt").get().asFile
        report.parentFile.mkdirs()
        report.writeText("positive=passed\n" + corrupt.joinToString("\n") { it.first + "=rejected" } + "\n")
    }
}
val verifyCurrentSourceDependency = tasks.register("verifyCurrentSourceDependency") {
    group = "verification"
    dependsOn("assembleDebug", verifyDependencyContract)
    doLast {
        val lines = mutableListOf("mode=local-composite")
        gradle.includedBuilds.forEach { lines += "includedBuild=" + it.name + ";directory=" + it.projectDir.canonicalPath }
        val graphs = listOf("debugCompileClasspath", "debugRuntimeClasspath").map { name ->
            val configuration = configurations.getByName(name)
            val requested = configuration.allDependencies.filter {
                it is org.gradle.api.artifacts.ProjectDependency || it.group.orEmpty().startsWith("io.github.asasa868") || it.group.orEmpty().startsWith("com.github.asasa868")
            }.map { it.group + ":" + it.name }.sorted()
            val result = configuration.incoming.resolutionResult
            val components = result.allComponents
            val projects = components.mapNotNull { it.id as? ProjectComponentIdentifier }
            fun identity(id: ProjectComponentIdentifier) = id.build.buildPath + "|" + id.projectPath
            val edges = result.allDependencies.filterIsInstance<org.gradle.api.artifacts.result.ResolvedDependencyResult>().mapNotNull {
                val from = it.from.id as? ProjectComponentIdentifier
                val to = it.selected.id as? ProjectComponentIdentifier
                if (from != null && to != null) identity(from) + "->" + identity(to) else null
            }.toSet()
            val published = components.filter { it.id is org.gradle.api.artifacts.component.ModuleComponentIdentifier }.mapNotNull {
                it.moduleVersion?.takeIf { module -> module.group.startsWith("io.github.asasa868") || module.group.startsWith("com.github.asasa868") }
            }.map { it.group + ":" + it.name + ":" + it.version }.toSet()
            val graph = FixtureGraph(name, requested, projects.map { it.projectPath }.toSet(),
                projects.singleOrNull { it.projectPath == ":dusk-ui" }?.let(::identity),
                projects.singleOrNull { it.projectPath == ":dusk" }?.let(::identity), edges, published)
            lines += listOf("configuration=$name", "requestedDirectDusk=$requested", "uiIdentity=" + graph.uiIdentity,
                "duskIdentity=" + graph.duskIdentity, "resolvedEdges=" + edges.sorted(), "publishedDusk=" + published.sorted(),
                "projects=" + graph.projects.sorted(), "resolvedComponents=") + components.map { it.id.displayName }.sorted()
            graph
        }
        val report = layout.buildDirectory.file("reports/consumer-ui-core-dependencies.txt").get().asFile
        report.parentFile.mkdirs()
        report.writeText(lines.joinToString("\n") + "\n")
        verifyFixtureGraphs(graphs)
        println("当前源码逐配置依赖通过：" + report.absolutePath)
    }
}
tasks.named("check") { dependsOn(verifyCurrentSourceDependency) }
