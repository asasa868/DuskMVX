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
    // 1.7.0 开发期仅在显式开启临时开关时切到本地复合构建，默认保持公开固定坐标不变。
    api(if (duskLocalDev) "io.github.asasa868:dusk-local-dawn:1.7.0-dev" else "com.github.asasa868:DuskMVX:1.5.2")
    add(dawnAar.name, "com.github.asasa868:DuskMVX:1.5.2@aar")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("com.squareup.okhttp3:mockwebserver:5.5.1")
}
tasks.register("verifyPublishedCoordinate") {
    doLast {
        val reports = layout.buildDirectory.dir("reports/identity").get().asFile.apply { mkdirs() }
        if (duskLocalDev) {
            // 1.7.0 开发期复合构建模式：验证本地 :dawn 替换生效且未混入公开运行库；
            // 公开坐标与摘要校验在切回发布模式后自动恢复，不能成为默认路径。
            rootProject.subprojects.forEach { module ->
                listOf("debugRuntimeClasspath", "releaseRuntimeClasspath").forEach { name ->
                    val components = module.configurations.getByName(name).incoming.resolutionResult.allComponents
                    check(components.none { component ->
                        component.moduleVersion?.group == "com.github.asasa868" && component.moduleVersion?.name == "DuskMVX"
                    }) { "本地开发模式仍解析到公开运行库：${module.name}/$name" }
                    check(components.any { component ->
                        component.id is org.gradle.api.artifacts.component.ProjectComponentIdentifier &&
                            component.id.displayName.contains("dawn", true)
                    }) { "本地开发模式未解析到 :dawn 复合构建：${module.name}/$name" }
                    val ids = components.mapNotNull { it.moduleVersion?.toString() }.sorted()
                    reports.resolve("${module.name}-$name.txt").writeText(ids.joinToString("\n"))
                }
            }
            reports.resolve("dependency-identity.txt").writeText("mode=local-dev\nrepositories=google,mavenCentral\n")
            println(reports.resolve("dependency-identity.txt").readText())
            return@doLast
        }
        val coordinate = "com.github.asasa868:DuskMVX:1.5.2"
        val digest = MessageDigest.getInstance("SHA-256").digest(dawnAar.singleFile.readBytes()).joinToString("") { "%02x".format(it) }
        check(digest == "b5bb8cda45e598d670a47d3d614a2df7eed6d53d934368099aea01cdb5309666") { "公开归档摘要不符：$digest" }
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
