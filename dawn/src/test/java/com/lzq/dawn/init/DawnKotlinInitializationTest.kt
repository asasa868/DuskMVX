package com.lzq.dawn.init

import android.app.Application
import com.lzq.dawn.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Kotlin 单一门面的配置块、冻结配置复用与只读结果。 */
@RunWith(FreshInitializationTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE, application = Application::class)
class DawnKotlinInitializationTest {
    private val host: Application get() = RuntimeEnvironment.getApplication()

    @Test fun defaultDslCommitsOnlyCoreAndRemainsIdempotent() {
        assertEquals(DawnInitializationResult.APPLIED, DuskMVX.initialize(host))
        assertEquals(DawnInitializationResult.ALREADY_APPLIED, DuskMVX.initialize(host) {})
        val snapshot = DuskMVX.snapshot()
        assertEquals(setOf(DawnPluginKey.CORE), snapshot.committedConfiguration!!.pluginKeys)
        assertNull(snapshot.currentLogEnabled)
    }

    @Test fun frozenConfigurationCanBeReusedWithoutComparingBlocks() {
        val first = cfg(true, false)
        assertEquals(DawnInitializationResult.APPLIED, DuskMVX.initialize(host, first))
        assertEquals(DawnInitializationResult.ALREADY_APPLIED, DuskMVX.initialize(host) {
            install(Core) { debug = true }
            install(Logging) { enabled = false }
        })
        assertEquals(first, DuskMVX.snapshot().committedConfiguration)
    }

    @Test fun absentAndDisabledLoggingConflictWithoutChangingOriginalConfiguration() {
        DuskMVX.initialize(host)
        assertEquals(DawnInitializationResult.CONFIGURATION_CONFLICT, DuskMVX.initialize(host) { install(Logging) })
        assertNull(DuskMVX.snapshot().committedConfiguration!!.logging)
        assertNull(DuskMVX.snapshot().currentLogEnabled)
    }

    @Test fun caughtDuplicateStillRejectsWholeConfigurationBeforeAnyEffects() {
        val before = DuskMVX.snapshot()
        assertThrows(IllegalArgumentException::class.java) {
            DuskMVX.initialize(host) {
                install(Logging)
                assertThrows(IllegalArgumentException::class.java) { install(Logging) }
            }
        }
        assertEquals(before, DuskMVX.snapshot())
    }

    @Test fun failedOuterConfigurationBlockDoesNotBindOrPrepareLogging() {
        val before = DuskMVX.snapshot()
        assertThrows(IllegalStateException::class.java) {
            DuskMVX.initialize(host) { install(Logging) { enabled = true }; error("配置失败") }
        }
        assertEquals(before, DuskMVX.snapshot())
    }
}
