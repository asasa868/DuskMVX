import java.util.jar.JarEntry
import java.util.jar.JarFile
import org.gradle.api.publish.tasks.GenerateModuleMetadata
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.io.ByteArrayInputStream

buildscript {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
    dependencies {
        classpath("org.jetbrains.kotlinx:binary-compatibility-validator:0.18.2")
    }
}

plugins {
    id("com.android.library")
    id("maven-publish")
    id("signing")
    id("com.google.devtools.ksp")
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = ProjectConfigs.namespace
    resourcePrefix = ProjectConfigs.resourcePrefix
    compileSdk {
        version = release(ProjectConfigs.compileSdk) {
            minorApiLevel = ProjectConfigs.compileSdkMinor
        }
    }
    buildToolsVersion = ProjectConfigs.buildToolsVersion

    defaultConfig {
        minSdk = ProjectConfigs.minSdk

        testInstrumentationRunner = ProjectConfigs.testRunner
        consumerProguardFiles(ProjectConfigs.consumerRules)


    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile(ProjectConfigs.proguardName), ProjectConfigs.proguardRules)
        }

        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }


    buildFeatures {
        compose = true
        viewBinding = false
    }

    sourceSets.named("main") {
        java.srcDirs(ProjectConfigs.javaSrc)
        kotlin.directories += ProjectConfigs.ktSrc
        jniLibs.srcDirs(ProjectConfigs.libs, ProjectConfigs.jniLibs)
    }

    lint {
        enable += "Deprecated"
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }


    publishing { singleVariant("release") { withSourcesJar() } }

}

androidComponents {
    beforeVariants(selector().withBuildType("release")) { variant ->
        (variant as com.android.build.api.variant.HasUnitTestBuilder).enableUnitTest = true
    }
}

tasks.withType<GenerateModuleMetadata>().configureEach {
    enabled = System.getenv("JITPACK") != "true"
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // 显式声明安全版本，使只消费普通发布描述文件的宿主也能解析到修复版。
    implementation("com.google.guava:guava:33.7.2-android")
    api(libs.kotlin.coroutines.core) // 出现在公开 API 签名中，必须对消费端可见
    api(libs.kotlinx.coroutines.android) // 出现在公开 API 签名中，必须对消费端可见
    api(libs.kotlinx.serialization.core) // 出现在公开 API 签名中，必须对消费端可见
    api(libs.kotlinx.serialization.json) // 出现在公开 API 签名中，必须对消费端可见
    api(libs.androidx.core.ktx) // 出现在公开 API 签名中，必须对消费端可见
    api(libs.androidx.activity) // 出现在公开 API 签名中，必须对消费端可见
    implementation(libs.activity.compose)
    api(libs.androidx.lifecycle.runtime.ktx) // 出现在公开 API 签名中，必须对消费端可见
    implementation(libs.androidx.lifecycle.runtime.compose)
    api(libs.androidx.lifecycle.viewmodel.ktx) // 出现在公开 API 签名中，必须对消费端可见
    api(libs.androidx.lifecycle.viewmodel.savedstate) // 出现在公开 API 签名中，必须对消费端可见
    implementation(libs.androidx.startup)
    api(libs.okhttp) // 出现在公开 API 签名中，必须对消费端可见
    implementation(libs.okhttp.logging.interceptor)
    api(libs.retrofit) // 出现在公开 API 签名中，必须对消费端可见
    implementation(libs.retrofit.converter.serialization)
    implementation(libs.kotlin.metadata.jvm) // 仅从服务元数据读取泛型可空性
    api(libs.androidx.datastore.preferences) // 出现在公开 API 签名中，必须对消费端可见
    api(libs.androidx.room.runtime) // 出现在公开 API 签名中，必须对消费端可见
    implementation(libs.androidx.room.ktx)
    // 仅测试源需要 Room 编译器：设备无关的 in-memory 数据库用于调试本地数据用例。
    kspTest(libs.androidx.room.compiler)
    // 仅使用二进制密钥格式，禁止引入旧文本序列化实现。
    api(libs.tink.android) {
        exclude(group = "com.google.code.gson", module = "gson")
    } // 出现在公开 API 签名中，必须对消费端可见
    api(libs.androidx.material3) // 出现在公开 API 签名中，必须对消费端可见
    api(libs.androidx.material3.adaptive) // 出现在公开 API 签名中，必须对消费端可见
    // NavKey/SceneStrategy 出现在公开签名中，消费端必须可见；其余导航与认证依赖只做实现细节。
    api(libs.androidx.navigation3.runtime)
    api(libs.androidx.navigation3.ui)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.material3.adaptive.navigation3)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.browser)
    // 媒体能力：HLS/DASH 自适应流、宿主 OkHttp 复用与后台会话；transformer/cast/cronet 不引入。
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.exoplayer.dash)
    implementation(libs.androidx.media3.datasource.okhttp)
    // MediaSessionService 出现在 DuskMediaSessionService 的公开基类签名中，消费端必须可见。
    api(libs.androidx.media3.session)
    implementation(libs.androidx.media3.ui)
    // 进程级前后台回调，用于可配的后台自动暂停/恢复。
    implementation(libs.androidx.lifecycle.process)
    // 埋点能力的掉帧采集；JankStats 只以内部类型进入实现，不暴露到公开 ABI。
    implementation(libs.androidx.metrics.performance)
    // 相机能力：CameraX 取景、拍照与录像；不引入 mlkit / extensions / 扫码原生库。
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.video)
    // PreviewView 位于 camera-view，camera-core 不包含取景控件。
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.camera.compose)
    // 拍照后仅在 EXIF 方向缺失时补齐，避免对已正确写入的文件重复旋转。
    implementation(libs.androidx.exifinterface)
    // Worker 公开继承 CoroutineWorker，WorkManager 类型进入公开 ABI，消费端需要可见。
    api(libs.androidx.work.runtime.ktx)
    api(platform(libs.bom)) // 统一 Compose 版本，公开 API 依赖其类型
    api(libs.ui) // 出现在公开 API 签名中，必须对消费端可见
    api(libs.androidx.foundation) // 出现在公开 API 签名中，必须对消费端可见
    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.okhttp.mockwebserver)
    // Compose 目的地的重组行为只能在组合中验证；两条依赖都只进入测试与 debug 变体。
    testImplementation(libs.ui.test.junit4)
    debugImplementation(libs.ui.test.manifest)
    // 仅测试使用，绝不进入生产 POM。
    testImplementation(libs.androidx.work.testing)
    // 仪器测试：JS 桥跨域防护与渲染进程崩溃只能在内核真实运行时验证。
    androidTestImplementation(libs.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.uiautomator)
    androidTestImplementation(libs.okhttp.mockwebserver)
}

val publishVersion = providers.gradleProperty("PUBLISH_VERSION").get()
val jitpack = System.getenv("JITPACK") == "true"
val mavenGroupId = if (jitpack) CandidateCoordinateContract.MODULE_GROUP else providers.gradleProperty("PUBLISH_GROUP_ID").get()
val mavenArtifactId = if (jitpack) "dusk" else providers.gradleProperty("PUBLISH_ARTIFACT_ID").get()
require(listOf(publishVersion, mavenGroupId, mavenArtifactId).all { it.isNotBlank() }) {
    "发布坐标不得为空"
}
// JitPack 以提交哈希作为 $VERSION 时渠道构建版本由请求决定，仅该场景允许与开发版本号不一致；
// 正式标签必须与版本号完全一致（发布门禁拒绝 v 前缀），普通构建与标签构建仍强制相等。
val jitpackCommitVersion = System.getenv("JITPACK") == "true" &&
    Regex("^[0-9a-f]{7,40}$").matches(publishVersion)
val developmentVersion = ProjectConfigs.versionName(rootDir)
require(publishVersion == developmentVersion || jitpackCommitVersion) {
    "PUBLISH_VERSION 与 ProjectConfigs.versionName 必须保持一致（JitPack 提交哈希构建除外）"
}

// 生成内部常量，保持 DuskVersion.CURRENT 的 Kotlin const 契约和现有公开 ABI。
abstract class GenerateRuntimeVersion : DefaultTask() {
    @get:Input abstract val runtimeVersion: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val file = outputDir.file("com/lzq/dusk/core/util/RuntimeVersion.kt").get().asFile
        file.parentFile.mkdirs()
        file.writeText("""
            package com.lzq.dusk.core.util

            internal const val RUNTIME_VERSION: String = "${runtimeVersion.get()}"
        """.trimIndent() + "\n")
    }
}

androidComponents.onVariants { variant ->
    val generator = tasks.register<GenerateRuntimeVersion>("generate${variant.name.replaceFirstChar { it.uppercase() }}RuntimeVersion") {
        runtimeVersion.set(developmentVersion)
    }
    variant.sources.kotlin!!.addGeneratedSourceDirectory(generator, GenerateRuntimeVersion::outputDir)
}

afterEvaluate {
    publishing {
        repositories {
            maven {
                name = "Central"
                url = uri(CentralPortalStaging.deployUrl())
                credentials {
                    username = providers.gradleProperty("publishUsername").orElse(providers.environmentVariable("MAVEN_USERNAME")).orNull
                    password = providers.gradleProperty("publishPassword").orElse(providers.environmentVariable("MAVEN_PASSWORD")).orNull
                }
            }
            maven {
                name = "Candidate"
                url = uri(layout.buildDirectory.dir("candidate-repository"))
            }
        }
        publications {
            create<MavenPublication>("release") {
                from(components["release"])
                groupId = mavenGroupId
                artifactId = mavenArtifactId
                version = publishVersion
                pom {
                    name.set(mavenArtifactId)
                    description.set("An Android application development framework")
                    url.set("https://github.com/asasa868/DuskMVX")
                    licenses {
                        license {
                            name.set("The Apache License, Version 2.0")
                            url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                        }
                    }
                    developers { developer { id.set("asasa868"); name.set("asasa868"); email.set("asasa868@users.noreply.github.com") } }
                    scm {
                        connection.set("scm:git:https://github.com/asasa868/DuskMVX.git")
                        developerConnection.set("scm:git:ssh://git@github.com/asasa868/DuskMVX.git")
                        url.set("https://github.com/asasa868/DuskMVX")
                    }
                }
            }
        }
    }
    if (providers.gradleProperty("signRelease").orNull == "true") {
        val signingKey = providers.gradleProperty("signingKey")
            .orElse(providers.environmentVariable("SIGNING_KEY")).orNull
        val signingPassword = providers.gradleProperty("signingPassword")
            .orElse(providers.environmentVariable("SIGNING_PASSWORD")).orNull
        signing {
            if (!signingKey.isNullOrBlank() && !signingPassword.isNullOrBlank()) {
                useInMemoryPgpKeys(signingKey, signingPassword)
            }
            sign(publishing.publications["release"])
        }
    }
}

tasks.withType<PublishToMavenRepository>().configureEach {
    doFirst {
        if (repository.name == "Central") {
            check(!publishVersion.endsWith("SNAPSHOT")) { "Central Portal staging 兼容端点不接受 SNAPSHOT 版本" }
            check(providers.gradleProperty("allowRemotePublish").orNull == "true") { "远端发布需要维护者单独授权" }
            check(providers.gradleProperty("signRelease").orNull == "true") { "远端发布必须显式启用签名" }
            check(!repository.credentials.username.isNullOrBlank() && !repository.credentials.password.isNullOrBlank()) { "远端发布认证参数缺失" }
        }
    }
}

tasks.register("centralManualUpload") {
    group = "publishing"
    description = "显式创建 Central Portal USER_MANAGED 部署，不执行正式发布；需要 -PallowCentralStaging=true"
    doLast {
        check(providers.gradleProperty("allowCentralStaging").orNull == "true") {
            "Central Portal 部署交接需要维护者单独授权：-PallowCentralStaging=true"
        }
        check(!publishVersion.endsWith("SNAPSHOT")) {
            "Central Portal staging 兼容端点不接受 SNAPSHOT 版本，请先设置发布版本"
        }
        val injectedUser = providers.gradleProperty("publishUsername")
            .orElse(providers.environmentVariable("MAVEN_USERNAME")).orNull
        val injectedPassword = providers.gradleProperty("publishPassword")
            .orElse(providers.environmentVariable("MAVEN_PASSWORD")).orNull
        val tokenUser = injectedUser?.takeIf { it.isNotBlank() } ?: error("缺少 Central Portal user token 用户名")
        val tokenPassword = injectedPassword?.takeIf { it.isNotBlank() } ?: error("缺少 Central Portal user token 密码")
        val namespace = mavenGroupId
        val status = CentralPortalStaging.manualUpload(
            CentralPortalStaging.BASE_URL,
            namespace,
            tokenUser,
            tokenPassword,
        )
        logger.lifecycle(
            "已创建 Central Portal USER_MANAGED 部署（HTTP $status，命名空间 $namespace）。" +
                "请到 central.sonatype.com/publishing 人工发布或丢弃；本任务不执行正式发布。",
        )
    }
}


abstract class DuskAbiExtract : DefaultTask() {
    @get:InputFile
    abstract val aar: RegularFileProperty

    @get:OutputFile
    abstract val outputJar: RegularFileProperty

    @TaskAction
    fun extract() {
        val aarFile = aar.get().asFile
        if (!aarFile.isFile || aarFile.length() == 0L) throw GradleException("ABI AAR 缺失或为空：$aarFile")
        val out = outputJar.get().asFile
        out.parentFile.mkdirs()
        val temp = out
        run {
            ZipFile(aarFile).use { zip ->
                val entries = zip.entries().asSequence()
                    .filter { it.name == "classes.jar" && !it.isDirectory }.toList()
                if (entries.size != 1) throw GradleException("AAR 必须包含唯一 classes.jar，实际 ${entries.size}")
                zip.getInputStream(entries[0]).use { input -> temp.outputStream().use { input.copyTo(it) } }
            }
            if (temp.length() == 0L) throw GradleException("classes.jar 为空")
            JarFile(temp).use { jar ->
                var classes = 0
                val entries = jar.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    check(listOf("debug/export/", "debug/flags/", "debug/observe/",
                        "telemetry/jank/DebugPerformance", "telemetry/jank/RuntimePerformance",
                        "telemetry/jank/PerformanceSample", "storage/plugin/RuntimeLocalDataSnapshot",
                        "storage/plugin/RuntimeDatabaseSnapshot", "storage/plugin/RuntimeTableSnapshot",
                        "storage/plugin/RuntimeStore", "storage/plugin/LocalDataLoadState",
                        "storage/plugin/LocalDataFailure").none { entry.name.startsWith("com/lzq/dusk/" + it) }) {
                        "发布制品包含调试实现：" + entry.name
                    }
                    if (!entry.isDirectory) jar.getInputStream(entry).use { input ->
                        val code = input.readBytes().toString(Charsets.ISO_8859_1)
                        if (entry.name.startsWith("com/lzq/dusk/debug/panel/DuskRuntimePanelKt") ||
                            entry.name.startsWith("com/lzq/dusk/storage/plugin/RuntimeLocalData")) {
                            check(listOf("com/lzq/dusk/debug/DuskDebug", "com/lzq/dusk/debug/plugin/DebugRuntime",
                                "com/lzq/dusk/debug/observe/", "androidx/compose/material", "androidx/compose/foundation/",
                                "androidx/compose/ui/node/", "androidx/compose/ui/platform/", "android/view/",
                                "android/app/", "java/io/", "java/nio/file/", "java/lang/Thread",
                                "java/util/concurrent/", "kotlinx/coroutines/", "android/os/Handler",
                                "androidx/room/", "androidx/datastore/", "android/database/", "okhttp3/",
                                "java/net/", "java/lang/reflect/").none(code::contains)) {
                                "发布观测空入口引用运行能力：" + entry.name
                            }
                        }
                    }
                    if (!entry.isDirectory && entry.name.endsWith(".class") && !entry.name.startsWith("META-INF/")) classes++
                }
                if (classes == 0) throw GradleException("classes.jar 不含 .class")
            }

        }
    }
}

val duskAbiExtract = tasks.register<DuskAbiExtract>("duskAbiExtract") {
    dependsOn("assembleRelease")
    aar.set(layout.buildDirectory.file("outputs/aar/dusk-release.aar"))
    outputJar.set(layout.buildDirectory.file("abi/dusk-classes.jar"))
    outputs.upToDateWhen { false }
}

val duskApiDump = tasks.register<kotlinx.validation.KotlinApiBuildTask>("duskApiDump") {
    dependsOn(duskAbiExtract)
    inputJar.set(duskAbiExtract.flatMap { it.outputJar })
    outputApiFile.set(layout.buildDirectory.file("abi/generated/dusk.api"))
}

val duskApiValidate = tasks.register("duskApiValidate") {
    dependsOn(duskApiDump)
    val generated = layout.buildDirectory.file("abi/generated/dusk.api").get().asFile
    val golden = layout.projectDirectory.file("api/dusk.api").asFile
    doLast {
        if (!generated.isFile || generated.length() == 0L) throw GradleException("生成的 ABI 为空或缺失")
        if (!golden.isFile || golden.length() == 0L) throw GradleException("golden ABI 为空或缺失")
    }
}

val duskApiUpdate = tasks.register<Copy>("duskApiUpdate") {
    dependsOn(duskApiDump)
    from(duskApiDump.flatMap { it.outputApiFile })
    into(layout.projectDirectory.dir("api"))
    rename { "dusk.api" }
}

val duskApiCheck = tasks.register<kotlinx.validation.KotlinApiCompareTask>("duskApiCheck") {
    dependsOn(duskApiValidate)
    projectApiFile.set(layout.projectDirectory.file("api/dusk.api"))
    generatedApiFile.set(duskApiDump.flatMap { it.outputApiFile })
}

val verifyPackageBoundaries = tasks.register("verifyPackageBoundaries") {
    group = "verification"
    description = "检查生产源码的能力包依赖方向与禁用依赖"
    val sources = files(listOf("main", "debug", "release").map { sourceSet ->
        fileTree("src/$sourceSet") { include("**/*.kt", "**/*.java") }
    })
    inputs.files(sources)
    val moduleDirectory = layout.projectDirectory.asFile
    doLast {
        // 全局红线：历史包袱、商业 SDK 与任何测试库都不允许出现在生产源码中。
        val global = listOf(
            "com.lzq.dusk.ui", "com.example.duskmvx",
            "androidx.appcompat", "androidx.fragment", "com.google.gson", "io.reactivex",
            "org.greenrobot.eventbus", "com.lzq.dawn", "com.google.auto.service",
            "org.junit", "junit", "kotlinx.coroutines.test", "org.robolectric",
            "okhttp3.mockwebserver", "mockwebserver3", "androidx.compose.ui.test", "androidx.test",
        )
        val restricted = mapOf(
            "com.lzq.dusk.core" to listOf("com.lzq.dusk.camera", "com.lzq.dusk.media", "com.lzq.dusk.network", "com.lzq.dusk.storage", "com.lzq.dusk.compose", "com.lzq.dusk.webview", "com.lzq.dusk.navigation", "com.lzq.dusk.work", "com.lzq.dusk.testing", "androidx.compose", "androidx.work", "okhttp3", "retrofit2", "androidx.room", "androidx.datastore", "android.webkit", "androidx.webkit"),
            // 网络包零 Gson、零 RxJava，也不得反向依赖存储、界面、WebView 或测试基座。
            "com.lzq.dusk.network" to listOf("com.lzq.dusk.camera", "com.lzq.dusk.media", "com.lzq.dusk.storage", "com.lzq.dusk.compose", "com.lzq.dusk.webview", "com.lzq.dusk.navigation", "com.lzq.dusk.testing", "androidx.compose", "android.webkit", "androidx.webkit", "androidx.room", "androidx.datastore", "androidx.browser"),
            // 存储包不触碰网络客户端、界面框架与 WebView。
            "com.lzq.dusk.storage" to listOf("com.lzq.dusk.camera", "com.lzq.dusk.media", "com.lzq.dusk.network", "com.lzq.dusk.compose", "com.lzq.dusk.webview", "com.lzq.dusk.navigation", "com.lzq.dusk.testing", "okhttp3", "retrofit2", "androidx.compose", "android.webkit", "androidx.webkit", "androidx.browser"),
            // 界面包严禁 appcompat/fragment/viewbinding（全局已禁止），也不强绑 WebView 与存储实现。
            "com.lzq.dusk.compose" to listOf("com.lzq.dusk.camera", "com.lzq.dusk.media", "android.webkit", "androidx.webkit", "com.lzq.dusk.navigation", "com.lzq.dusk.network", "com.lzq.dusk.storage", "com.lzq.dusk.webview", "com.lzq.dusk.testing", "okhttp3", "retrofit2", "androidx.room", "androidx.datastore", "androidx.browser"),
            // WebView 包自包含，不反向依赖网络、存储、界面包与测试基座。
            "com.lzq.dusk.webview" to listOf("com.lzq.dusk.camera", "com.lzq.dusk.media", "com.lzq.dusk.navigation", "com.lzq.dusk.network", "com.lzq.dusk.storage", "com.lzq.dusk.compose", "com.lzq.dusk.testing", "okhttp3", "retrofit2", "androidx.room", "androidx.datastore"),
            "com.lzq.dusk.testing" to listOf("com.lzq.dusk.camera", "com.lzq.dusk.media", "org.junit", "junit", "kotlinx.coroutines.test", "org.robolectric", "com.lzq.dusk.compose"),
            // 导航包可复用 core、Compose、WebView、network 与 storage，但不得反向依赖后台、测试基座或数据库实现。
            // H5 目的地需要接收 DuskSafeWebView 回调里的真实 WebView 实例（停止加载与回退空白页），因此允许 android.webkit；仍禁止 androidx.webkit 与 Custom Tabs。
            "com.lzq.dusk.navigation" to listOf("com.lzq.dusk.camera", "com.lzq.dusk.media", "com.lzq.dusk.work", "com.lzq.dusk.testing", "androidx.room", "androidx.datastore", "androidx.work", "okhttp3", "retrofit2", "androidx.webkit", "androidx.browser"),
            // 认证包只依赖内核与凭据/生物识别的实现细节，不得触碰网络、存储、界面、WebView、导航、后台或测试基座。
            "com.lzq.dusk.auth" to listOf("com.lzq.dusk.camera", "com.lzq.dusk.media", "com.lzq.dusk.network", "com.lzq.dusk.storage", "com.lzq.dusk.compose", "com.lzq.dusk.webview", "com.lzq.dusk.navigation", "com.lzq.dusk.work", "com.lzq.dusk.testing", "okhttp3", "retrofit2", "androidx.room", "androidx.datastore"),
            // 后台能力包可复用网络客户端（下载与网络插件共用 OkHttp 配置），但不得反向依赖存储、界面、WebView 或测试基座。
            "com.lzq.dusk.work" to listOf("com.lzq.dusk.camera", "com.lzq.dusk.media", "com.lzq.dusk.storage", "com.lzq.dusk.compose", "com.lzq.dusk.webview", "com.lzq.dusk.navigation", "com.lzq.dusk.testing", "androidx.compose", "retrofit2", "androidx.room", "androidx.datastore", "android.webkit", "androidx.webkit", "androidx.browser"),
            // 媒体包只复用内核、Compose 界面、网络客户端与 OkHttp 构造数据源；不触碰存储、WebView、导航、后台、认证或测试基座。
            "com.lzq.dusk.media" to listOf("com.lzq.dusk.camera", "com.lzq.dusk.storage", "com.lzq.dusk.webview", "com.lzq.dusk.navigation", "com.lzq.dusk.work", "com.lzq.dusk.auth", "com.lzq.dusk.testing", "retrofit2", "androidx.room", "androidx.datastore", "android.webkit", "androidx.webkit", "androidx.browser", "androidx.work"),
            // 相机包只复用内核与 Compose 界面；媒体栈、网络、存储、后台、导航、认证与测试基座一律禁止。
            "com.lzq.dusk.camera" to listOf("com.lzq.dusk.media", "com.lzq.dusk.network", "com.lzq.dusk.storage", "com.lzq.dusk.work", "com.lzq.dusk.navigation", "com.lzq.dusk.auth", "com.lzq.dusk.testing", "okhttp3", "retrofit2", "androidx.room", "androidx.datastore", "android.webkit", "androidx.webkit", "androidx.browser", "androidx.work", "androidx.media3"),
            // 会话包只复用内核、存储与 OkHttp 契约；界面、其它能力包、测试基座与数据库实现一律禁止。
            "com.lzq.dusk.session" to listOf("com.lzq.dusk.compose", "com.lzq.dusk.webview", "com.lzq.dusk.navigation", "com.lzq.dusk.work", "com.lzq.dusk.auth", "com.lzq.dusk.media", "com.lzq.dusk.camera", "com.lzq.dusk.testing", "retrofit2", "androidx.compose", "androidx.room", "androidx.datastore", "androidx.work", "android.webkit", "androidx.webkit", "androidx.browser"),
            // 埋点包只复用内核、Compose 与 JankStats；不得触碰其它能力包、网络栈、数据库与 WebView。
            "com.lzq.dusk.telemetry" to listOf("com.lzq.dusk.camera", "com.lzq.dusk.media", "com.lzq.dusk.network", "com.lzq.dusk.storage", "com.lzq.dusk.webview", "com.lzq.dusk.navigation", "com.lzq.dusk.work", "com.lzq.dusk.auth", "com.lzq.dusk.testing", "okhttp3", "retrofit2", "androidx.room", "androidx.datastore", "androidx.work", "androidx.webkit", "androidx.browser"),
            // 推送包只复用内核：不得触碰其它能力包、网络栈、界面、数据库与 WebView。
            "com.lzq.dusk.push" to listOf("com.lzq.dusk.camera", "com.lzq.dusk.media", "com.lzq.dusk.network", "com.lzq.dusk.storage", "com.lzq.dusk.compose", "com.lzq.dusk.webview", "com.lzq.dusk.navigation", "com.lzq.dusk.work", "com.lzq.dusk.auth", "com.lzq.dusk.testing", "okhttp3", "retrofit2", "androidx.compose", "androidx.room", "androidx.datastore", "androidx.work", "android.webkit", "androidx.webkit", "androidx.browser"),
            // 调试包可复用内核、网络、存储与 Compose；不得反向依赖其它能力包与 WebView。
            "com.lzq.dusk.debug" to listOf("com.lzq.dusk.camera", "com.lzq.dusk.media", "com.lzq.dusk.webview", "com.lzq.dusk.navigation", "com.lzq.dusk.work", "com.lzq.dusk.auth", "com.lzq.dusk.testing", "retrofit2", "androidx.room", "androidx.datastore", "androidx.work", "androidx.webkit", "androidx.browser"),
        )
        val violations = mutableListOf<String>()
        sources.sortedBy { it.path }.forEach { source ->
            val text = source.readText().replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), " ")
                .replace(Regex("(?m)//.*$"), "")
            val packageName = Regex("(?m)^\\s*package\\s+([\\w.]+)").find(text)?.groupValues?.get(1).orEmpty()
            val forbidden = global + restricted.filterKeys { packageName == it || packageName.startsWith("$it.") }.values.flatten()
            Regex("\\bimport\\s+(?:static\\s+)?([\\w.*]+)").findAll(text).forEach { match ->
                val imported = match.groupValues[1]
                if (forbidden.any { imported == it || imported.startsWith("$it.") }) {
                    violations += "${source.relativeTo(moduleDirectory)}：$packageName 导入 $imported"
                }
            }
        }
        // 能力包根只保留入口 facade，其余类型必须落在功能子包内（2.3.0 包结构整改规则）。
        val facadeRoots = mapOf(
            "com.lzq.dusk.navigation" to setOf("DuskNavigation"),
            "com.lzq.dusk.auth" to setOf("DuskAuth"),
            "com.lzq.dusk.media" to setOf("DuskMedia"),
            "com.lzq.dusk.work" to setOf("DuskWork"),
            "com.lzq.dusk.camera" to setOf("DuskCamera", "DuskCameraProvider"),
            // Cookie 容器的公开包由 E1 §4.1 契约固定，因此根包同时允许入口 facade 与该实现类。
            "com.lzq.dusk.session" to setOf("DuskSession", "DuskCookieJar"),
            "com.lzq.dusk.telemetry" to setOf("DuskTelemetry"),
            "com.lzq.dusk.push" to setOf("DuskPush"),
            "com.lzq.dusk.debug" to setOf("DuskDebug"),
        )
        val typeDeclaration = Regex(
            "(?m)^(?:@[^\\n]*\\n)*(?:(?:public|internal|private|protected|abstract|open|final|sealed|data|enum|value|annotation|inner)\\s+)*" +
                "(?:fun\\s+)?(?:class|interface|object|typealias)\\s+([A-Za-z_]\\w*)"
        )
        sources.sortedBy { it.path }.forEach { source ->
            val text = source.readText().replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), " ")
                .replace(Regex("(?m)//.*$"), "")
            val packageName = Regex("(?m)^\\s*package\\s+([\\w.]+)").find(text)?.groupValues?.get(1).orEmpty()
            val allowed = facadeRoots[packageName] ?: return@forEach
            typeDeclaration.findAll(text).forEach { match ->
                val type = match.groupValues[1]
                if (type !in allowed) {
                    violations += "${source.relativeTo(moduleDirectory)}：能力包根只允许入口 facade，发现 ${packageName}.$type"
                }
            }
        }
        if (violations.isNotEmpty()) throw GradleException("能力包依赖越界：\n" + violations.joinToString("\n"))
        logger.lifecycle("能力包依赖边界通过，共检查 ${sources.files.size} 个源码文件")
    }
}

tasks.named("check") { dependsOn(verifyPackageBoundaries, duskApiCheck) }

// 同一工作区会连续校验多种渠道形态（默认 / JITPACK / JitPack 模块坐标），候选仓库必须在每次
// 发布前清空，否则“唯一制品”“唯一 POM”这类断言会被上一种形态的残留产物破坏。
// 上一轮候选目录送入系统回收站，不做永久删除；回收不可用时任务失败并保留原目录。
// 发布任务由 maven-publish 在 afterEvaluate 阶段才注册，这里用匹配式配置避免提前查找失败。
tasks.matching { it.name == "publishReleasePublicationToCandidateRepository" }.configureEach {
    // 配置阶段解析为普通文件对象，任务动作不引用脚本或 Project，保持与配置缓存兼容。
    val directory = layout.buildDirectory.dir("candidate-repository").get().asFile
    doFirst { BuildRecycle.send(directory) }
}

val verifyCandidate = tasks.register("verifyCandidate") {
    group = "verification"
    description = "检查主库与界面库候选制品、敏感信息、发布元数据与依赖边界"
    dependsOn("publishReleasePublicationToCandidateRepository", verifyPackageBoundaries, duskApiCheck, ":dusk-ui:verifyCandidate")
    val uiBuild = project(":dusk-ui").layout.buildDirectory
    doLast {
        val candidate = layout.buildDirectory.dir("candidate-repository").get().asFile
        val sentinel = providers.gradleProperty("credentialSentinel").orElse("SENTINEL_DUSKMVX_13_9f82c").get()
        val files = candidate.walkTopDown().filter { it.isFile }.toList()
        val requiredSuffixes = if (jitpack) {
            check(files.none { it.extension == "module" }) { "渠道候选不得包含模块元数据" }
            listOf(".aar", ".pom", "-sources.jar")
        } else {
            listOf(".aar", ".pom", ".module", "-sources.jar")
        }
        val coordinatePath = mavenGroupId.replace('.', '/') + "/$mavenArtifactId/$publishVersion/"
        requiredSuffixes.forEach { suffix ->
            val expected = candidate.resolve(coordinatePath + "$mavenArtifactId-$publishVersion$suffix")
            check(expected.isFile && expected.length() > 0L) { "候选产物缺失或为空：$expected" }
        }
        check(files.none { it.name.endsWith("-ksp.jar") }) { "候选仓库不得包含旧处理器制品" }
        check(files.count { it.extension == "aar" } == 1) { "候选仓库必须仅含唯一库制品" }
        fun checkBytes(bytes: ByteArray, label: String) {
            check(!bytes.toString(Charsets.ISO_8859_1).contains(sentinel)) { "候选产物包含敏感哨兵：$label" }
            if (label.endsWith(".jar") || label.endsWith(".aar") || label.endsWith(".zip")) {
                ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        if (!entry.isDirectory) checkBytes(zip.readBytes(), label + ":" + entry.name)
                    }
                }
            }
        }
        files.forEach { checkBytes(it.readBytes(), it.name) }
        val pomFile = files.single { it.extension == "pom" }
        val document = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }.newDocumentBuilder().parse(pomFile)
        val root = document.documentElement
        fun directValue(name: String): String = (0 until root.childNodes.length).map { root.childNodes.item(it) }
            .single { it.nodeName == name }.textContent.trim()
        check(directValue("groupId") == mavenGroupId && directValue("artifactId") == mavenArtifactId && directValue("version") == publishVersion) { "候选坐标不一致" }
        check(listOf("licenses", "developers", "email", "scm").all { document.getElementsByTagName(it).length > 0 }) { "发布元数据不完整" }
        val blacklist = listOf("rxjava", "rxandroid", "eventbus", "multidex", "gson", "appcompat", "fragment", "viewbinding", "auto-service", "symbol-processing-api", "junit", "kotlinx-coroutines-test", "robolectric", "mockwebserver", "hilt-android", "ui-tooling", "material-icons-extended", "firebase", "jpush", "umeng", "sensorsdata", "bugly", "mmkv", "coil", "glide")
        val dependencies = document.getElementsByTagName("dependency")
        val dependencyCoordinates = (0 until dependencies.length).map { index ->
            val dependency = dependencies.item(index)
            val fields = (0 until dependency.childNodes.length).map { dependency.childNodes.item(it) }
            listOf("groupId", "artifactId", "version").joinToString(":") { field ->
                fields.singleOrNull { it.nodeName == field }?.textContent?.trim().orEmpty()
            }
        }
        check(dependencyCoordinates.none { it.substringBeforeLast(':') in setOf(
            "com.github.asasa868.DuskMVX:ui", "io.github.asasa868:Dusk-ui",
        ) }) { "主库不得反向依赖界面库" }
        val leaks = dependencyCoordinates.filter { dependency -> blacklist.any { dependency.contains(it, ignoreCase = true) } }
        check(leaks.isEmpty()) { "发布依赖命中黑名单：$leaks" }
        val runtimeCoordinates = configurations.getByName("releaseRuntimeClasspath").resolvedConfiguration.resolvedArtifacts.map {
            it.moduleVersion.id.toString()
        }.sorted()
        // androidx.credentials 通过 androidx.biometric 间接引入 fragment 与 appcompat（生物认证的 Fragment 宿主）。
        // 这两个坐标只允许在认证链确实存在时传递带入；库自身源码仍由 verifyPackageBoundaries 全局禁止。
        val authTransitiveAllowlist = listOf("androidx.fragment:", "androidx.appcompat:")
        val hasBiometric = runtimeCoordinates.any { it.startsWith("androidx.biometric:biometric") }
        val runtimeLeaks = runtimeCoordinates.filter { dependency ->
            val blacklisted = blacklist.any { dependency.contains(it, ignoreCase = true) }
            blacklisted && !(hasBiometric && authTransitiveAllowlist.any { dependency.startsWith(it) })
        }
        check(runtimeLeaks.isEmpty()) { "传递运行依赖命中黑名单：$runtimeLeaks" }
        ZipFile(files.single { it.extension == "aar" }).use { zip ->
            val rules = zip.getEntry("proguard.txt")?.let { zip.getInputStream(it).bufferedReader().use { reader -> reader.readText() } }.orEmpty()
            check(listOf("-optimizationpasses", "BaseApplicationLifecycle", "eventbus", "com.lzq.dawn").none { rules.contains(it, ignoreCase = true) }) { "消费者规则包含禁用内容" }
            check(rules.contains("com.lzq.dusk.core.plugin.DuskPlugin")) { "消费者规则缺少插件契约" }
        }
        if (providers.gradleProperty("signRelease").orNull == "true") {
            requiredSuffixes.forEach { suffix ->
                val artifact = files.single { it.name.endsWith(suffix) }
                check(files.any { it.name == artifact.name + ".asc" }) { "候选缺少签名：${artifact.name}.asc" }
            }
        }
        val report = layout.buildDirectory.file("reports/candidate-validation.txt").get().asFile
        report.parentFile.mkdirs()
        val mainReport = "坐标=$mavenGroupId:$mavenArtifactId:$publishVersion\n文件数=${files.size}\n依赖数=${dependencies.length}\n主库制品、哨兵、发布元数据、消费者规则、依赖黑名单与接口基线通过\n" + dependencyCoordinates.joinToString("\n") + "\n实际运行依赖：\n" + runtimeCoordinates.joinToString("\n")
        val uiReport = uiBuild.file("reports/candidate-validation.txt").get().asFile.readText()
        val coordinates = CandidateCoordinateContract.validate(mainReport, uiReport, publishVersion)
        if (jitpack) {
            val repository = report.parentFile.resolve("jitpack-repository")
            candidate.copyRecursively(repository, overwrite = true)
            uiBuild.dir("candidate-repository").get().asFile.copyRecursively(repository, overwrite = true)
            CandidateCoordinateContract.stageAggregate(repository, coordinates, publishVersion)
        }
        report.writeText("$mainReport\n界面库=${coordinates.ui}\n双制品版本及依赖一致\n")
    }
}

tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    maxHeapSize = "2g"
}
