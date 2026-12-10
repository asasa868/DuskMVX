import java.util.jar.JarEntry
import java.util.jar.JarFile
import org.gradle.api.publish.tasks.GenerateModuleMetadata
buildscript {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
    dependencies {
        classpath("org.jetbrains.kotlinx:binary-compatibility-validator:0.18.2")
    }
}

import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.io.ByteArrayInputStream

plugins {
    id("com.android.library")
    id("maven-publish")
    id("signing")
    id("com.google.devtools.ksp")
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
        viewBinding = true
    }

    sourceSets.named("main") {
        java.srcDirs(ProjectConfigs.javaSrc)
        kotlin.directories += ProjectConfigs.ktSrc
        jniLibs.srcDirs(ProjectConfigs.libs, ProjectConfigs.jniLibs)
    }

    lint {
        enable += "Deprecated"
    }

    testOptions { unitTests.isIncludeAndroidResources = true }

    publishing { singleVariant("release") { withSourcesJar() } }

}

// 仅在 JitPack 构建中关闭 GMM，规避其重写 sources 文件名导致的 404；
// 普通候选发布必须保留 GMM，供发布门禁校验并保留完整变体信息。
tasks.withType<GenerateModuleMetadata>().configureEach {
    enabled = System.getenv("JITPACK") != "true"
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.arch.core.testing)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    ksp(project(":auto-service-ksp"))
    // ---------------------------依赖---------------------------
    // 公开签名中出现的类型必须是 api；仅内部实现使用的依赖放到 implementation。
    api(libs.androidx.appcompat)
    api(libs.androidx.activity)
    api(libs.androidx.core.ktx)
    api(libs.androidx.fragment)
    api(libs.androidx.multidex)
    api(libs.auto.service.annotations)

    api(libs.androidx.lifecycle.viewmodel.ktx)
    api(libs.androidx.lifecycle.livedata.ktx)
    api(libs.androidx.lifecycle.runtime.ktx)

    api(libs.androidx.room.runtime)
    api(libs.androidx.room.ktx)

    api(libs.kotlin.coroutines.core)
    api(libs.kotlinx.coroutines.android)

    api(libs.gson)
    api(libs.okhttp)
    api(libs.retrofit)
    api(libs.reactivex.rxjava3)

    implementation(libs.reactivex.rxjava3.rxandroid)
    implementation(libs.okhttp.logging.interceptor)
    implementation(libs.eventbus)
    implementation(libs.androidx.exifinterface)

    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.junit4)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    // ---------------------------依赖---------------------------

    // -------------------------注解依赖--------------------------

    ksp(libs.eventbus.annotation)
    ksp(libs.androidx.lifecycle.common.compiler)
    ksp(libs.androidx.room.compiler)
    //ksp(libs.hilt.android.compiler)

    // -------------------------注解依赖--------------------------
}


// 认证只从显式参数或环境读取，不把本机私密属性复制进发布元数据。
val publishVersion = providers.gradleProperty("PUBLISH_VERSION").get()
val mavenGroupId = providers.gradleProperty("PUBLISH_GROUP_ID").get()
val mavenArtifactId = providers.gradleProperty("PUBLISH_ARTIFACT_ID").get()
require(listOf(publishVersion, mavenGroupId, mavenArtifactId).all { it.isNotBlank() }) {
    "发布坐标不得为空"
}
require(publishVersion == ProjectConfigs.versionName) {
    "PUBLISH_VERSION 与 ProjectConfigs.versionName 必须保持一致"
}

// 处理器以 dawn 坐标下的 ksp classifier 一并发布；仍只有 dawn 一个公开坐标。
val dawnKspProcessorJar by tasks.registering(Jar::class) {
    archiveClassifier.set("ksp")
    dependsOn(":auto-service-ksp:jar")
    from(zipTree(project(":auto-service-ksp").tasks.named<Jar>("jar").flatMap { it.archiveFile })) {
        exclude("META-INF/MANIFEST.MF", "META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA")
    }
    manifest {
        attributes(
            "Implementation-Title" to "Dusk AutoService KSP Processor",
            "Implementation-Version" to publishVersion,
        )
    }
}

afterEvaluate {
    publishing {
        repositories {
            maven {
                name = "Central"
                // 旧 OSSRH 发布入口已日落，改用 Central Portal 的 OSSRH Staging API 兼容端点。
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
                artifact(dawnKspProcessorJar)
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
    // 本地候选产物不需要真实签名；远端发布仍由维护者显式启用。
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

val verifyCandidate = tasks.register("verifyCandidate") {
    group = "verification"
    description = "检查候选坐标、敏感映射与处理器依赖边界"
    dependsOn("publishReleasePublicationToCandidateRepository")
    doLast {
        val candidate = layout.buildDirectory.dir("candidate-repository").get().asFile
        val sentinel = providers.gradleProperty("credentialSentinel").orElse("SENTINEL_DUSKMVX_13_9f82c").get()
        val files = candidate.walkTopDown().filter { it.isFile }.toList()
        // JitPack 构建已按发布修复关闭 GMM，不要求 .module；本地与持续集成候选仍强制校验完整元数据。
        val requiredSuffixes = if (System.getenv("JITPACK") == "true") {
            listOf(".aar", ".pom", "-sources.jar")
        } else {
            listOf(".aar", ".pom", ".module", "-sources.jar")
        }
        check(requiredSuffixes.all { suffix -> files.any { it.name.endsWith(suffix) } }) { "候选产物不完整" }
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
        files.forEach { file ->
            checkBytes(file.readBytes(), file.name)
        }
        val pom = files.single { it.extension == "pom" }.readText()
        check(pom.contains("<groupId>$mavenGroupId</groupId>") && pom.contains("<artifactId>$mavenArtifactId</artifactId>") && pom.contains("<version>$publishVersion</version>")) { "候选坐标不一致" }
        check(pom.contains("<licenses>") && pom.contains("<developers>") && pom.contains("<email>") && pom.contains("<scm>")) { "POM 缺少发布元数据" }
        check(!pom.contains("auto-service-ksp") && !pom.contains("symbol-processing-api") && !pom.contains("<artifactId>auto-service</artifactId>")) { "处理器实现泄漏到运行依赖" }
        check(!pom.contains("hilt-android") && !pom.contains("ui-tooling") && !pom.contains("material-icons-extended") && !pom.contains("compose-bom")) { "POM 仍暴露已移除的 Compose/Hilt 依赖" }
        val aar = files.single { it.extension == "aar" }
        ZipFile(aar).use { zip ->
            val rules = zip.getEntry("proguard.txt")?.let { entry ->
                zip.getInputStream(entry).readBytes().toString(Charsets.UTF_8)
            }.orEmpty()
            check(!rules.contains("-optimizationpasses")) { "consumer rules 不应包含 app 级优化参数" }
            check(rules.contains("com.lzq.dawn.base.app.BaseApplicationLifecycle")) { "consumer rules 缺少 ServiceLoader keep" }
        }
        val kspJar = files.singleOrNull { it.name.endsWith("-ksp.jar") }
            ?: throw GradleException("候选缺少 ksp classifier 处理器产物")
        ZipFile(kspJar).use { zip ->
            check(zip.getEntry("META-INF/services/com.google.devtools.ksp.processing.SymbolProcessorProvider") != null) {
                "ksp classifier 缺少处理器注册"
            }
            check(zip.getEntry("com/dusk/auto_service_ksp/AutoServiceProcessor.class") != null) {
                "ksp classifier 缺少处理器实现"
            }
        }
        if (providers.gradleProperty("signRelease").orNull == "true") {
            listOf(".aar", ".pom", ".module", "-sources.jar", "-ksp.jar").forEach { suffix ->
                val artifact = files.singleOrNull { it.name.endsWith(suffix) }
                    ?: throw GradleException("缺少签名目标：$suffix")
                check(files.any { it.name == artifact.name + ".asc" }) { "候选缺少签名：${artifact.name}.asc" }
            }
        }
        val report = layout.buildDirectory.file("reports/candidate-validation.txt").get().asFile
        report.parentFile.mkdirs()
        report.writeText("坐标=$mavenGroupId:$mavenArtifactId:$publishVersion\n文件数=" + files.size + "\n哨兵、元数据、consumer rules、依赖边界与处理器 classifier 通过\n")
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

// 显式人工动作：把已通过兼容端点上交的制品交接为 USER_MANAGED 部署。
// 不依赖任何上传、候选或发布任务，默认构建、CI 与 GitHub Release 路径都不会触发。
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
        // 只复用既有凭据注入机制，凭据与认证头都不得出现在日志或异常信息里。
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


// BCV 0.18.2 官方任务类型显式适配（AGP9 自动注册不可用）：
// 显式提取并校验 release AAR 的唯一 classes.jar（ZIP 有效且含 .class），
// 提取任务禁用 up-to-date 且先清理旧 jar；check 图含 validate+compare，不含 update。
abstract class DawnAbiExtract : DefaultTask() {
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
        if (out.exists() && !out.delete()) throw GradleException("无法清理旧提取 jar：$out")
        val temp = File(out.parentFile, out.name + ".tmp")
        try {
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
                    if (!entry.isDirectory) jar.getInputStream(entry).use { it.readBytes() }
                    if (!entry.isDirectory && entry.name.endsWith(".class") && !entry.name.startsWith("META-INF/")) classes++
                }
                if (classes == 0) throw GradleException("classes.jar 不含 .class")
            }
            if (!temp.renameTo(out)) { temp.copyTo(out, overwrite = true); temp.delete() }
        } finally {
            if (temp.exists()) temp.delete()
        }
    }
}

val dawnAbiExtract by tasks.registering(DawnAbiExtract::class) {
    dependsOn("assembleRelease")
    aar.set(layout.buildDirectory.file("outputs/aar/dawn-release.aar"))
    outputJar.set(layout.buildDirectory.file("abi/dawn-classes.jar"))
    outputs.upToDateWhen { false }
}

val dawnApiDump by tasks.registering(kotlinx.validation.KotlinApiBuildTask::class) {
    dependsOn(dawnAbiExtract)
    inputJar.set(dawnAbiExtract.flatMap { it.outputJar })
    outputApiFile.set(layout.buildDirectory.file("abi/generated/dawn.api"))
}

val dawnApiValidate by tasks.registering {
    dependsOn(dawnApiDump)
    doLast {
        val generated = layout.buildDirectory.file("abi/generated/dawn.api").get().asFile
        val golden = layout.projectDirectory.file("api/dawn.api").asFile
        if (!generated.isFile || generated.length() == 0L) throw GradleException("生成的 ABI 为空或缺失")
        if (!golden.isFile || golden.length() == 0L) throw GradleException("golden ABI 为空或缺失")
    }
}

val dawnApiUpdate by tasks.registering(Copy::class) {
    dependsOn(dawnApiDump)
    from(dawnApiDump.flatMap { it.outputApiFile })
    into(layout.projectDirectory.dir("api"))
    rename { "dawn.api" }
}

val dawnApiCheck by tasks.registering(kotlinx.validation.KotlinApiCompareTask::class) {
    dependsOn(dawnApiValidate)
    projectApiFile.set(layout.projectDirectory.file("api/dawn.api"))
    generatedApiFile.set(dawnApiDump.flatMap { it.outputApiFile })
}

// 扩展独立初始化沙箱用例后实测测试进程 OOM，仅调整测试堆上限。
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    maxHeapSize = "2g"
}
