/**
 * @projectName com.lzq.dusk.core.system
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 17:35
 * @version 2.12.0
 * @description: 进程识别来源优先级、回退与安全命名测试
 */
package com.lzq.dusk.core.system

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskProcessDetectorTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun hostProviderTakesPrecedenceOverPlatformSources() {
        var platformCalled = false
        val processName = "${application.packageName}:host"

        val result = DuskProcessDetector.resolve(
            context = application,
            processNameProvider = { processName },
            applicationProcessName = {
                platformCalled = true
                "${application.packageName}:platform"
            },
            runningAppProcessName = { error("不应读取系统进程列表") },
            cmdlineProcessName = { error("不应读取 cmdline") },
        )

        assertEquals(processName, result.processName)
        assertEquals(DuskProcessNameSource.HOST_PROVIDER, result.source)
        assertFalse(result.isMainProcess)
        assertFalse(platformCalled)
    }

    @Test
    fun applicationProcessNameWinsWhenAvailable() {
        var runningCalled = false
        val processName = "${application.packageName}:remote"

        val result = DuskProcessDetector.resolve(
            context = application,
            processNameProvider = null,
            applicationProcessName = { processName },
            runningAppProcessName = {
                runningCalled = true
                "${application.packageName}:other"
            },
            cmdlineProcessName = { error("不应读取 cmdline") },
        )

        assertEquals(processName, result.processName)
        assertEquals(DuskProcessNameSource.APPLICATION_API_28, result.source)
        assertFalse(result.isMainProcess)
        assertFalse(runningCalled)
    }

    @Test
    fun runningAppProcessesIsUsedWhenApplicationApiIsUnavailable() {
        var cmdlineCalled = false
        val processName = "${application.packageName}:push"

        val result = DuskProcessDetector.resolve(
            context = application,
            processNameProvider = null,
            applicationProcessName = { null },
            runningAppProcessName = { processName },
            cmdlineProcessName = {
                cmdlineCalled = true
                null
            },
        )

        assertEquals(processName, result.processName)
        assertEquals(DuskProcessNameSource.RUNNING_APP_PROCESSES, result.source)
        assertFalse(result.isMainProcess)
        assertFalse(cmdlineCalled)
    }

    @Test
    fun ownCmdlineIsUsedAfterEarlierSourcesFail() {
        val processName = "${application.packageName}:worker"

        val result = DuskProcessDetector.resolve(
            context = application,
            processNameProvider = null,
            applicationProcessName = { null },
            runningAppProcessName = { null },
            cmdlineProcessName = { processName },
        )

        assertEquals(processName, result.processName)
        assertEquals(DuskProcessNameSource.PROC_CMDLINE, result.source)
        assertFalse(result.isMainProcess)
    }

    @Test
    fun foreignCmdlineFallsBackToMainProcess() {
        val result = DuskProcessDetector.resolve(
            context = application,
            processNameProvider = null,
            applicationProcessName = { null },
            runningAppProcessName = { null },
            cmdlineProcessName = { "/opt/java/bin/java" },
        )

        assertEquals(application.packageName, result.processName)
        assertEquals(DuskProcessNameSource.FALLBACK_MAIN, result.source)
        assertTrue(result.isMainProcess)
        assertEquals(null, result.isolationKey)
    }

    @Test
    fun sourceFailuresAndBlankNamesFallBackToMainProcess() {
        val result = DuskProcessDetector.resolve(
            context = application,
            processNameProvider = null,
            applicationProcessName = { error("平台接口失败") },
            runningAppProcessName = { "   " },
            cmdlineProcessName = { error("cmdline 读取失败") },
        )

        assertEquals(application.packageName, result.processName)
        assertEquals(DuskProcessNameSource.FALLBACK_MAIN, result.source)
        assertTrue(result.isMainProcess)
    }

    @Test
    fun mainProcessComparisonAcceptsPackageAndConfiguredMainName() {
        val packageName = application.packageName

        assertTrue(DuskProcessDetector.isMainProcessName(packageName, "custom.main", packageName))
        assertTrue(DuskProcessDetector.isMainProcessName(packageName, "custom.main", "custom.main"))
        assertFalse(DuskProcessDetector.isMainProcessName(packageName, "custom.main", "$packageName:remote"))
    }

    @Test
    fun sanitizeProcessNamePreventsTraversalAndPreservesUniqueness() {
        val samples = listOf(
            "../:/../../escape",
            "${application.packageName}:remote",
            "${application.packageName}/remote",
            "a".repeat(500),
        )

        samples.forEach { sample ->
            val sanitized = DuskProcessDetector.sanitizeProcessName(sample)
            assertTrue("只能保留安全字符：$sanitized", sanitized.matches(Regex("[a-z0-9_-]+")))
            assertTrue("长度必须受控：${sanitized.length}", sanitized.length <= 65)
            assertFalse(sanitized.contains(".."))
            assertFalse(sanitized.contains("/"))
            assertFalse(sanitized.contains("\\"))
        }

        assertNotEquals(
            DuskProcessDetector.sanitizeProcessName("${application.packageName}:remote"),
            DuskProcessDetector.sanitizeProcessName("${application.packageName}/remote"),
        )
        assertNotEquals(
            DuskProcessDetector.sanitizeProcessName("a".repeat(500) + "x"),
            DuskProcessDetector.sanitizeProcessName("a".repeat(500) + "y"),
        )
    }

    @Test
    fun sanitizedDirectoryNameIsSafeAndStable() {
        val processName = "${application.packageName}:/../超长进程"

        val first = DuskProcessDetector.sanitizedProcessDirectoryName(processName)
        val second = DuskProcessDetector.sanitizedProcessDirectoryName(processName)

        assertEquals(first, second)
        assertTrue(first.startsWith("process-"))
        assertTrue(first.matches(Regex("process-[a-z0-9_-]+")))
        assertTrue(first.length <= 73)
    }
}
