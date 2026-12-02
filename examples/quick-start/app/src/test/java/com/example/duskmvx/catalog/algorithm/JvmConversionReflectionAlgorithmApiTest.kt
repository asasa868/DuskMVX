package com.example.duskmvx.catalog.algorithm

import com.lzq.dawn.util.convert.ConvertUtils
import com.lzq.dawn.util.reflect.ReflectUtils
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.io.Serializable

/** 用固定对象和字段值验证 JVM 序列化与反射重载。 */
class JvmConversionReflectionAlgorithmApiTest {
    @Test
    fun serializableConversionsRoundTripFixedValues() {
        val value = SerializableValue("Dusk", 27)
        val serialized = ConvertUtils.serializable2Bytes(value)
        assertNotNull(serialized)
        assertEquals(value, ConvertUtils.bytes2Object(serialized))
        assertNull(ConvertUtils.serializable2Bytes(null))
        assertNull(ConvertUtils.bytes2Object(null))
    }

    @Test
    fun reflectionCanResolveClassNamesAndInvokeTypedConstructorsAndMethods() {
        val expectedClass = ConstructorTarget::class.java
        val byName = ReflectUtils.reflect(expectedClass.name)
        val byNameAndLoader = ReflectUtils.reflect(expectedClass.name, expectedClass.classLoader)

        assertSame(expectedClass, byName.get(Class::class.java))
        assertSame(expectedClass, byNameAndLoader.get(Class::class.java))

        val instance = byName.newInstance("Dusk", "7").get(expectedClass)!!
        assertEquals("item:Dusk:7", ReflectUtils.reflect(instance).method("describe", "item").get(String::class.java))
    }

    @Test
    fun mapBackedProxyReadsAndWritesBeanProperties() {
        val values = mutableMapOf<String, Any?>("title" to "Quick start", "active" to true)
        val settings = ReflectUtils.reflectMap(values).proxy(SettingsView::class.java)

        assertEquals("Quick start", settings.title)
        assertEquals(true, settings.isActive)
        settings.title = "Updated"
        settings.isActive = false

        assertEquals(mapOf("title" to "Updated", "active" to false), values)
    }

    data class SerializableValue(val name: String, val count: Int) : Serializable {
        private companion object {
            private const val serialVersionUID: Long = 1L
        }
    }

    class ConstructorTarget(private val label: String, private val count: String) {
        fun describe(prefix: String): String = "$prefix:$label:$count"
    }

    interface SettingsView {
        var title: String
        var isActive: Boolean
    }
}
