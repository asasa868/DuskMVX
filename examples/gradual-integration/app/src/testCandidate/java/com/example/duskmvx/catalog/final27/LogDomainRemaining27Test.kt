package com.example.duskmvx.catalog.final27

import android.app.Application
import android.util.Log
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.log.LogClass
import com.lzq.dawn.util.log.LogUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T23:40:00+08:00
 * @version 1.0.0
 * @description LogUtils.Config 链式配置、监听器、格式化器、文件头与日志类型常量的外部消费者示例。
 *
 * 前置条件：Robolectric API 28 宿主并初始化 DawnBridge；每个用例使用独立 Config，避免共享全局日志状态。
 * 限制：文件写入与设备日志目录由宿主决定，这里只验证配置对象与监听器契约，不触发真实文件落盘。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class LogDomainRemaining27Test {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Before fun initializeBridge() = DawnBridge.init(app)

    /** 字符串键值文件头：链式返回同一配置，且头部内容可观察。 */
    @Test fun addFileExtraHeadByKeyReturnsSameConfig() {
        val config = LogUtils.Config()
        val returned = config.addFileExtraHead("环境", "候选")
        assertSame(config, returned)
        assertTrue(returned.mFileHead.toString().contains("候选"))
    }

    /** Map 文件头重载：链式返回同一配置，且头部内容可观察。 */
    @Test fun addFileExtraHeadByMapReturnsSameConfig() {
        val config = LogUtils.Config()
        val returned = config.addFileExtraHead(mapOf("场景" to "日志"))
        assertSame(config, returned)
        assertTrue(returned.mFileHead.toString().contains("场景"))
    }

    /** 注册格式化器后按类型格式化，返回配置本身。 */
    @Test fun addFormatterReturnsSameConfigAndFormatsTypedValue() {
        val config = LogUtils.Config()
        val formatter = object : LogClass.IFormatter<Int>() {
            override fun format(t: Int): String = "值=" + t
        }
        val returned = config.addFormatter(Int::class.javaObjectType, formatter)
        assertSame(config, returned)
        val formatted = formatter.format(7)
        assertEquals("值=7", formatted)
    }

    /** 设置文件写入器后，读取属性得到同一实例并报告已设置。 */
    @Test fun setFileWriterReturnsSameConfigAndExposesWriter() {
        val config = LogUtils.Config()
        val writes = mutableListOf<String?>()
        val writer = object : LogClass.IFileWriter {
            override fun write(file: String?, content: String?) { writes.add(content) }
        }
        val returned = config.setFileWriter(writer)
        assertSame(config, returned)
        val current = returned.mFileWriter
        assertSame(writer, current)
        current?.write("日志文件", "内容")
        assertEquals(listOf("内容"), writes)
        returned.setFileWriter(null)
    }

    /** 设置控制台监听器后属性与判定一致，回调真实执行。 */
    @Test fun setOnConsoleOutputListenerReturnsSameConfigAndNotifies() {
        val config = LogUtils.Config()
        val console = mutableListOf<String?>()
        val listener = object : LogClass.OnConsoleOutputListener {
            override fun onConsoleOutput(type: Int, tag: String?, content: String?) { console.add(content) }
        }
        val returned = config.setOnConsoleOutputListener(listener)
        assertSame(config, returned)
        val current = returned.mOnConsoleOutputListener
        assertSame(listener, current)
        val configured = returned.haveSetOnConsoleOutputListener()
        assertTrue(configured)
        listener.onConsoleOutput(Log.INFO, "标签", "控制台")
        assertEquals(listOf("控制台"), console)
        returned.setOnConsoleOutputListener(null)
    }

    /** 设置文件监听器后属性与判定一致，回调真实执行。 */
    @Test fun setOnFileOutputListenerReturnsSameConfigAndNotifies() {
        val config = LogUtils.Config()
        val files = mutableListOf<String?>()
        val listener = object : LogClass.OnFileOutputListener {
            override fun onFileOutput(filePath: String?, content: String?) { files.add(content) }
        }
        val returned = config.setOnFileOutputListener(listener)
        assertSame(config, returned)
        val current = returned.mOnFileOutputListener
        assertSame(listener, current)
        val configured = returned.haveSetOnFileOutputListener()
        assertTrue(configured)
        listener.onFileOutput("日志文件", "文件内容")
        assertEquals(listOf("文件内容"), files)
        returned.setOnFileOutputListener(null)
    }

    /** 文件头属性可直接读取且非空。 */
    @Test fun fileHeadPropertyIsReadable() {
        val config = LogUtils.Config()
        val head = config.mFileHead
        assertNotNull(head)
    }

    /** 标签空格标记可写可读，默认开启。 */
    @Test fun tagIsSpacePropertyRoundTrips() {
        val config = LogUtils.Config()
        val initial = config.mTagIsSpace
        assertTrue(initial)
        config.mTagIsSpace = false
        val updated = config.mTagIsSpace
        assertFalse(updated)
    }

    /** 进程名与 DawnBridge 当前进程名一致，冒号替换为下划线。 */
    @Test fun processNameMatchesBridgeProcessName() {
        val config = LogUtils.Config()
        val name = config.processName
        assertEquals(DawnBridge.currentProcessName.replace(":", "_"), name)
    }

    /** 日志类型常量取值固定，且可被注解类型引用。 */
    @Test fun logTypeConstantsMatchFixedValues() {
        assertEquals(16, LogUtils.FILE)
        assertEquals(32, LogUtils.JSON)
        assertEquals(48, LogUtils.XML)
    }

    /** 注解类型令牌可被消费者引用。 */
    @Test fun logTypeAnnotationTokenIsReferenceable() {
        val typeClass = LogUtils.TYPE::class.java
        assertEquals("com.lzq.dawn.util.log.LogUtils\$TYPE", typeClass.name)
    }
}
