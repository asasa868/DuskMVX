import java.util.zip.ZipFile
import java.security.MessageDigest

plugins {
    id("com.android.application") version "9.5.3"
    id("com.google.devtools.ksp") version "2.3.14"
}

val candidateVersion = providers.gradleProperty("candidateVersion").get()

buildscript {
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:${libs.versions.kotlin.get()}")
    }
}

android {
    namespace = "com.example.dusk.consumer"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "37.0.0"
    defaultConfig {
        applicationId = "com.example.dusk.consumer"
        minSdk = 26
        targetSdk = 37
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions.unitTests.all {
        it.systemProperty("candidateAar", providers.gradleProperty("candidateAar").get())
    }
}

dependencies {
    implementation("io.github.asasa868:Dusk:$candidateVersion")
    ksp("io.github.asasa868:Dusk:$candidateVersion:ksp")
    testImplementation(libs.junit4)
}

val candidateArchive = configurations.create("candidateArchive") {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}
dependencies { add(candidateArchive.name, "io.github.asasa868:Dusk:$candidateVersion@aar") }

// 从实际解析结果取证，不依赖本仓库项目坐标或手工补充处理器依赖。
tasks.register("verifyConsumerDependencies") {
    group = "verification"
    doLast {
        val report = layout.buildDirectory.file("reports/consumer-dependencies.txt").get().asFile
        report.parentFile.mkdirs()
        val lines = mutableListOf<String>()
        for (name in listOf("debugCompileClasspath", "debugRuntimeClasspath")) {
            val components = configurations.getByName(name).incoming.resolutionResult.allComponents
            val coordinates = components.mapNotNull { it.moduleVersion?.toString() }.sorted()
            lines += name
            lines += coordinates
            check(coordinates.any { it == "io.github.asasa868:Dusk:$candidateVersion" }) { "未解析到候选坐标" }
            check(coordinates.any { it.startsWith("com.google.auto.service:auto-service-annotations:") }) { "注解消费契约缺失" }
            check(coordinates.none { it.contains("auto-service-ksp") || it.startsWith("com.google.devtools.ksp:") || it.startsWith("com.google.auto.service:auto-service:") }) {
                "业务类路径不应携带处理器实现或处理器接口依赖"
            }
        }
        val aar = File(providers.gradleProperty("candidateAar").get())
        check(aar.isFile) { "候选文件不存在" }
        fun digest(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
        val resolvedAar = candidateArchive.singleFile
        check(digest(aar) == digest(resolvedAar)) { "实际消费的归档与本轮候选文件不同" }
        lines += "candidateSha256=" + digest(aar)
        ZipFile(aar).use { zip -> check(zip.getEntry("classes.jar") != null) { "候选归档缺少类文件包" } }
        report.writeText(lines.joinToString("\n"))
        println("消费者依赖报告：" + report.absolutePath)
    }
}

tasks.register("verifyKspRegistration") {
    group = "verification"
    description = "验证只依赖 dawn 与 ksp classifier 即可生成服务注册文件"
    dependsOn("kspDebugKotlin")
    doLast {
        val registration = layout.buildDirectory.file(
            "generated/ksp/debug/resources/META-INF/services/com.lzq.dawn.base.app.BaseApplicationLifecycle"
        ).get().asFile
        check(registration.isFile) { "KSP 未生成服务注册文件" }
        check(registration.readText().contains("com.example.dusk.consumer.FixtureLifecycle")) {
            "服务注册文件未包含消费者实现"
        }
        val runtime = configurations.getByName("debugRuntimeClasspath").incoming.resolutionResult.allComponents
            .mapNotNull { it.moduleVersion?.toString() }
        check(runtime.none { it.contains("auto-service-ksp") || it.contains("symbol-processing-api") }) {
            "处理器实现不应进入运行时类路径"
        }
        println("KSP 服务注册：" + registration.absolutePath)
    }
}

tasks.register("verifyR8Retention") {
    group = "verification"
    description = "验证 release 混淆后 ServiceLoader 实现仍被 Dawn consumer rules 保留"
    dependsOn("assembleRelease")
    doLast {
        val mapping = layout.buildDirectory.file("outputs/mapping/release/mapping.txt").get().asFile
        check(mapping.isFile) { "R8 未生成 mapping.txt" }
        check(mapping.readText().contains("com.example.dusk.consumer.FixtureLifecycle ->")) {
            "R8 移除了 ServiceLoader 实现"
        }
        println("R8 映射：" + mapping.absolutePath)
    }
}
