import java.security.MessageDigest

plugins { id("com.android.application"); id("com.google.devtools.ksp") }

val candidateVersion = providers.gradleProperty("candidateVersion").get()
val candidateSha256 = providers.gradleProperty("candidateSha256").get()
val candidateKspSha256 = providers.gradleProperty("candidateKspSha256").get()
val candidateAar = file(providers.gradleProperty("candidateAar").get())
val coordinate = "io.github.asasa868:Dusk:" + candidateVersion
check(listOf(candidateSha256, candidateKspSha256).all { it.matches(Regex("[0-9a-f]{64}")) })

android {
    namespace = "com.example.duskmvx.plugins"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "37.0.0"
    defaultConfig {
        applicationId = "com.example.duskmvx.plugins"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "unreleased-plugin-example"
        buildConfigField("String", "CANDIDATE_AAR_SHA256", 34.toChar().toString() + candidateSha256 + 34.toChar())
    }
    buildFeatures { buildConfig = true }
    flavorDimensions += "plugins"
    productFlavors {
        create("coreOnly") {
            dimension = "plugins"; applicationIdSuffix = ".core"
            buildConfigField("int", "LOGGING_MODE", "0")
            buildConfigField("boolean", "FRAMEWORK_DEBUG", "false")
        }
        create("loggingOff") {
            dimension = "plugins"; applicationIdSuffix = ".off"
            buildConfigField("int", "LOGGING_MODE", "1")
            buildConfigField("boolean", "FRAMEWORK_DEBUG", "true")
        }
        create("loggingOn") {
            dimension = "plugins"; applicationIdSuffix = ".on"
            buildConfigField("int", "LOGGING_MODE", "2")
            buildConfigField("boolean", "FRAMEWORK_DEBUG", "false")
        }
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            applicationIdSuffix = ".release"
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    packaging { resources { merges += "META-INF/services/**" } }
}

val candidateRuntime by configurations.creating { isCanBeConsumed = false; isCanBeResolved = true; isTransitive = false }
val candidateProcessor by configurations.creating { isCanBeConsumed = false; isCanBeResolved = true; isTransitive = false }
dependencies {
    implementation(coordinate)
    ksp(coordinate + ":ksp")
    add(candidateRuntime.name, coordinate + "@aar")
    add(candidateProcessor.name, coordinate + ":ksp@jar")
    testImplementation("junit:junit:4.13.2")
}

val verifyCandidateIdentity by tasks.registering {
    group = "verification"
    doLast {
        fun digest(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
        check(candidateAar.isFile && digest(candidateAar) == candidateSha256) { "输入候选归档不匹配" }
        check(digest(candidateRuntime.singleFile) == candidateSha256) { "实际解析的运行库不匹配" }
        check(digest(candidateProcessor.singleFile) == candidateKspSha256) { "实际解析的处理器不匹配" }
        for (variant in listOf("coreOnlyRelease", "loggingOffRelease", "loggingOnRelease")) {
            val modules = configurations.getByName(variant + "RuntimeClasspath").incoming.resolutionResult.allComponents.mapNotNull { it.moduleVersion?.toString() }
            check(coordinate in modules) { "未解析本次候选坐标" }
            check(modules.none { it.startsWith("com.github.asasa868:DuskMVX:") || it.contains("symbol-processing-api") }) { "运行依赖身份混用" }
        }
        val report = layout.buildDirectory.file("reports/plugin-example/dependency-identity.txt").get().asFile
        report.parentFile.mkdirs()
        report.writeText("coordinate=" + coordinate + "\naarSha256=" + candidateSha256 + "\nkspSha256=" + candidateKspSha256 + "\n")
    }
}
tasks.named("preBuild") { dependsOn(verifyCandidateIdentity) }

tasks.register("verifyPluginServiceRegistries") {
    group = "verification"
    dependsOn("kspCoreOnlyReleaseKotlin", "kspLoggingOffReleaseKotlin", "kspLoggingOnReleaseKotlin")
    doLast {
        for (variant in listOf("coreOnlyRelease", "loggingOffRelease", "loggingOnRelease")) {
            val registry = layout.buildDirectory.file("generated/ksp/" + variant + "/resources/META-INF/services/com.lzq.dawn.base.app.BaseApplicationLifecycle").get().asFile
            check(registry.isFile && registry.readLines().filter { it.isNotBlank() }.toSet() == setOf("com.example.duskmvx.plugins.PluginLifecycle")) { "服务注册文件不完整：" + variant }
        }
    }
}
