import java.security.MessageDigest
plugins { id("com.android.library"); id("org.jetbrains.kotlin.plugin.compose") }
android {
    namespace = "com.example.duskmvx.wanandroid.core"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { minSdk = 26 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    testOptions { unitTests.isIncludeAndroidResources = true }
    buildFeatures { compose = true }
}
val dawnAar by configurations.creating { isTransitive = false }
val duskLocalDev = providers.gradleProperty("duskLocalDev").orNull == "true"
dependencies {
    api(platform("androidx.compose:compose-bom:2026.11.01"))
    api("androidx.compose.material3:material3:1.5.0")
    // 1.6.0 开发期仅在显式开启临时开关时切到本地复合构建，默认保持公开固定坐标不变。
    api(if (duskLocalDev) "io.github.asasa868:dusk-local-dawn:1.6.0-dev" else "com.github.asasa868:DuskMVX:1.5.2")
    add(dawnAar.name, "com.github.asasa868:DuskMVX:1.5.2@aar")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("com.squareup.okhttp3:mockwebserver:5.5.1")
}
tasks.register("verifyPublishedCoordinate") {
    doLast {
        val coordinate = "com.github.asasa868:DuskMVX:1.5.2"
        val digest = MessageDigest.getInstance("SHA-256").digest(dawnAar.singleFile.readBytes()).joinToString("") { "%02x".format(it) }
        check(digest == "b5bb8cda45e598d670a47d3d614a2df7eed6d53d934368099aea01cdb5309666") { "公开归档摘要不符：$digest" }
        val reports = layout.buildDirectory.dir("reports/identity").get().asFile.apply { mkdirs() }
        rootProject.subprojects.forEach { module ->
            listOf("debugRuntimeClasspath", "releaseRuntimeClasspath").forEach { name ->
                val components = module.configurations.getByName(name).incoming.resolutionResult.allComponents
                check(components.none { it.id is org.gradle.api.artifacts.component.ProjectComponentIdentifier && it.id.displayName.contains("dawn", true) })
                val ids = components.mapNotNull { it.moduleVersion?.toString() }.sorted()
                check(coordinate in ids) { "缺少固定公开依赖" }
                reports.resolve("${module.name}-$name.txt").writeText(ids.joinToString("\n"))
            }
        }
        reports.resolve("dependency-identity.txt").writeText("coordinate=$coordinate\nsha256=$digest\nfile=${dawnAar.singleFile.absolutePath}\nrepositories=google,mavenCentral,jitpack\n")
        println(reports.resolve("dependency-identity.txt").readText())
    }
}
