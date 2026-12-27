import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * @projectName DuskMVX.buildSrc
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 09:39
 * @version 2.11.3
 * @description: 共享两库的归档和候选校验，按制品区分调试类与依赖限制。
 *
 * 文件内容由调用方提供，任务各自负责提取、签名和生成报告。
 */
enum class ReleaseArtifactContract {
    MAIN,
    UI;

    /** 保留签名需要的后缀及报告中按原顺序列出的依赖。 */
    data class Candidate(val requiredSuffixes: List<String>, val dependencies: List<String>)

    /** 遍历所有条目，返回是否包含有效类。主库发现调试实现或空入口引用运行能力时立即失败。 */
    fun hasClasses(entries: Sequence<ZipEntry>, readBytes: (ZipEntry) -> ByteArray): Boolean {
        var found = false
        for (entry in entries) {
            val name = entry.name
            if (this == MAIN) {
                check(debugPrefixes.none(name::startsWith)) { "发布制品包含调试实现：$name" }
                if (!entry.isDirectory) {
                    val bytes = readBytes(entry)
                    if (stubPrefixes.any(name::startsWith)) {
                        val code = bytes.toString(Charsets.ISO_8859_1)
                        check(runtimeReferences.none(code::contains)) { "发布观测空入口引用运行能力：$name" }
                    }
                }
            }
            if (!entry.isDirectory && name.endsWith(".class") && !name.startsWith("META-INF/")) found = true
        }
        return found
    }

    /**
     * 按仓库路径、文件长度和内容检查指定坐标的候选，返回签名和报告所需数据。
     * 渠道制品不得携带模块元数据。界面库须另传主库的组名和制品名，版本跟随当前候选。
     * 缺失、重复、命中哨兵、元数据或依赖违规均中止校验，解析错误向调用者传播。
     */
    fun checkCandidate(
        repository: File,
        sizes: Map<File, Long>,
        group: String,
        artifact: String,
        version: String,
        jitpack: Boolean,
        sentinel: String,
        mainModule: String? = null,
        readBytes: (File) -> ByteArray,
    ): Candidate {
        val files = sizes.keys
        val suffixes = if (jitpack) {
            check(files.none { it.extension == "module" }) { "渠道候选不得包含模块元数据" }
            listOf(".aar", ".pom", "-sources.jar")
        } else {
            listOf(".aar", ".pom", ".module", "-sources.jar")
        }
        val directory = repository.resolve(group.replace('.', '/')).resolve("$artifact/$version")
        for (suffix in suffixes) {
            val expected = directory.resolve("$artifact-$version$suffix")
            check((sizes[expected] ?: 0L) > 0L) { "候选产物缺失或为空：$expected" }
        }
        check(files.none { it.name.endsWith("-ksp.jar") }) {
            if (this == MAIN) "候选仓库不得包含旧处理器制品" else "候选仓库不得包含处理器制品"
        }
        check(files.count { it.extension == "aar" } == 1) {
            if (this == MAIN) "候选仓库必须仅含唯一库制品" else "候选仓库必须仅含唯一 UI 制品"
        }
        files.forEach { checkSentinel(readBytes(it), it.name, sentinel) }
        val pom = readBytes(files.single { it.extension == "pom" })
        val dependencies = checkPom(pom, group, artifact, version, mainModule)
        return Candidate(suffixes, dependencies)
    }

    /** 按制品匹配依赖黑名单，主库运行时的认证链放行条件仍在任务中处理。 */
    fun isBlacklisted(coordinate: String): Boolean =
        blacklist.any { coordinate.contains(it, ignoreCase = true) } ||
            (this == UI && uiBlacklist.any { coordinate.contains(it, ignoreCase = true) })

    private fun checkPom(
        pom: ByteArray,
        group: String,
        artifact: String,
        version: String,
        mainModule: String?,
    ): List<String> {
        val document = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }.newDocumentBuilder().parse(pom.inputStream())
        val root = document.documentElement
        val children = (0 until root.childNodes.length).map { root.childNodes.item(it) }
        fun directValue(name: String) = children.single { it.nodeName == name }.textContent.trim()
        check(directValue("groupId") == group && directValue("artifactId") == artifact && directValue("version") == version) {
            "候选坐标不一致"
        }
        check(listOf("licenses", "developers", "email", "scm").all { document.getElementsByTagName(it).length > 0 }) {
            "发布元数据不完整"
        }
        val nodes = document.getElementsByTagName("dependency")
        val dependencies = (0 until nodes.length).map { index ->
            val dependency = nodes.item(index)
            val fields = (0 until dependency.childNodes.length).map { dependency.childNodes.item(it) }
            listOf("groupId", "artifactId", "version").joinToString(":") { field ->
                fields.singleOrNull { it.nodeName == field }?.textContent?.trim().orEmpty()
            }
        }
        when (this) {
            MAIN -> check(dependencies.none { it.substringBeforeLast(':') in uiModules }) { "主库不得反向依赖界面库" }
            UI -> {
                val expected = "${checkNotNull(mainModule)}:$version"
                val matches = dependencies.filter { it.substringBeforeLast(':') == mainModule }
                check(matches == listOf(expected)) { "UI POM 对主库依赖坐标必须恰好是 $expected，实际 $dependencies" }
            }
        }
        val leaks = dependencies.filter(::isBlacklisted)
        check(leaks.isEmpty()) { "发布依赖命中黑名单：$leaks" }
        return dependencies
    }

    companion object {
        /** 返回根目录的唯一类归档。缺失或重复时由调用方抛出原有的任务异常。 */
        fun classesJar(entries: Sequence<ZipEntry>, fail: (String) -> Nothing): ZipEntry {
            val jars = entries.filter { it.name == "classes.jar" && !it.isDirectory }.toList()
            if (jars.size != 1) fail("AAR 必须包含唯一 classes.jar，实际 ${jars.size}")
            return jars.single()
        }

        private fun checkSentinel(bytes: ByteArray, label: String, sentinel: String) {
            check(!bytes.toString(Charsets.ISO_8859_1).contains(sentinel)) { "候选产物包含敏感哨兵：$label" }
            if (label.endsWith(".jar") || label.endsWith(".aar") || label.endsWith(".zip")) {
                ZipInputStream(bytes.inputStream()).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        if (!entry.isDirectory) checkSentinel(zip.readBytes(), "$label:${entry.name}", sentinel)
                    }
                }
            }
        }

        private val uiModules = setOf("${CandidateCoordinateContract.MODULE_GROUP}:ui", "io.github.asasa868:Dusk-ui")
        private val blacklist = listOf(
            "rxjava", "rxandroid", "eventbus", "multidex", "gson", "appcompat", "fragment",
            "viewbinding", "auto-service", "symbol-processing-api", "junit", "kotlinx-coroutines-test",
            "robolectric", "mockwebserver", "hilt-android", "ui-tooling", "material-icons-extended",
            "firebase", "jpush", "umeng", "sensorsdata", "bugly", "mmkv", "coil", "glide",
        )
        private val uiBlacklist = listOf("media3", "camera")
        private val debugPrefixes = listOf(
            "debug/export/", "debug/flags/", "debug/observe/",
            "telemetry/jank/DebugPerformance", "telemetry/jank/RuntimePerformance",
            "telemetry/jank/PerformanceSample", "storage/plugin/RuntimeLocalDataSnapshot",
            "storage/plugin/RuntimeDatabaseSnapshot", "storage/plugin/RuntimeTableSnapshot",
            "storage/plugin/RuntimeStore", "storage/plugin/LocalDataLoadState", "storage/plugin/LocalDataFailure",
        ).map { "com/lzq/dusk/$it" }
        private val stubPrefixes = listOf(
            "com/lzq/dusk/debug/panel/DuskRuntimePanelKt", "com/lzq/dusk/storage/plugin/RuntimeLocalData",
        )
        private val runtimeReferences = listOf(
            "com/lzq/dusk/debug/DuskDebug", "com/lzq/dusk/debug/plugin/DebugRuntime",
            "com/lzq/dusk/debug/observe/", "androidx/compose/material", "androidx/compose/foundation/",
            "androidx/compose/ui/node/", "androidx/compose/ui/platform/", "android/view/",
            "android/app/", "java/io/", "java/nio/file/", "java/lang/Thread",
            "java/util/concurrent/", "kotlinx/coroutines/", "android/os/Handler",
            "androidx/room/", "androidx/datastore/", "android/database/", "okhttp3/", "java/net/", "java/lang/reflect/",
        )
    }
}
