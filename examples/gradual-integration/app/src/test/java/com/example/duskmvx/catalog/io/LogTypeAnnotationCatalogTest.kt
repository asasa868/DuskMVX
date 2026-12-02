package com.example.duskmvx.catalog.io

import android.util.Log
import com.lzq.dawn.util.log.LogUtils
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.shadows.ShadowLog

/**
 * @projectName DuskMVX
 * @version 公开依赖零点零三十二
 * @description 将编译期优先级注解用在真实日志封装参数，不宣称运行期校验。
 */
class LogTypeAnnotationCatalogTest : IoCatalogTestBase() {
    /** 注解标注的优先级仍交给真实日志接口，并输出确定的信息级别消息。 */
    @Test
    fun annotatedPriorityReachesActualLogOutput() {
        ShadowLog.clear()

        writeAnnotated(Log.INFO, "注解日志")

        assertTrue(ShadowLog.getLogs().any { it.type == Log.INFO && it.msg.contains("注解日志") })
    }

    private fun writeAnnotated(@LogUtils.TYPE priority: Int, content: String) {
        LogUtils.log(priority, "目录注解", content)
    }
}
