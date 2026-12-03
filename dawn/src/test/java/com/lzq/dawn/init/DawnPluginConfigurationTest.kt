package com.lzq.dawn.init

import com.lzq.dawn.*
import org.junit.Assert.*
import org.junit.Test

/** 配置阶段仅收集、校验和冻结，不调用任何 Android 运行时。 */
class DawnPluginConfigurationTest {
    @Test fun defaultContainsOnlyMandatoryCore() {
        val config = DawnConfiguration.Builder().build()
        assertEquals(CoreConfiguration(false), config.core)
        assertNull(config.logging); assertEquals(setOf(DawnPluginKey.CORE), config.pluginKeys)
    }
    @Test fun emptyLoggingBlockInstallsDisabledLogging() {
        val builder = DawnConfiguration.Builder()
        builder.install(Logging) {}
        val config = builder.build()
        assertEquals(LoggingConfiguration(false), config.logging)
        assertEquals(setOf(DawnPluginKey.CORE, DawnPluginKey.LOGGING), config.pluginKeys)
        assertNotEquals(DawnConfiguration.Builder().build(), config)
    }
    @Test fun debugAndLoggingDoNotInferEachOther() {
        assertFalse(cfg(true, false).logging!!.enabled)
        assertFalse(cfg(false, true).core.debug)
    }
    @Test fun separatelyAllocatedLambdasWithSameValuesFreezeEqual() {
        val first = DawnConfiguration.Builder().apply { install(Core) { debug = true }; install(Logging) { enabled = false } }.build()
        val second = DawnConfiguration.Builder().apply { install(Core) { debug = true }; install(Logging) { enabled = false } }.build()
        assertEquals(first, second); assertEquals(first.hashCode(), second.hashCode())
    }
    @Test fun declarationOrderDoesNotChangeFixedPluginOrderOrEquality() {
        val reverse = DawnConfiguration.Builder().apply { install(Logging) { enabled = true }; install(Core) { debug = true } }.build()
        assertEquals(cfg(true, true), reverse)
        assertEquals(listOf(DawnPluginKey.CORE, DawnPluginKey.LOGGING), reverse.pluginKeys.toList())
    }
    @Test fun implicitAndExplicitDefaultCoreAreEquivalent() {
        assertEquals(DawnConfiguration.Builder().build(), coreOnly())
    }
    @Test fun duplicateCoreIsRejectedBeforeSecondConfigurationLambda() {
        val builder = DawnConfiguration.Builder(); builder.install(Core) { debug = true }
        var ran = false
        assertThrows(IllegalArgumentException::class.java) { builder.install(Core) { ran = true } }
        assertFalse(ran); assertThrows(IllegalArgumentException::class.java) { builder.build() }
    }
    @Test fun duplicateLoggingIsRejectedEvenWithSameValue() {
        val builder = DawnConfiguration.Builder().install(Logging) { enabled = false }
        assertThrows(IllegalArgumentException::class.java) { builder.install(Logging) { enabled = false } }
        assertThrows(IllegalArgumentException::class.java) { builder.build() }
    }
    @Test fun duplicateLoggingIsRejectedBeforeSecondLambda() {
        val builder = DawnConfiguration.Builder(); builder.install(Logging) { enabled = true }
        var ran = false
        assertThrows(IllegalArgumentException::class.java) { builder.install(Logging) { ran = true } }
        assertFalse(ran)
    }
    @Test fun aThrownConfigurationBlockInvalidatesTheBuilder() {
        val builder = DawnConfiguration.Builder()
        assertThrows(IllegalStateException::class.java) { builder.install(Logging) { error("test configuration failure") } }
        assertThrows(IllegalArgumentException::class.java) { builder.build() }
    }
    @Test fun builtConfigurationDoesNotTrackLaterBuilderMutations() {
        val builder = DawnConfiguration.Builder(); val first = builder.build()
        builder.install(Logging) { enabled = true }; val second = builder.build()
        assertNull(first.logging); assertEquals(setOf(DawnPluginKey.CORE), first.pluginKeys)
        assertEquals(LoggingConfiguration(true), second.logging)
    }
    @Test fun configurationDoesNotRetainMutablePluginBuilders() {
        var captured: LoggingConfiguration.Builder? = null
        val config = DawnConfiguration.Builder().apply { install(Logging) { captured = this; enabled = false } }.build()
        captured!!.enabled = true
        assertEquals(LoggingConfiguration(false), config.logging)
    }
    @Test fun pluginKeysCannotBeMutatedThroughACast() {
        val config = cfg()
        assertThrows(UnsupportedOperationException::class.java) { (config.pluginKeys as MutableSet<DawnPluginKey>).clear() }
        assertEquals(setOf(DawnPluginKey.CORE, DawnPluginKey.LOGGING), config.pluginKeys)
    }
}
