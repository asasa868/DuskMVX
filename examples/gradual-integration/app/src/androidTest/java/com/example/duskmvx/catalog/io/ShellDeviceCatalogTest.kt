package com.example.duskmvx.catalog.io

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lzq.dawn.util.execution.shell.ShellUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * @projectName DuskMVX
 * @version 公开依赖零点零三十二
 * @description 在获分配的安卓设备只执行标准输出和退出码命令，不提权或写文件。
 */
@RunWith(AndroidJUnit4::class)
class ShellDeviceCatalogTest {
    /** 单命令重载保留标准输出与成功退出码。 */
    @Test
    fun singleCommandCapturesOutput() {
        val result = ShellUtils.execCmd("printf catalog", false)

        assertEquals(0, result.result)
        assertTrue(result.toString().contains("successMsg: catalog"))
    }

    /** 关闭消息收集后只保留退出状态。 */
    @Test
    fun singleCommandCanDisableCapture() {
        val result = ShellUtils.execCmd("printf catalog", false, false)

        assertEquals(0, result.result)
        assertTrue(result.toString().contains("successMsg: \n"))
    }

    /** 自有环境变量只传给当前子进程。 */
    @Test
    fun singleCommandReceivesOwnedEnvironment() {
        val result = ShellUtils.execCmd("printenv CATALOG_IO_VALUE", arrayOf("CATALOG_IO_VALUE=owned"), false, true)

        assertEquals(0, result.result)
        assertTrue(result.toString().contains("successMsg: owned"))
    }

    /** 命令数组在同一子进程内按顺序输出。 */
    @Test
    fun commandArrayPreservesOrder() {
        val result = ShellUtils.execCmd(arrayOf("printf first", "printf second"), false, true)

        assertEquals(0, result.result)
        assertTrue(result.toString().contains("successMsg: firstsecond"))
    }

    /** 数组与环境参数重载传播非零退出码。 */
    @Test
    fun commandArrayReceivesEnvironmentAndFailureCode() {
        val result = ShellUtils.execCmd(arrayOf("printenv CATALOG_IO_VALUE", "exit 7"), arrayOf("CATALOG_IO_VALUE=owned"), false, true)

        assertEquals(7, result.result)
        assertTrue(result.toString().contains("successMsg: owned"))
    }

    /** 空数组不会启动外部命令，返回明确的失败码。 */
    @Test
    fun emptyArrayIsRejected() {
        assertEquals(-1, ShellUtils.execCmd(emptyArray(), false, true).result)
    }
}
