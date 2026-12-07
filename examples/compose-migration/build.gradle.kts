buildscript {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
    dependencies { classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21") }
}
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.android.ksp) apply false
}

tasks.register("verifyDependencyBoundary") {
    doLast {
        val reports = layout.buildDirectory.dir("reports/dependencies").get().asFile
        reports.mkdirs()
        listOf("business", "compose", "viewbinding").forEach { module ->
            listOf("debugCompileClasspath", "debugRuntimeClasspath", "releaseCompileClasspath", "releaseRuntimeClasspath").forEach { name ->
                val configuration = project(":$module").configurations.getByName(name)
                val components = configuration.incoming.resolutionResult.allComponents
                    .mapNotNull { it.moduleVersion?.toString() }.sorted()
                check(components.any { it == "com.github.asasa868:DuskMVX:1.4.0" || it.startsWith("io.github.asasa868:Dusk:") }) { "没有解析固定归档" }
                if (module != "compose") check(components.none { it.startsWith("androidx.compose") }) { "传统消费者或模型层带入组合界面依赖" }
                if (module == "compose") check(components.any { it == "androidx.lifecycle:lifecycle-runtime-compose-android:2.11.1" }) { "缺少固定生命周期适配" }
                reports.resolve("$module-$name.txt").writeText(components.joinToString("\n", postfix = "\n"))
            }
        }
        println("依赖边界核验通过：" + reports.absolutePath)
    }
}
