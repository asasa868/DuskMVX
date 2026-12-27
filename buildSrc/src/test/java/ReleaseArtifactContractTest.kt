import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.xml.sax.SAXParseException

/**
 * @projectName DuskMVX.buildSrc
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 09:36
 * @version 2.11.3
 * @description: 验证两个发布入口共用归档与元数据校验，同时保留各自的依赖边界。
 */
class ReleaseArtifactContractTest {
    @Test
    fun bothScriptsDelegateArchiveAndCandidateChecksToTheirOwnPolicy() {
        val missing = mutableListOf<String>()
        for ((module, policy) in mapOf("dusk" to "MAIN", "dusk-ui" to "UI")) {
            val script = File("../$module/build.gradle.kts").readText()
            for (call in listOf("hasClasses", "checkCandidate")) {
                if ("ReleaseArtifactContract.$policy.$call(" !in script) missing += "$module.$call"
            }
        }
        assertEquals(emptyList<String>(), missing)
    }

    @Test
    fun bothLibrariesRequireOneRootClassesJarAndRealClasses() {
        val jar = ZipEntry("classes.jar")
        val nested = ZipEntry("libs/classes.jar")
        for (entries in listOf(listOf(nested), listOf(jar, jar))) {
            assertThrows(IllegalStateException::class.java) {
                ReleaseArtifactContract.classesJar(entries.asSequence()) { error(it) }
            }
        }
        assertEquals(jar, ReleaseArtifactContract.classesJar(sequenceOf(nested, jar)) { error(it) })
        for (policy in ReleaseArtifactContract.entries) {
            assertFalse(policy.hasClasses(sequenceOf(ZipEntry("META-INF/Test.class"), ZipEntry("test/"))) { byteArrayOf() })
            assertTrue(policy.hasClasses(sequenceOf(ZipEntry("Test.class"))) { byteArrayOf() })
        }
    }

    @Test
    fun onlyMainRejectsDebugEntriesEvenAfterAnOrdinaryClass() {
        for (name in listOf("debug/observe/", "telemetry/jank/DebugPerformance.class", "storage/plugin/RuntimeStore.class")) {
            val entries = sequenceOf(ZipEntry("First.class"), ZipEntry("com/lzq/dusk/$name"))
            val failure = assertThrows(IllegalStateException::class.java) {
                ReleaseArtifactContract.MAIN.hasClasses(entries) { byteArrayOf() }
            }
            assertTrue(failure.message.orEmpty().contains(name))
            assertTrue(ReleaseArtifactContract.UI.hasClasses(entries) { error("界面库无需读取类内容") })
        }
    }

    @Test
    fun mainChecksRuntimeReferencesOnlyInObservationStubs() {
        for (name in listOf("debug/panel/DuskRuntimePanelKt", "storage/plugin/RuntimeLocalData")) {
            val stub = ZipEntry("com/lzq/dusk/$name.class")
            assertTrue(ReleaseArtifactContract.MAIN.hasClasses(sequenceOf(stub)) { "safe".toByteArray() })
            assertThrows(IllegalStateException::class.java) {
                ReleaseArtifactContract.MAIN.hasClasses(sequenceOf(stub)) { "Landroid/view/View;".toByteArray() }
            }
        }
        assertTrue(ReleaseArtifactContract.MAIN.hasClasses(sequenceOf(ZipEntry("Other.class"))) {
            "Landroid/view/View;".toByteArray()
        })
    }

    @Test
    fun bothLibrariesRequireNonEmptyArtifactsAndUniqueAar() {
        for (policy in ReleaseArtifactContract.entries) {
            assertEquals(listOf(".aar", ".pom", ".module", "-sources.jar"), validate(policy).requiredSuffixes)
            for (suffix in listOf(".aar", ".pom", ".module", "-sources.jar")) {
                assertThrows(IllegalStateException::class.java) { validate(policy, overrides = mapOf(suffix to null)) }
                assertThrows(IllegalStateException::class.java) { validate(policy, overrides = mapOf(suffix to byteArrayOf())) }
            }
            for (suffix in listOf("-other.aar", "-ksp.jar")) {
                assertThrows(IllegalStateException::class.java) { validate(policy, overrides = mapOf(suffix to byteArrayOf(1))) }
            }
        }
    }

    @Test
    fun channelRequiresSourcesAndRejectsModuleMetadataForBothLibraries() {
        for (policy in ReleaseArtifactContract.entries) {
            val result = validate(policy, jitpack = true, overrides = mapOf(".module" to null))
            assertEquals(listOf(".aar", ".pom", "-sources.jar"), result.requiredSuffixes)
            assertThrows(IllegalStateException::class.java) { validate(policy, jitpack = true) }
        }
    }

    @Test
    fun bothLibrariesDetectSentinelInsideCompressedNestedArchivesAndPlainFiles() {
        val content = "private-marker".toByteArray()
        val aar = zip("classes.jar", zip("nested.zip", zip("sample.class", content)))
        for (policy in ReleaseArtifactContract.entries) {
            val failure = assertThrows(IllegalStateException::class.java) {
                validate(policy, overrides = mapOf(".aar" to aar))
            }
            assertTrue(failure.message.orEmpty().endsWith(".aar:classes.jar:nested.zip:sample.class"))
            assertThrows(IllegalStateException::class.java) { validate(policy, overrides = mapOf(".module" to content)) }
        }
    }

    @Test
    fun bothLibrariesRequireDirectCoordinatesAndCompletePomMetadata() {
        for (policy in ReleaseArtifactContract.entries) {
            for (field in listOf("licenses", "developers", "email", "scm")) {
                val failure = assertThrows(IllegalStateException::class.java) {
                    validate(policy) { it.replace("<$field/>", "") }
                }
                assertEquals("发布元数据不完整", failure.message)
            }
            assertThrows(NoSuchElementException::class.java) {
                validate(policy) { it.replaceFirst("<version>1</version>", "") }
            }
            assertThrows(IllegalStateException::class.java) {
                validate(policy) { it.replaceFirst("<version>1</version>", "<version>2</version>") }
            }
            assertThrows(SAXParseException::class.java) { validate(policy) { "<!DOCTYPE project>$it" } }
        }
    }

    @Test
    fun uiRequiresExactlyOneMatchingMainDependencyEvenWithSeparateGroups() {
        val ui = ReleaseArtifactContract.UI
        assertEquals(listOf("core:dusk:1"), validate(ui).dependencies)
        for (dependency in listOf("", main + main, main.replace("core", "other"), main.replace(">1<", ">2<"))) {
            assertThrows(IllegalStateException::class.java) { validate(ui) { it.replace(main, dependency) } }
        }
    }

    @Test
    fun mainRejectsBothUiCoordinatesAndOnlyUiForbidsCameraAndMedia() {
        for (module in listOf("com.github.asasa868.DuskMVX:ui", "io.github.asasa868:Dusk-ui")) {
            assertThrows(IllegalStateException::class.java) { validate(ReleaseArtifactContract.MAIN, dependency(module)) }
        }
        for (module in listOf("androidx:camera", "androidx:media3")) {
            assertEquals(listOf("$module:1"), validate(ReleaseArtifactContract.MAIN, dependency(module)).dependencies)
            assertThrows(IllegalStateException::class.java) { validate(ReleaseArtifactContract.UI, dependency(module)) }
        }
        for (policy in ReleaseArtifactContract.entries) {
            assertThrows(IllegalStateException::class.java) { validate(policy, dependency("test:JUnit")) }
        }
    }

    private val main = dependency("core:dusk")

    private fun dependency(module: String) = "<dependency><groupId>${module.substringBefore(':')}</groupId>" +
        "<artifactId>${module.substringAfter(':')}</artifactId><version>1</version></dependency>"

    private fun validate(
        policy: ReleaseArtifactContract,
        extraDependency: String = "",
        jitpack: Boolean = false,
        overrides: Map<String, ByteArray?> = emptyMap(),
        transform: (String) -> String = { it },
    ): ReleaseArtifactContract.Candidate {
        val ui = policy == ReleaseArtifactContract.UI
        val group = if (ui) "design" else "core"
        val artifact = if (ui) "ui" else "dusk"
        val pom = "<project><groupId>$group</groupId><artifactId>$artifact</artifactId><version>1</version>" +
            "<licenses/><developers/><email/><scm/><dependencies>" +
            (if (ui) main else "") + extraDependency + "</dependencies></project>"
        val files = mapOf(
            ".aar" to zip("classes.jar", zip("Test.class", byteArrayOf(1))),
            ".pom" to transform(pom).toByteArray(), ".module" to byteArrayOf(1), "-sources.jar" to zip("Test.kt", byteArrayOf(1)),
        ) + overrides
        val root = File("repository")
        val contents = files.mapNotNull { (suffix, bytes) ->
            bytes?.let { root.resolve("$group/$artifact/1/$artifact-1$suffix") to it }
        }.toMap()
        return policy.checkCandidate(
            root, contents.mapValues { it.value.size.toLong() }, group, artifact, "1", jitpack, "private-marker",
            mainModule = if (ui) "core:dusk" else null, readBytes = contents::getValue,
        )
    }

    private fun zip(name: String, content: ByteArray): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(content)
        }
        return bytes.toByteArray()
    }
}
