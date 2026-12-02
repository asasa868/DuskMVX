import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("com.google.devtools.ksp")
}
// 版本断言与 gradle/libs.versions.toml 保持一致，仅用于核对实际解析结果。
val kotlinVersion = "2.4.21"
val kspVersion = "2.3.14"
val roomVersion = "2.8.5"
val candidateVersion = providers.gradleProperty("candidateVersion").orNull
val publishedVersion = providers.gradleProperty("publishedVersion").orNull
val publishedCoordinate = providers.gradleProperty("publishedCoordinate").orNull ?: "com.github.asasa868:DuskMVX"
android {
    namespace = "com.example.duskmvx.gradual"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "37.0.0"
    defaultConfig {
        applicationId = "com.example.duskmvx.gradual"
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
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.systemProperty("candidateMode", (candidateVersion != null).toString()) }
    }
}
val publishedAar by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}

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
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.logging.interceptor)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.exifinterface)
    testImplementation(libs.reactivex.rxjava3.rxandroid)
    implementation(libs.eventbus)
    ksp(libs.androidx.room.compiler)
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
        val kspVersions = rootProject.buildscript.configurations.getByName("classpath")
            .incoming.resolutionResult.allComponents.mapNotNull { it.moduleVersion }
            .filter { it.group == "com.google.devtools.ksp" && it.name == "symbol-processing-gradle-plugin" }
        check(kspVersions.any { it.version == kspVersion }) { "数据库消费者未解析固定符号处理插件" }
        val processors = configurations.filter { it.isCanBeResolved && it.name.contains("ksp", ignoreCase = true) }
            .flatMap { it.incoming.resolutionResult.allComponents.mapNotNull { component -> component.moduleVersion } }
            .filter { it.group == "androidx.room" && it.name == "room-compiler" }.distinct()
        check(processors.any { it.version == roomVersion }) { "数据库消费者未解析固定数据库处理器" }
        check("androidx.room:room-runtime:$roomVersion" in components) { "数据库运行时版本漂移" }
        println("消费者实际 Gradle：" + gradle.gradleVersion)
        println("消费者实际 Java：" + System.getProperty("java.version") + " / " + System.getProperty("java.vendor"))
        println("消费者实际符号处理插件：" + kspVersions.joinToString())
        println("消费者实际数据库处理器：" + processors.joinToString())
        println("消费者实际数据库运行时：" + components.filter { it.startsWith("androidx.room:") }.joinToString())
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
    description = "导出本次消费者主代码、单元测试和设备测试的编译类及安装包身份"
    mustRunAfter("assembleDebug", "assembleDebugAndroidTest", "testDebugUnitTest")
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
        val deviceDestination = layout.buildDirectory.dir("outputs/api-evidence/android-classes").get().asFile
        listOf("compileDebugAndroidTestKotlin", "compileDebugAndroidTestJavaWithJavac")
            .mapNotNull { tasks.findByName(it) }.forEach { compilation ->
                copy {
                    from(compilation.outputs.files)
                    include("**/*.class")
                    into(deviceDestination)
                }
            }
        val digest = { file: File -> MessageDigest.getInstance("SHA-256")
            .digest(file.readBytes()).joinToString("") { "%02x".format(it) } }
        val buildRoot = layout.buildDirectory.get().asFile
        val exported = listOf(destination, deviceDestination, buildRoot.resolve("outputs/apk"))
            .flatMap { directory -> directory.walkTopDown().filter {
                it.isFile && it.extension in setOf("class", "apk")
            }.toList() }.associate { it.relativeTo(buildRoot).invariantSeparatorsPath to digest(it) }
        val jsonEntries = exported.toSortedMap().entries.joinToString(",\n") { (path, hash) ->
            "  \"$path\": \"$hash\""
        }
        buildRoot.resolve("outputs/api-evidence/compiled-files.json").writeText("{\n$jsonEntries\n}\n")
        println("公开接口调用证据：" + destination.absolutePath)
    }
}

tasks.matching { it.name == "assembleDebugAndroidTest" }.configureEach {
    finalizedBy(exportApiEvidence)
}

tasks.matching { it.name == "testDebugUnitTest" }.configureEach {
    dependsOn("verifyPublishedCoordinate")
    finalizedBy(exportApiEvidence)
}

tasks.withType<org.gradle.api.tasks.testing.Test>()
    .matching { it.name == "testDebugUnitTest" }
    .configureEach {
        forkEvery = 25
    }
// 公开 0.0.32 与 1.0.0 候选的测试分层：候选模式额外编译 src/testCandidate/java，并保留 src/test 全部用例；
// 公开模式只编译 src/test 的稳定接入验收子集。这不是对公开缺陷的豁免，公开版已知红测仍按原样报告。
if (candidateVersion != null) {
    val candidateTests = android.sourceSets.getByName("test")
    candidateTests.java.srcDir("src/testCandidate/java")
    candidateTests.kotlin.srcDir("src/testCandidate/java")
    // 候选专属 ServiceLoader 描述符只在候选构建可见，公开默认不加载未编译候选类。
    candidateTests.resources.srcDir("src/testCandidate/resources")
}
