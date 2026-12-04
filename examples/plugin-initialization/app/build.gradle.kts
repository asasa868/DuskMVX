import java.security.MessageDigest

plugins { id("com.android.application"); id("com.google.devtools.ksp") }

val candidateVersion = providers.gradleProperty("candidateVersion").orNull
val publishedVersion = providers.gradleProperty("publishedVersion").orNull
check(candidateVersion == null || publishedVersion == null) { "公开依赖与本地候选不可同时配置" }
check(candidateVersion != null || listOf("candidateRepository", "candidateSha256", "candidateKspSha256", "candidateAar").none { providers.gradleProperty(it).isPresent }) {
    "候选参数必须与 candidateVersion 一起显式指定"
}
check(candidateVersion == null || listOf("publishedSha256", "publishedKspSha256", "publishedAarLocal").none { providers.gradleProperty(it).isPresent }) {
    "公开依赖与本地候选参数不可混用"
}
val coordinate = candidateVersion?.let { "io.github.asasa868:Dusk:$it" }
    ?: "com.github.asasa868:DuskMVX:${publishedVersion ?: "1.3.0"}"
val runtimeSha256 = if (candidateVersion != null) providers.gradleProperty("candidateSha256").get()
    else if (publishedVersion != null) providers.gradleProperty("publishedSha256").get()
    else "b5bb8cda45e598d670a47d3d614a2df7eed6d53d934368099aea01cdb5309666"
val processorSha256 = if (candidateVersion != null) providers.gradleProperty("candidateKspSha256").get()
    else if (publishedVersion != null) providers.gradleProperty("publishedKspSha256").get()
    else "1956a74947011a52e6172a2ebb34688c20aa5407d37cc5c41cd7666ef25fb099"
val originalAar = if (candidateVersion != null) file(providers.gradleProperty("candidateAar").get())
    else providers.gradleProperty("publishedAarLocal").orNull?.let { file(it) }
check(listOf(runtimeSha256, processorSha256).all { it.matches(Regex("[0-9a-f]{64}")) })

android {
    namespace = "com.example.duskmvx.plugins"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "37.0.0"
    defaultConfig {
        applicationId = "com.example.duskmvx.plugins"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.1.0"
        // 保留原字段名供已验证的运行探针使用；值标识实际消费的 AAR。
        buildConfigField("String", "CANDIDATE_AAR_SHA256", 34.toChar().toString() + runtimeSha256 + 34.toChar())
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

val verifyPublishedIdentity by tasks.registering {
    group = "verification"
    doLast {
        fun digest(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
        originalAar?.let { check(it.isFile && digest(it) == runtimeSha256) { "输入归档不匹配" } }
        check(digest(candidateRuntime.singleFile) == runtimeSha256) { "实际解析的运行库不匹配" }
        check(digest(candidateProcessor.singleFile) == processorSha256) { "实际解析的处理器不匹配" }
        for (variant in listOf("coreOnlyRelease", "loggingOffRelease", "loggingOnRelease")) {
            val modules = configurations.getByName(variant + "RuntimeClasspath").incoming.resolutionResult.allComponents.mapNotNull { it.moduleVersion?.toString() }
            check(coordinate in modules) { "未解析本次固定坐标" }
            val otherChannel = if (candidateVersion == null) "io.github.asasa868:Dusk:" else "com.github.asasa868:DuskMVX:"
            check(modules.none { it.startsWith(otherChannel) || it.contains("symbol-processing-api") }) { "运行依赖身份混用" }
        }
        val report = layout.buildDirectory.file("reports/plugin-example/dependency-identity.txt").get().asFile
        report.parentFile.mkdirs()
        report.writeText("coordinate=" + coordinate + "\naarSha256=" + runtimeSha256 + "\nkspSha256=" + processorSha256 + "\n")
    }
}
tasks.named("preBuild") { dependsOn(verifyPublishedIdentity) }
tasks.register("verifyCandidateIdentity") { dependsOn(verifyPublishedIdentity) }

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
