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
    alias(libs.plugins.compose.compiler)
}

android {
    // UI 制品的包根与主库分离，消费者可同时依赖两者而不产生类名冲突。
    namespace = "com.lzq.dusk.ui"
    // 与主库同为小写下划线前缀；独立前缀避免与主库资源合并时重名。
    resourcePrefix = "dusk_ui_"
    compileSdk {
        version = release(ProjectConfigs.compileSdk) {
            minorApiLevel = ProjectConfigs.compileSdkMinor
        }
    }
    buildToolsVersion = ProjectConfigs.buildToolsVersion

    defaultConfig {
        minSdk = ProjectConfigs.minSdk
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
    }

    lint {
        enable += "Deprecated"
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    publishing { singleVariant("release") { withSourcesJar() } }
}

// 与主库一致，发布变体也运行同一组单元测试。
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
    // UI 只消费主库公开 API，单向依赖；主库永不反向依赖本制品。
    api(project(":dusk"))
    api(platform(libs.bom))
    api(libs.ui)
    api(libs.androidx.glance.widget)
    api(libs.androidx.foundation)
    api(libs.androidx.material3)
    // @Preview 注解只在编译期需要，不进入发布 POM，也不把 tooling 带给消费者。
    compileOnly(libs.ui.tooling.preview)
    debugImplementation(libs.androidx.ui.tooling)
    testImplementation(libs.junit4)
    // 组件行为只能在组合中验证；以下依赖只进入测试与 debug 变体，不改变发布 POM。
    testImplementation(libs.robolectric)
    testImplementation(libs.ui.test.junit4)
    testImplementation(libs.ui.test.manifest)
    debugImplementation(libs.ui.test.manifest)
}

val publishVersion = providers.gradleProperty("PUBLISH_VERSION").get()
val jitpack = System.getenv("JITPACK") == "true"
val mavenGroupId = if (jitpack) CandidateCoordinateContract.MODULE_GROUP else providers.gradleProperty("PUBLISH_GROUP_ID").get()
val mavenMainArtifactId = if (jitpack) "dusk" else providers.gradleProperty("PUBLISH_ARTIFACT_ID").get()
val mavenArtifactId = if (jitpack) "ui" else providers.gradleProperty("PUBLISH_UI_ARTIFACT_ID").orNull?.takeIf { it.isNotBlank() } ?: "Dusk-ui"
// 渠道可能要求 UI 与主库分属不同组名（JitPack 的模块形态为 com.github.asasa868.DuskMVX:ui），
// 默认与主库同组，只有显式参数才拆分。
val uiGroupId = if (jitpack) mavenGroupId else providers.gradleProperty("PUBLISH_UI_GROUP_ID").orNull?.takeIf { it.isNotBlank() } ?: mavenGroupId
require(listOf(publishVersion, mavenGroupId, mavenMainArtifactId, mavenArtifactId, uiGroupId).all { it.isNotBlank() }) {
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
                groupId = uiGroupId
                artifactId = mavenArtifactId
                version = publishVersion
                pom {
                    name.set(mavenArtifactId)
                    description.set("Optional DuskMVX UI kit built on the Dusk framework")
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

abstract class DuskUiAbiExtract : DefaultTask() {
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
        ZipFile(aarFile).use { zip ->
            val entries = zip.entries().asSequence()
                .filter { it.name == "classes.jar" && !it.isDirectory }.toList()
            if (entries.size != 1) throw GradleException("AAR 必须包含唯一 classes.jar，实际 ${entries.size}")
            zip.getInputStream(entries[0]).use { input -> out.outputStream().use { input.copyTo(it) } }
        }
        if (out.length() == 0L) throw GradleException("classes.jar 为空")
        JarFile(out).use { jar ->
            var classes = 0
            val entries = jar.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (!entry.isDirectory && entry.name.endsWith(".class") && !entry.name.startsWith("META-INF/")) classes++
            }
            if (classes == 0) throw GradleException("classes.jar 不含 .class")
        }
    }
}

val duskUiAbiExtract = tasks.register<DuskUiAbiExtract>("duskUiAbiExtract") {
    dependsOn("assembleRelease")
    aar.set(layout.buildDirectory.file("outputs/aar/dusk-ui-release.aar"))
    outputJar.set(layout.buildDirectory.file("abi/dusk-ui-classes.jar"))
    outputs.upToDateWhen { false }
}

val duskApiDump = tasks.register<kotlinx.validation.KotlinApiBuildTask>("duskApiDump") {
    dependsOn(duskUiAbiExtract)
    inputJar.set(duskUiAbiExtract.flatMap { it.outputJar })
    outputApiFile.set(layout.buildDirectory.file("abi/generated/dusk-ui.api"))
}

val duskApiValidate = tasks.register("duskApiValidate") {
    dependsOn(duskApiDump)
    val generated = layout.buildDirectory.file("abi/generated/dusk-ui.api").get().asFile
    val golden = layout.projectDirectory.file("api/dusk-ui.api").asFile
    doLast {
        if (!generated.isFile || generated.length() == 0L) throw GradleException("生成的 ABI 为空或缺失")
        if (!golden.isFile || golden.length() == 0L) throw GradleException("golden ABI 为空或缺失")
    }
}

val duskApiUpdate = tasks.register<Copy>("duskApiUpdate") {
    dependsOn(duskApiDump)
    from(duskApiDump.flatMap { it.outputApiFile })
    into(layout.projectDirectory.dir("api"))
    rename { "dusk-ui.api" }
}

val duskApiCheck = tasks.register<kotlinx.validation.KotlinApiCompareTask>("duskApiCheck") {
    dependsOn(duskApiValidate)
    projectApiFile.set(layout.projectDirectory.file("api/dusk-ui.api"))
    generatedApiFile.set(duskApiDump.flatMap { it.outputApiFile })
}

val verifyPackageBoundaries = tasks.register("verifyPackageBoundaries") {
    group = "verification"
    description = "检查 UI 制品不得反向依赖重型能力包，且包根只保留入口 facade"
    val sources = fileTree("src/main") { include("**/*.kt", "**/*.java") }
    inputs.files(sources)
    val moduleDirectory = layout.projectDirectory.asFile
    doLast {
        // UI 层只允许消费主库的公开基础能力；媒体、相机、推送等重型能力一律禁止。
        val forbiddenPackages = listOf(
            "com.lzq.dusk.camera", "com.lzq.dusk.media", "com.lzq.dusk.push",
            "com.lzq.dusk.session", "com.lzq.dusk.network", "com.lzq.dusk.storage",
            "com.lzq.dusk.webview", "com.lzq.dusk.navigation", "com.lzq.dusk.work",
            "com.lzq.dusk.auth", "com.lzq.dusk.debug", "com.lzq.dusk.telemetry",
            "com.lzq.dusk.testing",
        )
        val forbiddenLibraries = listOf(
            "androidx.appcompat", "androidx.fragment", "com.google.gson", "io.reactivex",
            "org.greenrobot.eventbus", "com.lzq.dawn", "com.google.auto.service",
            "org.junit", "junit", "kotlinx.coroutines.test", "org.robolectric",
            "okhttp3.mockwebserver", "mockwebserver3", "androidx.compose.ui.test", "androidx.test",
            "androidx.media3", "androidx.camera", "androidx.compose.material.icons",
            "com.google.android.material", "firebase", "jpush", "umeng", "sensorsdata",
            "bugly", "mmkv", "coil", "glide",
        )
        val violations = mutableListOf<String>()
        sources.sortedBy { it.path }.forEach { source ->
            val text = source.readText().replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), " ")
                .replace(Regex("(?m)//.*$"), "")
            val strict = forbiddenPackages + forbiddenLibraries
            Regex("\\bimport\\s+(?:static\\s+)?([\\w.*]+)").findAll(text).forEach { match ->
                val imported = match.groupValues[1]
                if (strict.any { imported == it || imported.startsWith("$it.") }) {
                    violations += "${source.relativeTo(moduleDirectory)}：UI 制品禁止导入 $imported"
                }
            }
        }
        val facadeRoot = "com.lzq.dusk.ui"
        val allowedRootTypes = setOf("DuskUi")
        val typeDeclaration = Regex(
            "(?m)^(?:@[^\\n]*\\n)*(?:(?:public|internal|private|protected|abstract|open|final|sealed|data|enum|value|annotation|inner)\\s+)*" +
                "(?:fun\\s+)?(?:class|interface|object|typealias)\\s+([A-Za-z_]\\w*)"
        )
        sources.sortedBy { it.path }.forEach { source ->
            val text = source.readText().replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), " ")
                .replace(Regex("(?m)//.*$"), "")
            val packageName = Regex("(?m)^\\s*package\\s+([\\w.]+)").find(text)?.groupValues?.get(1).orEmpty()
            if (packageName != facadeRoot) return@forEach
            typeDeclaration.findAll(text).forEach { match ->
                val type = match.groupValues[1]
                if (type !in allowedRootTypes) {
                    violations += "${source.relativeTo(moduleDirectory)}：UI 包根只允许入口 facade，发现 $packageName.$type"
                }
            }
        }
        if (violations.isNotEmpty()) throw GradleException("UI 制品依赖越界：\n" + violations.joinToString("\n"))
        logger.lifecycle("UI 制品边界通过，共检查 ${sources.files.size} 个源码文件")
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
    description = "检查 UI 候选制品、敏感信息、发布元数据与主库依赖坐标"
    dependsOn("publishReleasePublicationToCandidateRepository", verifyPackageBoundaries, duskApiCheck)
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
        val coordinatePath = uiGroupId.replace('.', '/') + "/$mavenArtifactId/$publishVersion/"
        requiredSuffixes.forEach { suffix ->
            val expected = candidate.resolve(coordinatePath + "$mavenArtifactId-$publishVersion$suffix")
            check(expected.isFile && expected.length() > 0L) { "候选产物缺失或为空：$expected" }
        }
        check(files.none { it.name.endsWith("-ksp.jar") }) { "候选仓库不得包含处理器制品" }
        check(files.count { it.extension == "aar" } == 1) { "候选仓库必须仅含唯一 UI 制品" }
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
        check(directValue("groupId") == uiGroupId && directValue("artifactId") == mavenArtifactId && directValue("version") == publishVersion) { "候选坐标不一致" }
        check(listOf("licenses", "developers", "email", "scm").all { document.getElementsByTagName(it).length > 0 }) { "发布元数据不完整" }
        val blacklist = listOf(
            "rxjava", "rxandroid", "eventbus", "multidex", "gson", "appcompat", "fragment",
            "viewbinding", "auto-service", "symbol-processing-api", "junit", "kotlinx-coroutines-test",
            "robolectric", "mockwebserver", "hilt-android", "ui-tooling", "material-icons-extended",
            "firebase", "jpush", "umeng", "sensorsdata", "bugly", "mmkv", "coil", "glide",
            "media3", "camera",
        )
        val dependencies = document.getElementsByTagName("dependency")
        val dependencyCoordinates = (0 until dependencies.length).map { index ->
            val dependency = dependencies.item(index)
            val fields = (0 until dependency.childNodes.length).map { dependency.childNodes.item(it) }
            listOf("groupId", "artifactId", "version").joinToString(":") { field ->
                fields.singleOrNull { it.nodeName == field }?.textContent?.trim().orEmpty()
            }
        }
        // UI 制品的 POM 必须把主库依赖固定为同一个发布坐标，JitPack 上的模块坐标由构建参数决定。
        val mainCoordinate = "$mavenGroupId:$mavenMainArtifactId:$publishVersion"
        val mainDependencies = dependencyCoordinates.filter {
            it.substringBeforeLast(':') == "$mavenGroupId:$mavenMainArtifactId"
        }
        check(mainDependencies == listOf(mainCoordinate)) { "UI POM 对主库依赖坐标必须恰好是 $mainCoordinate，实际 $dependencyCoordinates" }
        val leaks = dependencyCoordinates.filter { dependency -> blacklist.any { dependency.contains(it, ignoreCase = true) } }
        check(leaks.isEmpty()) { "发布依赖命中黑名单：$leaks" }
        val report = layout.buildDirectory.file("reports/candidate-validation.txt").get().asFile
        report.parentFile.mkdirs()
        report.writeText(
            "坐标=$uiGroupId:$mavenArtifactId:$publishVersion\n主库依赖=$mainCoordinate\n文件数=${files.size}\n" +
                "依赖数=${dependencies.length}\n唯一制品、哨兵、发布元数据、主库依赖与依赖黑名单通过\n" +
                dependencyCoordinates.joinToString("\n") + "\n",
        )
    }
}

tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    maxHeapSize = "2g"
}

// 复用 Android 单测的编译产物和 Robolectric 环境，不在构建脚本复制令牌数值。
afterEvaluate {
    val androidTests = tasks.named<org.gradle.api.tasks.testing.Test>("testDebugUnitTest").get()
    fun designTask(name: String, action: String) = tasks.register<org.gradle.api.tasks.testing.Test>(name) {
        group = if (action == "check") "verification" else "design"
        description = if (action == "check") "只读校验设计产物与已审核基线；须先导出" else "导出四份中性设计快照及原生设计投影"
        dependsOn(androidTests.dependsOn)
        testClassesDirs = androidTests.testClassesDirs
        classpath = androidTests.classpath
        systemProperties(androidTests.systemProperties)
        jvmArgs(androidTests.jvmArgs ?: emptyList<String>())
        jvmArgumentProviders.addAll(androidTests.jvmArgumentProviders)
        workingDir = project.layout.projectDirectory.asFile
        systemProperty("dusk.designExportAction", action)
        systemProperty("dusk.designExportModule", project.layout.projectDirectory.asFile.absolutePath)
        filter { includeTestsMatching("com.lzq.dusk.ui.theme.export.DuskDesignArtifactTaskTest") }
        useJUnit()
        // 专用入口每次实际执行，检查任务不会触发生成或覆盖基线。
        outputs.upToDateWhen { false }
        outputs.cacheIf { false }
        if (action == "export") outputs.dir(layout.buildDirectory.dir("outputs/design-tokens"))
        else {
            inputs.dir(layout.projectDirectory.dir("src/test/resources/design-tokens"))
            mustRunAfter("exportDesignTokens")
        }
        outputs.file(layout.buildDirectory.file("reports/design-tokens/$action.txt"))
    }
    val export = designTask("exportDesignTokens", "export")
    val check = designTask("checkDesignTokens", "check")
    tasks.named("check") { dependsOn(export, check) }
}
