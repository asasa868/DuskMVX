package com.example.duskmvx.catalog.bridgeextras

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Build
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.components.acivity.ActivityLifecycleImpl
import com.lzq.dawn.util.device.RomUtils
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild

/**
 * @projectName DuskMVX 渐进接入
 * @version 公开候选消费者示例，尚待本轮编译执行
 * @description 以完整固定文本验证日志头部的名称、分区、顺序、填充及两个追加重载。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE, application = Application::class)
class DawnBridgeFileHeadContractsTest {
    /** 初始追加分区为空，前置分区不应混入追加分区的公开结果。 */
    @Test
    fun newHeaderHasAnEmptyAppendSectionEvenAfterAddingAFirstEntry() {
        val head = DawnBridge.FileHead("BRIDGE16")

        assertEquals("", head.appended)
        head.addFirst("First", "只属于前置分区")

        assertEquals("", head.appended)
    }

    /** 字符串重载保留首次插入次序，覆盖同键值；空键或空值均不新增条目。 */
    @Test
    fun stringAppendKeepsOrderAndReplacesOnlyTheExistingValue() {
        val head = DawnBridge.FileHead("BRIDGE16")
        head.append("A", "one")
        head.append("B", "two")

        head.append("A", "updated")

        assertEquals("A                  : updated\nB                  : two\n", head.appended)
        head.append("", "不应保留")
        head.append("忽略空值", "")
        assertEquals("A                  : updated\nB                  : two\n", head.appended)
    }

    /** 映射重载保留显式插入次序，空映射及空引用不修改既有追加文本。 */
    @Test
    fun mapAppendPreservesBothEntriesAndIgnoresEmptyMapOrNull() {
        val head = DawnBridge.FileHead("BRIDGE16")
        val values = linkedMapOf("First" to "one", "Second" to "two")

        head.append(values)

        assertEquals("First              : one\nSecond             : two\n", head.appended)
        head.append(emptyMap())
        head.append(null)
        assertEquals("First              : one\nSecond             : two\n", head.appended)
    }

    /** 达到列宽及超过列宽的键不应继续补空格，也不应被截断。 */
    @Test
    fun keysAtAndBeyondTheColumnWidthKeepTheirCompleteText() {
        val head = DawnBridge.FileHead("BRIDGE16")

        head.append("Device Manufacturer", "vendor")
        head.append("12345678901234567890", "long")

        assertEquals("Device Manufacturer: vendor\n12345678901234567890: long\n", head.appended)
    }

    /** 名称、前置项、受控系统字段与追加项必须组成完整固定报告，最终恢复公开夹具状态。 */
    @Test
    fun fullReportPreservesTheFixedNameFirstSectionAndAppendSection() {
        val previouslyInitialized = runCatching { DawnBridge.app }.getOrNull()
        val app: Application = previouslyInitialized ?: RuntimeEnvironment.getApplication()
        val packages = shadowOf(app.packageManager)
        val originalPackage = app.packageManager.getPackageInfo(app.packageName, 0)
        val manufacturer = Build.MANUFACTURER
        val model = Build.MODEL
        val release = Build.VERSION.RELEASE
        val rom = requireNotNull(RomUtils.romInfo)
        val romName = rom.name
        val romVersion = rom.version
        val controlled = PackageInfo().apply {
            packageName = app.packageName
            applicationInfo = ApplicationInfo(app.applicationInfo)
            versionName = "bridge16"
            versionCode = 16
        }
        try {
            if (previouslyInitialized == null) DawnBridge.init(app, false)
            packages.installPackage(controlled)
            ShadowBuild.setManufacturer("BridgeVendor")
            ShadowBuild.setModel("BridgeModel16")
            ShadowBuild.setVersionRelease("bridge-release-16")
            rom.name = "bridge-rom"
            rom.version = "r16"
            val head = DawnBridge.FileHead("BRIDGE16")
            head.addFirst("Order", "first")
            head.addFirst("", "不应保留")
            head.addFirst("忽略空值", "")
            head.append("Payload", "body")
            val expected = listOf(
                "************* BRIDGE16 Head ****************",
                "Order              : first",
                "Rom Info           : RomInfo{name=bridge-rom, version=r16}",
                "Device Manufacturer: BridgeVendor",
                "Device Model       : BridgeModel16",
                "Android Version    : bridge-release-16",
                "Android SDK        : 28",
                "App VersionName    : bridge16",
                "App VersionCode    : 16",
                "Payload            : body",
                "************* BRIDGE16 Head ****************"
            ).joinToString("\n", postfix = "\n\n")

            val actual = head.toString()

            assertEquals(expected, actual)
        } finally {
            rom.name = romName
            rom.version = romVersion
            ShadowBuild.setManufacturer(manufacturer)
            ShadowBuild.setModel(model)
            ShadowBuild.setVersionRelease(release)
            packages.installPackage(originalPackage)
            if (previouslyInitialized == null) ActivityLifecycleImpl.INSTANCE.unInit(app)
        }
    }
}
