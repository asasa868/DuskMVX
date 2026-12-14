import java.security.MessageDigest
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory

buildscript {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
    dependencies { classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21") }
}

plugins {
    id("com.android.application") version "9.5.3"
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
}

// 双制品：主库坐标与可选 UI 坐标版本必须一致。默认取 JitPack 模块坐标，便于按 @aar 直接取归档；
// 仓库级坐标（com.github.asasa868:DuskMVX）是聚合 POM、本体为空 jar，主库与 UI 经模块坐标传递，
// 它可用但取不到 @aar，需要验证该写法时用 -PduskCoordinate 覆盖并只跑编译与单测。
// region snippet:consumer25.coordinate
val duskVersion = providers.gradleProperty("duskVersion").get()
val duskCoordinate = providers.gradleProperty("duskCoordinate").orNull?.takeIf { it.isNotBlank() }
    ?: "com.github.asasa868.DuskMVX:dusk:$duskVersion"
val duskUiCoordinate = providers.gradleProperty("duskUiCoordinate").orNull?.takeIf { it.isNotBlank() }
    ?: "com.github.asasa868.DuskMVX:ui:$duskVersion"
// endregion

android {
    namespace = "com.example.dusk.consumer25"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "37.0.0"
    defaultConfig {
        applicationId = "com.example.dusk.consumer25"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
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
    buildFeatures {
        // 2.3 的播放画面、相机取景与导航装配都以 Composable 形式暴露，夹具需要启用 Compose 编译。
        compose = true
    }
    testOptions.unitTests.all {
        it.systemProperty("duskVersion", duskVersion)
        it.systemProperty("duskCoordinate", duskCoordinate)
        it.systemProperty("duskUiCoordinate", duskUiCoordinate)
    }
}

// region snippet:consumer25.dependency
dependencies {
    implementation(duskCoordinate)
    // 可选 UI 制品：宿主按需追加一行即可，未引入时主库依赖图不变。
    implementation(duskUiCoordinate)
}
// endregion

dependencies {
    testImplementation("junit:junit:4.13.2")
    // 分栏导航的场景策略只在宿主显式使用时才需要；框架把它作为内部实现依赖，不进入 POM 编译作用域。
    implementation("androidx.compose.material3.adaptive:adaptive-navigation3:1.3.0")
}

// 直接解析单坐标的归档与 POM，取证不依赖工程内部模块或手工补充的处理器依赖。
val duskArchive by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}
val duskPom by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}
// UI 制品单独解析归档与 POM，用来核对它对主库依赖的实际坐标。
val duskUiArchive by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}
val duskUiPom by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}
dependencies {
    add(duskArchive.name, "$duskCoordinate@aar")
    add(duskPom.name, "$duskCoordinate@pom")
    add(duskUiArchive.name, "$duskUiCoordinate@aar")
    add(duskUiPom.name, "$duskUiCoordinate@pom")
}

/** 计算文件 SHA-256，用于把实际消费的归档与候选记录绑定。 */
fun sha256(file: File): String =
    MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }

tasks.register("verifySingleCoordinate") {
    group = "verification"
    description = "校验消费端解析到唯一的主库与 UI 坐标，且不携带 1.x 归档、处理器或测试库"
    dependsOn("assembleDebug")
    doLast {
        val report = layout.buildDirectory.file("reports/consumer-dependencies.txt").get().asFile
        report.parentFile.mkdirs()
        val lines = mutableListOf<String>()
        lines += "version=${providers.gradleProperty("duskVersion").get()}"
        lines += "coordinate=$duskCoordinate"
        val forbidden = listOf(
            "com.lzq.dawn", "auto-service-ksp", "com.google.devtools.ksp",
            "com.google.auto.service", "org.junit", "kotlinx-coroutines-test", "robolectric",
        )
        val resolved = mutableSetOf<String>()
        for (name in listOf("debugCompileClasspath", "debugRuntimeClasspath", "releaseRuntimeClasspath")) {
            val ids = configurations.getByName(name).incoming.resolutionResult.allComponents
                .mapNotNull { it.moduleVersion?.toString() }
                .sorted()
            lines += "[$name]"
            lines += ids
            resolved += ids
        }
        // 主库坐标形态随渠道不同：JitPack 多模块仓库是 com.github.asasa868.DuskMVX:dusk，
        // 候选仓库与 Maven Central 是 com.github.asasa868:DuskMVX / io.github.asasa868:Dusk。
        val duskCoordinates = resolved.filter {
            it.startsWith("com.github.asasa868:DuskMVX") || it.startsWith("com.github.asasa868.DuskMVX:dusk:")
        }
        check(duskCoordinates == listOf(duskCoordinate)) {
            "消费端必须只解析唯一主库坐标 $duskCoordinate，实际：$duskCoordinates"
        }
        val duskUiCoordinates = resolved.filter { it.startsWith("com.github.asasa868.DuskMVX:ui:") }
        check(duskUiCoordinates == listOf(duskUiCoordinate)) {
            "消费端必须只解析唯一 UI 坐标 $duskUiCoordinate，实际：$duskUiCoordinates"
        }
        // JitPack 模块形态下，UI POM 对主库的依赖是 com.github.asasa868.DuskMVX:dusk；
        // 它与消费端主坐标形态不同，但版本必须一致且必须真实解析成功。
        val uiMainModules = resolved.filter { it.startsWith("com.github.asasa868.DuskMVX:dusk:") }
        check(uiMainModules.isEmpty() || uiMainModules == listOf("com.github.asasa868.DuskMVX:dusk:$duskVersion")) {
            "UI POM 主库模块依赖版本必须与消费版本 $duskVersion 一致，实际：$uiMainModules"
        }
        check(resolved.none { id -> forbidden.any { id.startsWith(it) } }) {
            "消费端混入 1.x 归档、处理器或测试库：${resolved.filter { id -> forbidden.any { id.startsWith(it) } }}"
        }
        check(resolved.none { it.endsWith("-ksp") }) { "消费端不得携带 KSP 分类器" }
        val aar = duskArchive.singleFile
        check(aar.isFile && aar.length() > 0L) { "未解析到唯一 Dusk 归档" }
        lines += "sha256=" + sha256(aar)
        ZipFile(aar).use { zip ->
            check(zip.getEntry("classes.jar") != null) { "Dusk 归档缺少类文件包" }
            check(zip.getEntry("proguard.txt") != null) { "Dusk 归档缺少消费者混淆规则" }
        }
        val uiAar = duskUiArchive.singleFile
        check(uiAar.isFile && uiAar.length() > 0L) { "未解析到唯一 UI 归档" }
        lines += "uiCoordinate=" + duskUiCoordinate
        lines += "uiSha256=" + sha256(uiAar)
        ZipFile(uiAar).use { zip ->
            check(zip.getEntry("classes.jar") != null) { "UI 归档缺少类文件包" }
        }
        report.writeText(lines.joinToString("\n") + "\n")
        println("双坐标依赖报告：" + report.absolutePath)
    }
}

tasks.register("reportPomDependencies") {
    group = "verification"
    description = "记录主库与 UI 的 POM 声明依赖与宿主实际运行依赖树，并确认历史能力依赖作用域"
    dependsOn("verifySingleCoordinate")
    doLast {
        val report = layout.buildDirectory.file("reports/pom-dependencies.txt").get().asFile
        report.parentFile.mkdirs()
        val lines = mutableListOf<String>()
        lines += "coordinate=$duskCoordinate"
        val pom = duskPom.singleFile
        val document = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }.newDocumentBuilder().parse(pom)
        val dependencies = document.getElementsByTagName("dependency")
        lines += "pomDependencies=${dependencies.length}"
        val declaredArtifacts = mutableSetOf<String>()
        val compileVisible = mutableSetOf<String>()
        for (index in 0 until dependencies.length) {
            val dependency = dependencies.item(index)
            val fields = (0 until dependency.childNodes.length).map { dependency.childNodes.item(it) }
            fun value(name: String) = fields.singleOrNull { it.nodeName == name }?.textContent?.trim().orEmpty()
            val coordinate = value("groupId") + ":" + value("artifactId")
            declaredArtifacts += coordinate
            lines += coordinate + ":" + value("version")
            // 缺省作用域按 compile 处理；implementation 依赖在 POM 里是 runtime。
            if (value("scope").ifEmpty { "compile" } == "compile") compileVisible += coordinate
        }
        lines += "runtimeClasspath="
        lines += configurations.getByName("releaseRuntimeClasspath").incoming.resolutionResult.allComponents
            .mapNotNull { it.moduleVersion?.toString() }
            .sorted()
        // 2.1 新增：后台能力要求 POM 对消费端暴露 WorkManager 运行时。
        check(lines.any { it.startsWith("androidx.work:work-runtime") }) {
            "POM 未声明 androidx.work:work-runtime，2.1 的 work 能力对消费端不可见"
        }
        // 2.2 新增：NavKey 与 SceneStrategy 出现在公开签名中，必须对消费端编译可见。
        listOf("androidx.navigation3:navigation3-runtime", "androidx.navigation3:navigation3-ui").forEach { coordinate ->
            check(coordinate in compileVisible) {
                "POM 未以 compile 作用域暴露 $coordinate，2.2 的导航公开签名对消费端不可见"
            }
        }
        // 认证实现依赖只允许 runtime 作用域，不得进入消费端编译类路径。
        listOf("androidx.credentials:credentials", "androidx.biometric:biometric").forEach { coordinate ->
            check(coordinate !in compileVisible) {
                "POM 以 compile 作用域暴露了认证内部实现依赖 $coordinate"
            }
        }
        // 2.3 新增：MediaSessionService 出现在 DuskMediaSessionService 父类签名中，必须对消费端编译可见。
        check("androidx.media3:media3-session" in compileVisible) {
            "POM 未以 compile 作用域暴露 androidx.media3:media3-session，2.3 的后台播放基类对消费端不可见"
        }
        // 2.3 媒体与相机内部实现依赖必须声明在 POM 中，但仅允许 runtime 作用域。
        val internalMediaCameraDeps = listOf(
            "androidx.media3:media3-exoplayer",
            "androidx.media3:media3-exoplayer-hls",
            "androidx.media3:media3-exoplayer-dash",
            "androidx.media3:media3-datasource-okhttp",
            "androidx.media3:media3-ui",
            "androidx.lifecycle:lifecycle-process",
            "androidx.camera:camera-core",
            "androidx.camera:camera-camera2",
            "androidx.camera:camera-lifecycle",
            "androidx.camera:camera-video",
            "androidx.camera:camera-view",
            "androidx.camera:camera-compose",
            "androidx.exifinterface:exifinterface",
        )
        internalMediaCameraDeps.forEach { coordinate ->
            check(coordinate in declaredArtifacts) {
                "POM 缺少 2.3 内部实现依赖 $coordinate"
            }
            check(coordinate !in compileVisible) {
                "POM 以 compile 作用域暴露了 2.3 内部实现依赖 $coordinate"
            }
        }
        // 2.4 新增：JankStats 采集依赖必须声明在 POM 中，但仅允许 runtime 作用域。
        check("androidx.metrics:metrics-performance" in declaredArtifacts) {
            "POM 缺少 2.4 内部实现依赖 androidx.metrics:metrics-performance"
        }
        check("androidx.metrics:metrics-performance" !in compileVisible) {
            "POM 以 compile 作用域暴露了 2.4 内部实现依赖 androidx.metrics:metrics-performance"
        }
        // UI 制品的 POM 必须声明主库依赖；该依赖即使与消费端主坐标形态不同，也必须真实可解析，
        // 这里同时记录它的实际坐标并确认版本与本次消费版本一致。
        val uiPom = duskUiPom.singleFile
        val uiDocument = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }.newDocumentBuilder().parse(uiPom)
        val uiDependencies = uiDocument.getElementsByTagName("dependency")
        val uiLines = mutableListOf<String>()
        uiLines += "uiCoordinate=$duskUiCoordinate"
        uiLines += "uiPomDependencies=${uiDependencies.length}"
        val uiDependencyCoordinates = mutableListOf<String>()
        val uiMainVersions = mutableSetOf<String>()
        for (index in 0 until uiDependencies.length) {
            val dependency = uiDependencies.item(index)
            val fields = (0 until dependency.childNodes.length).map { dependency.childNodes.item(it) }
            fun value(name: String) = fields.singleOrNull { it.nodeName == name }?.textContent?.trim().orEmpty()
            val group = value("groupId")
            val artifact = value("artifactId")
            val coordinate = "$group:$artifact"
            uiDependencyCoordinates += coordinate
            uiLines += coordinate + ":" + value("version")
            if (group == "com.github.asasa868" && artifact == "DuskMVX" ||
                group == "com.github.asasa868.DuskMVX" && artifact == "dusk") {
                uiMainVersions += value("version")
            }
        }
        check(uiMainVersions.isNotEmpty()) {
            "UI POM 未声明主库依赖：${uiDependencyCoordinates.joinToString(", ")}"
        }
        check(uiMainVersions == setOf(duskVersion)) {
            "UI POM 主库依赖版本必须与消费版本 $duskVersion 一致，实际：$uiMainVersions"
        }
        listOf("media3", "camera", "material-icons-extended").forEach { marker ->
            check(uiDependencyCoordinates.none { it.contains(marker, ignoreCase = true) }) {
                "UI POM 引入了禁止的重型依赖：$marker"
            }
        }
        report.writeText(lines.joinToString("\n") + "\n")
        val uiReport = layout.buildDirectory.file("reports/ui-pom-dependencies.txt").get().asFile
        uiReport.parentFile.mkdirs()
        uiReport.writeText(uiLines.joinToString("\n") + "\n")
        println("POM 依赖报告：" + report.absolutePath)
        println("UI POM 依赖报告：" + uiReport.absolutePath)
    }
}

tasks.register("verifyConsumerProguard") {
    group = "verification"
    description = "校验消费者无需新增混淆规则，且 AAR 消费者规则包含插件契约与 Worker 保留"
    dependsOn("verifySingleCoordinate")
    doLast {
        val rules = layout.projectDirectory.file("proguard-rules.pro").asFile
        val directives = rules.readLines()
            .map { it.substringBefore('#').trim() }
            .filter { it.isNotEmpty() }
        check(directives.isEmpty()) { "消费者不应新增混淆指令：$directives" }
        ZipFile(duskArchive.singleFile).use { zip ->
            val entry = zip.getEntry("proguard.txt") ?: error("Dusk 归档缺少消费者混淆规则")
            val text = zip.getInputStream(entry).bufferedReader().use { it.readText() }
            check(text.contains("com.lzq.dusk.core.plugin.DuskPlugin")) { "消费者规则缺少插件契约" }
            check(text.contains("com.lzq.dusk.work.download.DuskDownloadWorker")) { "消费者规则缺少下载 Worker 保留" }
            check(text.contains("com.lzq.dusk.work.operation.DuskOperationWorker")) { "消费者规则缺少队列 Worker 保留" }
            check(listOf("com.lzq.dawn", "eventbus", "BaseApplicationLifecycle", "-dontwarn").none {
                text.contains(it, ignoreCase = true)
            }) { "消费者规则包含 1.x 污染" }
        }
        val report = layout.buildDirectory.file("reports/consumer-proguard.txt").get().asFile
        report.parentFile.mkdirs()
        report.writeText("consumerDirectives=0\npluginContract=present\nworkWorkers=present\nlegacyPollution=none\n")
        println("消费者规则报告：" + report.absolutePath)
    }
}

tasks.register("verifyR8Trimming") {
    group = "verification"
    description = "校验 R8 裁剪：未引用能力与 testing 包必须从 release 归档中移除，且至少保留一个框架类作对照"
    dependsOn("assembleRelease", "verifyConsumerProguard")
    doLast {
        val mapping = layout.buildDirectory.file("outputs/mapping/release/mapping.txt").get().asFile
        val usage = layout.buildDirectory.file("outputs/mapping/release/usage.txt").get().asFile
        check(mapping.isFile && mapping.length() > 0L) { "R8 未生成 mapping.txt" }
        check(usage.isFile && usage.length() > 0L) { "R8 未生成 usage.txt" }
        val mappingText = mapping.readText()
        val usageText = usage.readText()
        val trimmed = listOf(
            "com.lzq.dusk.testing",
            "com.lzq.dusk.network.stream.DuskSseClient",
            "com.lzq.dusk.network.stream.DuskWebSocketClient",
            "com.lzq.dusk.webview.tabs.DuskCustomTabs",
        )
        trimmed.forEach { name ->
            check(!mappingText.contains(name + ".") && !mappingText.contains(name + " ->")) {
                "R8 未裁剪未引用能力：$name"
            }
        }
        check(!mappingText.contains("com.lzq.dusk.testing")) { "testing 包不得保留在 release 归档" }
        check(usageText.contains("com.lzq.dusk.testing.harness.DuskTestHarness")) {
            "usage.txt 未记录 testing 包被裁剪"
        }
        // 门面 com.lzq.dusk.Dusk 的方法被 R8 内联进调用方后，类本身会被移除，
        // 映射里只剩 R8$$REMOVED$$CLASS 标记，不能当作「报告可信」的对照；
        // 对照改用映射到真实类名的 com.lzq.dusk. 框架类，标记与空目标都不算保留。
        val frameworkClassLine = Regex("""(com\.lzq\.dusk\.\S+) -> (\S*):""")
        val frameworkClassLines = mappingText.lineSequence()
            .mapNotNull { frameworkClassLine.matchEntire(it) }
            .toList()
        val retainedFrameworkClasses = frameworkClassLines.filter { match ->
            val target = match.groupValues[2]
            target.isNotEmpty() && !target.startsWith("R8$$")
        }
        check(retainedFrameworkClasses.isNotEmpty()) {
            "mapping.txt 里没有映射到真实类名的 com.lzq.dusk. 框架类，裁剪报告不可信"
        }
        // 夹具实际引用了 work 能力，Worker 必须被保留。
        check(mappingText.contains("com.lzq.dusk.work.download.DuskDownloadWorker ->")) {
            "引用了 DuskWork 却未保留下载 Worker 的映射"
        }
        val facadeMapping = frameworkClassLines
            .firstOrNull { match -> match.groupValues[1] == "com.lzq.dusk.Dusk" }
            ?.value
            ?: "none"
        val report = layout.buildDirectory.file("reports/r8-trimming.txt").get().asFile
        report.parentFile.mkdirs()
        report.writeText(
            buildString {
                appendLine("testingMappingEntries=" + mappingText.lineSequence().count { it.contains("com.lzq.dusk.testing") })
                appendLine("retainedFrameworkClasses=" + retainedFrameworkClasses.size)
                appendLine("facadeMapping=" + facadeMapping)
                trimmed.forEach { appendLine("trimmed=$it") }
            },
        )
        println("R8 裁剪报告：" + report.absolutePath)
    }
}
