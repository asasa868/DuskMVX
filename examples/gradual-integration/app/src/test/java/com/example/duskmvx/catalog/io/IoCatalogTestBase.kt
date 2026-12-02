package com.example.duskmvx.catalog.io

import android.app.Application
import com.lzq.dawn.DawnBridge
import java.io.File
import java.util.UUID
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/**
 * @projectName DuskMVX
 * @version 公开依赖零点零三十二
 * @description 隔离应用上下文与用例数据，输出保留为可回收的验证证据。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE, application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
abstract class IoCatalogTestBase {
    protected val app: Application
        get() = RuntimeEnvironment.getApplication()

    protected val root: File by lazy {
        File("build/reports/io-catalog/fixtures", UUID.randomUUID().toString()).apply {
            check(mkdirs()) { "创建用例专属目录失败" }
        }.absoluteFile
    }

    /** 初始化已发布库的应用上下文；不使用宿主业务初始化入口。 */
    @Before
    fun initializePublishedConsumer() {
        DawnBridge.init(app)
    }

    /** 将固定内容写入当前用例专属目录，不复用或清理用户文件。 */
    protected fun fixture(name: String, content: String): File = File(root, name).apply {
        check(!exists()) { "用例文件不应重复使用" }
        parentFile?.mkdirs()
        writeText(content)
    }
}
