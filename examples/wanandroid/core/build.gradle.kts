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
val duskPublicCoordinate = providers.gradleProperty("duskPublicCoordinate").orNull.orEmpty()
val duskCoordinate = duskPublicCoordinate.ifBlank { duskLocalCoordinate }
dependencies {
    api(platform("androidx.compose:compose-bom:2026.11.01"))
    api("androidx.compose.material3:material3:1.5.0")
    api(duskCoordinate)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("androidx.startup:startup-runtime:1.2.0")
    testImplementation("com.squareup.okhttp3:mockwebserver:5.5.1")
    testImplementation("org.junit.jupiter:junit-jupiter-api:5.13.4")
}
/**
 * 依赖身份校验：本地复合构建必须解析到 :dusk 工程，公开模式必须解析到公开坐标，
 * 且两种模式都不允许重新混入 1.x 的 `com.github.asasa868:DuskMVX` 归档。
 */
tasks.register("verifyPublishedCoordinate") {
    doLast {
        val reports = layout.buildDirectory.dir("reports/identity").get().asFile.apply { mkdirs() }
        val localMode = duskPublicCoordinate.isBlank()
        rootProject.subprojects.forEach { module ->
            listOf("debugRuntimeClasspath", "releaseRuntimeClasspath").forEach { name ->
                val components = module.configurations.getByName(name).incoming.resolutionResult.allComponents
                check(components.none { it.moduleVersion?.group == "com.github.asasa868" && it.moduleVersion?.name == "DuskMVX" }) {
                    "示例不得混入 1.x 公开归档：${module.name}/$name"
                }
                if (localMode) {
                    check(components.any { component ->
                        component.id is org.gradle.api.artifacts.component.ProjectComponentIdentifier &&
                            component.id.displayName.contains("dusk", true)
                    }) { "本地模式未解析到 :dusk 复合构建：${module.name}/$name" }
                } else {
                    val ids = components.mapNotNull { it.moduleVersion?.toString() }
                    check(duskPublicCoordinate in ids) { "公开模式缺少固定公开依赖 $duskPublicCoordinate：${module.name}/$name" }
                }
                val ids = components.mapNotNull { it.moduleVersion?.toString() }.sorted()
                reports.resolve("${module.name}-$name.txt").writeText(ids.joinToString("\n"))
            }
        }
        val descriptor = if (localMode) "mode=local-composite\ncoordinate=$duskLocalCoordinate\n" else "mode=public\ncoordinate=$duskPublicCoordinate\n"
        reports.resolve("dependency-identity.txt").writeText(descriptor)
        println(descriptor)
    }
}
