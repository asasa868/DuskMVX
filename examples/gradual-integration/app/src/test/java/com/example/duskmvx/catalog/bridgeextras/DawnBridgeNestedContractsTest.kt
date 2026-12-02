package com.example.duskmvx.catalog.bridgeextras

import com.lzq.dawn.DawnBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * @projectName DuskMVX 渐进接入
 * @version 公开候选消费者示例，尚待本轮编译执行
 * @description 通过外部包的公开泛型接口及成功回调，验证输入、返回和异常传播。
 */
class DawnBridgeNestedContractsTest {
    /** 消费者先接收直接输入，再接收任务转交的输入；每次调用只追加一次。 */
    @Test
    fun consumerAndTaskSuccessPreserveBothFixedValuesInOrder() {
        val received = mutableListOf<String>()
        val consumer: DawnBridge.Consumer<String> = object : DawnBridge.Consumer<String> {
            override fun accept(t: String) { received += t }
        }
        val task: DawnBridge.Task<String> = object : DawnBridge.Task<String>(consumer) {
            override fun doInBackground(): String = "不应开始后台计算"
        }

        consumer.accept("直接输入")
        assertEquals(listOf("直接输入"), received)

        task.onSuccess("任务结果")

        assertEquals(listOf("直接输入", "任务结果"), received)
        assertFalse(task.isDone)
    }

    /** 公开回调支持可空泛型结果；空消费者不启动任务，也不污染另一个消费者。 */
    @Test
    fun taskSuccessAcceptsNullableResultsAndAnAbsentConsumer() {
        val received = mutableListOf<Int?>()
        val consumer = object : DawnBridge.Consumer<Int?> {
            override fun accept(t: Int?) { received += t }
        }
        val withConsumer = object : DawnBridge.Task<Int?>(consumer) {
            override fun doInBackground(): Int = 42
        }
        val withoutConsumer = object : DawnBridge.Task<Int?>(null) {
            override fun doInBackground(): Int = 42
        }

        withConsumer.onSuccess(null)
        withoutConsumer.onSuccess(null)

        assertEquals(listOf<Int?>(null), received)
        assertFalse(withConsumer.isDone)
        assertFalse(withoutConsumer.isDone)
    }

    /** 消费者抛出的固定异常应由成功转交原样传播，不应被吞掉或替换。 */
    @Test
    fun taskSuccessPropagatesTheSameConsumerFailureAfterOneDelivery() {
        val expected = IllegalStateException("固定消费者失败")
        val received = mutableListOf<Int>()
        val consumer = object : DawnBridge.Consumer<Int> {
            override fun accept(t: Int) {
                received += t
                throw expected
            }
        }
        val task = object : DawnBridge.Task<Int>(consumer) {
            override fun doInBackground(): Int = 42
        }

        val failure = runCatching { task.onSuccess(16) }.exceptionOrNull()

        assertSame(expected, failure)
        assertEquals(listOf(16), received)
        assertFalse(task.isDone)
    }

    /** 供应器经公开泛型接口返回固定序列，空参数调用不会复用前次结果。 */
    @Test
    fun supplierReturnsTheFixedSequenceThroughItsPublicInterface() {
        var sequence = 16
        val supplier: DawnBridge.Supplier<Int> = object : DawnBridge.Supplier<Int> {
            override fun get(): Int = ++sequence
        }

        val first = supplier.get()
        val second = supplier.get()

        assertEquals(17, first)
        assertEquals(18, second)
        assertEquals(18, sequence)
    }

    /** 供应器允许空结果，并原样传播实现方的固定异常。 */
    @Test
    fun supplierPreservesNullableResultsAndTheSameCallbackFailure() {
        val nullable: DawnBridge.Supplier<String?> = object : DawnBridge.Supplier<String?> {
            override fun get(): String? = null
        }
        val expected = IllegalArgumentException("固定供应器失败")
        val failing: DawnBridge.Supplier<Int> = object : DawnBridge.Supplier<Int> {
            override fun get(): Int = throw expected
        }

        assertNull(nullable.get())
        val failure = runCatching { failing.get() }.exceptionOrNull()

        assertSame(expected, failure)
    }

    /** 单参函数经公开泛型接口接收实际参数并返回固定映射值，同时覆盖空文本。 */
    @Test
    fun functionUsesTheProvidedArgumentAndReturnsFixedMappedValues() {
        val arguments = mutableListOf<String>()
        val function: DawnBridge.Func1<Int, String> = object : DawnBridge.Func1<Int, String> {
            override fun call(param: String): Int {
                arguments += param
                return param.length + 16
            }
        }

        val normal = function.call("Dawn!")
        val empty = function.call("")

        assertEquals(21, normal)
        assertEquals(16, empty)
        assertEquals(listOf("Dawn!", ""), arguments)
    }

    /** 单参函数保留空入参与空返回，并将实现方的异常原样传播。 */
    @Test
    fun functionPreservesNullableInputAndTheSameCallbackFailure() {
        val arguments = mutableListOf<Int?>()
        val nullable: DawnBridge.Func1<String?, Int?> = object : DawnBridge.Func1<String?, Int?> {
            override fun call(param: Int?): String? {
                arguments += param
                return param?.let { "值：$it" }
            }
        }
        val expected = IllegalStateException("固定单参函数失败")
        val failing: DawnBridge.Func1<Int, String> = object : DawnBridge.Func1<Int, String> {
            override fun call(param: String): Int = throw expected
        }

        assertNull(nullable.call(null))
        assertEquals("值：7", nullable.call(7))
        val failure = runCatching { failing.call("固定输入") }.exceptionOrNull()

        assertEquals(listOf(null, 7), arguments)
        assertSame(expected, failure)
    }
}
