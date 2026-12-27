import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ProjectComponentIdentifier

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}
android {
    namespace = "com.example.duskmvx.wanandroid.core"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { minSdk = 26 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    testOptions { unitTests.isIncludeAndroidResources = true }
    buildFeatures { compose = true }
}
// 2.0 依赖切换点由根工程 gradle.properties 唯一决定：留空公开坐标即走仓库内 :dusk 复合构建。
val duskLocalCoordinate = providers.gradleProperty("duskLocalCoordinate").get()
val duskUiLocalCoordinate = providers.gradleProperty("duskUiLocalCoordinate").get()
val duskPublicCoordinate = providers.gradleProperty("duskPublicCoordinate").orNull.orEmpty()
val duskCoordinate = duskPublicCoordinate.ifBlank { duskLocalCoordinate }
// UI 坐标随主库开关推导：Central 是 Dusk-ui，JitPack 多模块是 ui 模块；复合构建用本地占位坐标。
val duskUiCoordinate = when {
    duskPublicCoordinate.isBlank() -> duskUiLocalCoordinate
    duskPublicCoordinate.startsWith("com.github.asasa868.DuskMVX:") -> "com.github.asasa868.DuskMVX:ui:${duskPublicCoordinate.substringAfterLast(':')}"
    duskPublicCoordinate.startsWith("com.github.asasa868:DuskMVX:") -> "com.github.asasa868.DuskMVX:ui:${duskPublicCoordinate.substringAfterLast(':')}"
    duskPublicCoordinate.startsWith("io.github.asasa868:Dusk:") -> "io.github.asasa868:Dusk-ui:${duskPublicCoordinate.substringAfterLast(':')}"
    else -> error("无法从 $duskPublicCoordinate 推导 dusk-ui 坐标")
}
// 公开坐标形态随渠道不同：JitPack 多模块仓库是 com.github.asasa868.DuskMVX:dusk，
// 候选仓库与历史版本是 com.github.asasa868:DuskMVX；校验按开关实际填写的组名与工件名比对。
val publishedGroup = duskPublicCoordinate.substringBefore(':')
val publishedName = duskPublicCoordinate.split(':').getOrElse(1) { "" }
val publishedVersion = duskPublicCoordinate.substringAfterLast(':')
val publishedFamily = setOf(
    "com.github.asasa868:DuskMVX",
    "com.github.asasa868.DuskMVX:dusk",
    "com.github.asasa868.DuskMVX:ui",
    "io.github.asasa868:Dusk",
    "io.github.asasa868:Dusk-ui",
)
// 2.9 公开坐标没有 DuskGlassTheme；按消费坐标选择玻璃开关实现，保持默认公开坐标的门禁可编译。
val publishedMinor = Regex("^2\\.(\\d+)\\..*$").matchEntire(publishedVersion)?.groupValues?.get(1)?.toIntOrNull()
val glassThemeSource = if (duskPublicCoordinate.isBlank() || publishedMinor == null || publishedMinor >= 10) {
    "src/glass210/java"
} else {
    "src/glass29/java"
}
android {
    sourceSets.named("main") {
        kotlin.directories += glassThemeSource
    }
}
dependencies {
    api(platform("androidx.compose:compose-bom:2026.12.00"))
    api("androidx.compose.material3:material3:1.5.0")
    api(duskCoordinate)
    api(duskUiCoordinate)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("androidx.startup:startup-runtime:1.2.0")
    testImplementation("com.squareup.okhttp3:mockwebserver:5.5.1")
    testImplementation("org.junit.jupiter:junit-jupiter-api:5.13.4")
}
/**
 * 本地模式核对仓库内主库和界面库的工程身份，公开模式核对归档坐标。
 * 复合模式不得解析到任何已发布的 Dusk 归档；公开模式下解析到的主库模块必须恰好是
 * 开关指定的那一条（含版本），其它版本（包括 1.x）都算失败。
 */
tasks.register("verifyPublishedCoordinate") {
    doLast {
        val reports = layout.buildDirectory.dir("reports/identity").get().asFile.apply { mkdirs() }
        val localMode = duskPublicCoordinate.isBlank()
        val sourceModules = if (localMode) setOf(":core", ":app", ":ui-modules") else emptySet()
        val sourceBuild = if (localMode) {
            val repository = rootDir.resolve("../..").canonicalFile
            val included = gradle.includedBuilds.single { it.projectDir.canonicalFile == repository }
            ":${included.name}"
        } else null
        // 只校验真正声明了 Dusk 单坐标的模块：示例工程里的 hilt-demo 等模块刻意不依赖 Dusk，
        // 没有可校验的依赖身份；工程依赖（app -> core）要递归跟进，避免漏检间接使用者。
        fun usesDusk(project: org.gradle.api.Project, seen: MutableSet<String> = mutableSetOf()): Boolean {
            if (!seen.add(project.path)) return false
            val dependencies = project.configurations.flatMap { it.dependencies }
            val declared = dependencies.any { dependency ->
                (dependency.group == "io.github.asasa868" && dependency.name == "dusk-local") ||
                    (dependency.group == "io.github.asasa868" && dependency.name == "dusk-ui-local") ||
                    (publishedName.isNotBlank() && dependency.group == publishedGroup && dependency.name == publishedName)
            }
            if (declared) return true
            return dependencies
                .filterIsInstance<org.gradle.api.artifacts.ProjectDependency>()
                .any { dependency -> usesDusk(rootProject.project(dependency.path), seen) }
        }
        rootProject.subprojects.filter { it.path in sourceModules || usesDusk(it) }.forEach { module ->
            // com.android.test 模块（benchmark）只有基准变体的运行时配置，不存在 debug/release；
            // 按实际存在的主变体 RuntimeClasspath 逐个校验，既不漏检也不假设配置名。
            val runtimeClasspaths = module.configurations.names
                .filter { it.endsWith("RuntimeClasspath") && !it.contains("AndroidTest") && !it.contains("UnitTest") }
                .sorted().toMutableList()
            check(runtimeClasspaths.isNotEmpty()) {
                "模块 ${module.name} 没有任何主变体 RuntimeClasspath 配置，无法校验依赖身份"
            }
            if (module.path in sourceModules) {
                check("debugRuntimeClasspath" in runtimeClasspaths) { "${module.path} 缺少调试运行时配置" }
                runtimeClasspaths += "debugUnitTestRuntimeClasspath"
            }
            runtimeClasspaths.forEach { name ->
                // allComponents 对未解析的依赖不抛错，只会少一个组件，所以两种模式都要自己断言解析结果。
                val components = module.configurations.getByName(name).incoming.resolutionResult.allComponents
                val publishedArchives = components
                    .filter { it.id is ModuleComponentIdentifier }
                    .mapNotNull { it.moduleVersion }
                    .filter { "${it.group}:${it.name}" in publishedFamily }
                    .map { it.toString() }
                    .sorted()
                if (localMode) {
                    check(publishedArchives.isEmpty()) {
                        "复合模式解析到了已发布的归档 ${publishedArchives.joinToString(", ")}：${module.name}/$name"
                    }
                    // 基准和配方仅使用主库，参与单测的三个模块必须同时解析到两库。
                    val projects = components.mapNotNull { it.id as? ProjectComponentIdentifier }
                    val required = if (module.path in sourceModules) listOf(":dusk", ":dusk-ui") else listOf(":dusk")
                    required.forEach { path ->
                        val id = projects.singleOrNull { it.projectPath == path }
                        check(id != null && id.build.buildPath == sourceBuild) {
                            "${module.path}/$name 应解析到 $sourceBuild$path，实际为 $projects"
                        }
                    }
                } else {
                    // 仓库级坐标是聚合 POM：主库与 UI 以模块坐标作为传递依赖进入类路径，属于预期；
                    // 模块坐标则只应出现它自己。
                    // 主库与 UI 各自声明一次；仓库级聚合 POM 还会把主库模块作为传递依赖带进来。
                    val expectedPublished = buildList {
                        add(duskPublicCoordinate)
                        add(duskUiCoordinate)
                        if (duskPublicCoordinate == "com.github.asasa868:DuskMVX:$publishedVersion") {
                            add("com.github.asasa868.DuskMVX:dusk:$publishedVersion")
                        }
                    }.distinct().sorted()
                    check(publishedArchives == expectedPublished) {
                        "公开模式解析到的 Dusk 坐标必须恰好是开关 $duskPublicCoordinate 对应的集合 ${expectedPublished.joinToString(", ")}，" +
                            "实际为 ${publishedArchives.joinToString(", ").ifEmpty { "空，说明该依赖未解析或被排除" }}：${module.name}/$name"
                    }
                }
                val ids = components.mapNotNull { component ->
                    val id = component.id
                    if (localMode && id is ProjectComponentIdentifier) "project=${id.build.buildPath}|${id.projectPath}"
                    else component.moduleVersion?.toString()
                }.sorted()
                reports.resolve("${module.name}-$name.txt").writeText(ids.joinToString("\n"))
            }
        }
        val descriptor = if (localMode) "mode=local-composite\ncoordinate=$duskLocalCoordinate\n" else "mode=public\ncoordinate=$duskPublicCoordinate\n"
        reports.resolve("dependency-identity.txt").writeText(descriptor)
        println(descriptor)
    }
}
