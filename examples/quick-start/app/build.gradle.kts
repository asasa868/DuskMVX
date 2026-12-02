import java.security.MessageDigest

plugins { id("com.android.application") }
val kotlinVersion = libs.versions.kotlin.get()
android {
    namespace = "com.example.duskmvx.quickstart"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "37.0.0"
    defaultConfig {
        applicationId = "com.example.duskmvx.quickstart"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    testOptions { unitTests.isIncludeAndroidResources = true }
}
val publishedAar by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}

val candidateVersion = providers.gradleProperty("candidateVersion").orNull
val publishedVersion = providers.gradleProperty("publishedVersion").orNull
val publishedCoordinate = providers.gradleProperty("publishedCoordinate").orNull ?: "com.github.asasa868:DuskMVX"
check(candidateVersion == null || publishedVersion == null) { "公开依赖与本地候选不可同时配置" }
check(publishedVersion == null || providers.gradleProperty("candidateRepository").orNull == null) {
    "公开消费者不可使用本地候选仓库"
}
val runtimeCoordinate = candidateVersion?.let { "io.github.asasa868:Dusk:$it" }
    ?: publishedVersion?.let { "$publishedCoordinate:$it" }
    ?: "com.github.asasa868:DuskMVX:0.0.32"
val runtimeAarSha256 = if (candidateVersion == null) {
    if (publishedVersion == null) "8fda04b965ef46033f7803f112f7a6830fef3f6a74a56dcae271d12aca21affe"
    else providers.gradleProperty("publishedSha256").get()
} else providers.gradleProperty("candidateSha256").get()

dependencies {
    if (candidateVersion == null && publishedVersion == null) implementation("com.github.asasa868:DuskMVX:0.0.32")
    else implementation(runtimeCoordinate)
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    add("publishedAar", "$runtimeCoordinate@aar")
}

tasks.register("verifyPublishedCoordinate") {
    group = "verification"
    doLast {
        val aar = publishedAar.singleFile
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(aar.readBytes()).joinToString("") { "%02x".format(it) }
        check(digest == runtimeAarSha256) {
            "消费的归档与本轮固定坐标及摘要不一致：$runtimeCoordinate / $digest"
        }
        val components = configurations.getByName("debugCompileClasspath").incoming.resolutionResult.allComponents
            .mapNotNull { it.moduleVersion?.toString() }
        check(runtimeCoordinate in components) { "未解析固定公开坐标" }
        check(components.none { it.contains("mavenLocal") }) { "消费者解析到了非公开候选来源" }
        val pluginVersions = rootProject.buildscript.configurations.getByName("classpath")
            .resolvedConfiguration.resolvedArtifacts.map { it.moduleVersion.id }
            .filter { it.group == "org.jetbrains.kotlin" && it.name == "kotlin-gradle-plugin" }
        check(pluginVersions.any { it.version == kotlinVersion }) { "实际解析的 Kotlin 插件不符合消费者工具链要求" }
        val compiler = configurations.findByName("kotlinCompilerClasspath")
            ?: error("找不到消费者实际编译器类路径")
        val compilerVersions = compiler.incoming.resolutionResult.allComponents.mapNotNull { it.moduleVersion }
            .filter { it.group == "org.jetbrains.kotlin" && it.name == "kotlin-compiler-embeddable" }
        check(compilerVersions.any { it.version == kotlinVersion }) { "消费者实际编译器未解析到兼容公开产物的版本" }
        println("消费者实际 Kotlin 插件：" + pluginVersions.joinToString())
        println("消费者实际 Kotlin 编译器：" + compilerVersions.joinToString())
        if (candidateVersion != null) {
            val original = File(providers.gradleProperty("candidateAar").get())
            check(original.isFile) { "本轮候选归档不存在" }
            val originalDigest = MessageDigest.getInstance("SHA-256").digest(original.readBytes()).joinToString("") { "%02x".format(it) }
            check(originalDigest == digest) { "实际解析归档与本轮候选不同" }
        }
        val identity = layout.buildDirectory.file("outputs/api-evidence/dependency-identity.txt").get().asFile
        identity.parentFile.mkdirs()
        identity.writeText("coordinate=$runtimeCoordinate\nsha256=$digest\n")
        println("实际 AAR SHA-256：$digest")
        println("消费者坐标：" + components.filter {
            it.startsWith("com.github.asasa868:") || it.startsWith("io.github.asasa868:")
        }.joinToString())
    }
}


val exportApiEvidence by tasks.registering {
    group = "verification"
    description = "导出本次消费者主代码和测试代码的编译类，用于逐签名调用校验"
    mustRunAfter("assembleDebug", "testDebugUnitTest")
    doLast {
        val destination = layout.buildDirectory.dir("outputs/api-evidence/classes").get().asFile
        val compilationTasks = listOf("compileDebugKotlin", "compileDebugUnitTestKotlin",
            "compileDebugJavaWithJavac", "compileDebugUnitTestJavaWithJavac")
        compilationTasks.mapNotNull { tasks.findByName(it) }.forEach { compilation ->
            copy {
                from(compilation.outputs.files)
                include("**/*.class")
                into(destination)
            }
        }
        check(destination.walkTopDown().any { it.isFile && it.extension == "class" }) {
            "缺少已编译的消费者类，不能生成调用证据"
        }
        val buildRoot = layout.buildDirectory.get().asFile
        val exported = listOf(destination, buildRoot.resolve("outputs/apk"))
            .flatMap { directory -> directory.walkTopDown().filter {
                it.isFile && it.extension in setOf("class", "apk")
            }.toList() }.associate { file ->
                file.relativeTo(buildRoot).invariantSeparatorsPath to MessageDigest.getInstance("SHA-256")
                    .digest(file.readBytes()).joinToString("") { "%02x".format(it) }
            }
        val entries = exported.toSortedMap().entries.joinToString(",\n") { (path, hash) ->
            "  \"$path\": \"$hash\""
        }
        buildRoot.resolve("outputs/api-evidence/compiled-files.json").writeText("{\n$entries\n}\n")
        println("公开接口调用证据：" + destination.absolutePath)
    }
}

tasks.matching { it.name == "testDebugUnitTest" }.configureEach {
    dependsOn("verifyPublishedCoordinate")
    finalizedBy(exportApiEvidence)
}
