package com.example.duskmvx.regression

import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.throwable.ThrowableUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 验证公开可空异常参数；不借助框架同包、内部构造或反射访问。 */
class ThrowableNullableContractRegressionTest {
    @Test
    fun nullThrowableReturnsAnEmptyTrace() {
        assertEquals("", ThrowableUtils.getFullStackTrace(null))
    }

    @Test
    fun bridgePreservesTheSameNullBoundary() {
        assertEquals("", DawnBridge.getFullStackTrace(null))
    }

    @Test
    fun nonNullCauseAndWrapperKeepTheirMessagesAndFrames() {
        val cause = IllegalArgumentException("owned-cause-73").apply {
            stackTrace = arrayOf(StackTraceElement("OwnedCause", "causeWork", "OwnedCause.kt", 73))
        }
        val wrapper = IllegalStateException("owned-wrapper-74", cause).apply {
            stackTrace = arrayOf(StackTraceElement("OwnedWrapper", "wrapperWork", "OwnedWrapper.kt", 74))
        }
        val trace = ThrowableUtils.getFullStackTrace(wrapper)
        assertTrue(trace.contains("java.lang.IllegalArgumentException: owned-cause-73"))
        assertTrue(trace.contains("java.lang.IllegalStateException: owned-wrapper-74"))
        assertTrue(trace.contains("OwnedCause.causeWork(OwnedCause.kt:73)"))
        assertTrue(trace.contains("OwnedWrapper.wrapperWork(OwnedWrapper.kt:74)"))
    }
}
