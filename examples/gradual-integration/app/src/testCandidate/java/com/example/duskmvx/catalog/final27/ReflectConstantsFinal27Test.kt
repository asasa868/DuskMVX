package com.example.duskmvx.catalog.final27

import com.lzq.dawn.DawnConstants
import com.lzq.dawn.util.reflect.ReflectException
import com.lzq.dawn.util.reflect.ReflectUtils
import com.lzq.dawn.util.regex.RegexConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** 反射示例目标：私有可写字段 label 与无参方法 describe。 */
class ReflectFinal27Target {
    var label: String = "initial"

    fun describe(): String = "label=$label"
}

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T16:41:30+08:00
 * @version 1.0.0
 * @description ReflectUtils 字段写入/方法调用/伴生工厂、ReflectException 构造器与常量对象的外部消费者示例。
 *
 * 前置条件：纯 JVM；反射目标为本文件内的普通类，字段为非 final 私有字段。
 * 失败边界：ReflectUtils 把底层反射异常包装为 ReflectException（见各构造器示例）。
 */
class ReflectConstantsFinal27Test {
    /** 写入私有字段后返回同一包装，目标对象字段随之改变。 */
    @Test fun fieldWriteUpdatesTarget() {
        val target = ReflectFinal27Target()
        val actual = ReflectUtils.reflect(target).field("label", "patched")
        assertEquals("patched", actual.get(ReflectFinal27Target::class.java)!!.label)
        assertEquals("patched", target.label)
    }

    /** 按名称调用无参方法，结果被重新包装。 */
    @Test fun methodInvokesNoArgumentMethod() {
        val target = ReflectFinal27Target()
        val actual = ReflectUtils.reflect(target).method("describe")
        assertEquals("label=initial", actual.get(String::class.java))
    }

    /** 包装的 hashCode 等于被包装对象的 hashCode（"abc" 为 96354）。 */
    @Test fun hashCodeDelegatesToWrappedObject() {
        val actual = ReflectUtils.reflect("abc" as Any).hashCode()
        assertEquals(96354, actual)
    }

    /** 包装的 toString 等于被包装对象的文本。 */
    @Test fun toStringDelegatesToWrappedObject() {
        val actual = ReflectUtils.reflect("abc" as Any).toString()
        assertEquals("abc", actual)
    }

    /** Class 工厂：包装类型后可创建新实例。 */
    @Test fun reflectClassCreatesInstances() {
        val actual = ReflectUtils.reflect(ReflectFinal27Target::class.java)
        assertEquals("initial", actual.newInstance().get(ReflectFinal27Target::class.java)!!.label)
    }

    /** 对象工厂：包装已有对象，get 返回同一实例。 */
    @Test fun reflectObjectWrapsSameInstance() {
        val target = ReflectFinal27Target()
        val actual = ReflectUtils.reflect(target)
        assertSame(target, actual.get(ReflectFinal27Target::class.java))
    }

    /** 类名工厂：按全限定名加载并创建实例。 */
    @Test fun reflectClassNameLoadsType() {
        val actual = ReflectUtils.reflect("java.lang.StringBuilder")
        assertEquals("", actual.newInstance().get(StringBuilder::class.java).toString())
    }

    /** 伴生对象入口与类名直接调用等价。 */
    @Test fun companionObjectIsFactoryEntry() {
        val companion = ReflectUtils.Companion
        assertEquals("abc", companion.reflect("abc" as Any).get(String::class.java))
    }

    /** 仅消息构造器保留消息、无原因。 */
    @Test fun reflectExceptionWithMessage() {
        val actual = ReflectException("boom")
        assertEquals("boom", actual.message)
    }

    /** 消息 + 原因构造器同时保留两者。 */
    @Test fun reflectExceptionWithMessageAndCause() {
        val cause = IllegalStateException("root")
        val actual = ReflectException("boom", cause)
        assertSame(cause, actual.cause)
        assertEquals("boom", actual.message)
    }

    /** 仅原因构造器保留原因，消息取原因的 toString。 */
    @Test fun reflectExceptionWithCause() {
        val cause = IllegalStateException("root")
        val actual = ReflectException(cause)
        assertSame(cause, actual.cause)
        assertEquals("java.lang.IllegalStateException: root", actual.message)
    }

    /** 正则常量对象：简易手机号规则匹配 11 位 1 开头号码。 */
    @Test fun regexConstantsObjectMatchesMobile() {
        val regex = RegexConstants
        assertTrue(Regex(regex.REGEX_MOBILE_SIMPLE).matches("13800138000"))
    }

    /** DawnConstants 是可实例化的常量命名空间，每次构造得到新实例。 */
    @Test fun dawnConstantsConstructsIndependentInstances() {
        val constants = DawnConstants()
        assertNotSame(DawnConstants(), constants)
    }
}
