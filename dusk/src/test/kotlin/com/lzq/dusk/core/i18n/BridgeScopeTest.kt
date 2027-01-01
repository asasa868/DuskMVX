/**
 * @projectName com.lzq.dusk.core.i18n
 * @author Lzq
 * @date Created by Lzq on 2026/12/31 21:18
 * @version 2.12.0
 * @description 验证编译后的资源桥接仅供同库组使用，宿主解析入口保持开放。
 */
package com.lzq.dusk.core.i18n

import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.util.spi.ToolProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeScopeTest {
    @Test
    fun onlyResourceBridgeIsRestrictedToLibraryGroup() {
        // 库组注解只保留到字节码，运行时反射无法读取。
        val type = DuskErrorText::class.java
        val output = StringWriter()
        val writer = PrintWriter(output)
        val javap = ToolProvider.findFirst("javap").orElseThrow()
        val source = checkNotNull(checkNotNull(type.protectionDomain).codeSource)
        val classpath = File(source.location.toURI()).path
        assertEquals(0, javap.run(writer, writer, "-v", "-classpath", classpath, type.name))
        val methods = output.toString().lineSequence().dropWhile { it != "{" }.joinToString("\n").split(Regex("\n  (?:public|private|protected) "))
        val bridge = methods.single { it.lineSequence().first().contains(" localizedApplicationContext()") }
        val resolver = methods.single { it.lineSequence().first().contains(" resolve(") }
        assertTrue("桥接必须声明库组边界", bridge.contains("androidx.annotation.RestrictTo("))
        assertTrue("桥接仅允许同库组", bridge.contains(".LIBRARY_GROUP]"))
        assertFalse(resolver.contains("androidx.annotation.RestrictTo("))
    }
}
