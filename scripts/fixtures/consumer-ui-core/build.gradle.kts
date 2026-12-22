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

val verifyCurrentSourceDependency = tasks.register("verifyCurrentSourceDependency") {
    group = "verification"
    description = "确认夹具只消费当前工作树 dusk-ui 与传递 :dusk，不混入已发布 Dusk 坐标或示例模块"
    dependsOn("assembleDebug")
    doLast {
        val projectPaths = mutableSetOf<String>()
        val resolvedIds = mutableSetOf<String>()
        val publishedDusk = mutableSetOf<String>()
        for (configurationName in listOf("debugCompileClasspath", "debugRuntimeClasspath")) {
            val components = configurations.getByName(configurationName).incoming.resolutionResult.allComponents
            for (component in components) {
                val identifier = component.id
                if (identifier is ProjectComponentIdentifier) {
                    projectPaths += identifier.projectPath
                    resolvedIds += identifier.displayName
                }
                val module = component.moduleVersion
                if (module != null) {
                    val coordinate = "${module.group}:${module.name}:${module.version}"
                    resolvedIds += coordinate
                    if (module.group.startsWith("io.github.asasa868") ||
                        module.group.startsWith("com.github.asasa868")
                    ) {
                        publishedDusk += coordinate
                    }
                }
            }
        }
        val unexpectedProjects = projectPaths.filterNot { it == ":" || it == ":dusk" || it == ":dusk-ui" }
        check(":dusk-ui" in projectPaths) {
            "夹具必须消费当前工作树的 project :dusk-ui，实际解析项目为 $projectPaths"
        }
        check(":dusk" in projectPaths) {
            "夹具必须经 dusk-ui 传递消费当前工作树的 project :dusk，实际解析项目为 $projectPaths"
        }
        check(publishedDusk.isEmpty()) {
            "夹具混入了已发布 Dusk 归档：${publishedDusk.sorted()}"
        }
        check(unexpectedProjects.isEmpty()) {
            "夹具混入了未授权项目依赖：${unexpectedProjects.sorted()}"
        }
        val report = layout.buildDirectory.file("reports/consumer-ui-core-dependencies.txt").get().asFile
        report.parentFile.mkdirs()
        report.writeText(
            buildString {
                appendLine("mode=local-composite")
                appendLine("duskUi=project :dusk-ui")
                appendLine("dusk=project :dusk")
                appendLine("publishedDusk=none")
                appendLine("unexpectedProjects=none")
                appendLine("resolvedComponents=")
                resolvedIds.sorted().forEach { appendLine(it) }
            },
        )
        println("当前源码依赖报告：" + report.absolutePath)
    }
}

tasks.named("check") {
    dependsOn(verifyCurrentSourceDependency)
}
