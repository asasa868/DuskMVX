package com.example.duskmvx.plugins

import com.lzq.dawn.*
import org.junit.Assert.*
import org.junit.Test

/** 三个变体均执行这些值契约测试，设备行为由实际安装后的示例另行校验。 */
class ExampleConfigurationTest {
    @Test fun selectedPluginMembershipMatchesTheBuildVariant() {
        val configuration = exampleConfiguration()
        assertEquals(BuildConfig.FRAMEWORK_DEBUG, configuration.core.debug)
        assertEquals(BuildConfig.LOGGING_MODE != 0, DawnPluginKey.LOGGING in configuration.pluginKeys)
        assertEquals(if (BuildConfig.LOGGING_MODE == 0) null else BuildConfig.LOGGING_MODE == 2, configuration.logging?.enabled)
    }

    @Test fun rebuildingEquivalentValuesIsIndependentOfBuilderIdentity() {
        assertEquals(exampleConfiguration(), exampleConfiguration())
    }

    @Test fun missingLoggingIsNotTheSameAsDisabledLogging() {
        val core = DawnConfiguration.Builder().build()
        val disabled = DawnConfiguration.Builder().apply { install(Logging) }.build()
        assertNotEquals(core, disabled)
        assertNull(core.logging)
        assertEquals(false, disabled.logging!!.enabled)
    }
}
