package com.example.duskmvx.catalog.final27

import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Build
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.device.DeviceUtils
import com.lzq.dawn.util.device.LanguageUtils
import com.lzq.dawn.util.device.PhoneUtils
import com.lzq.dawn.util.device.RomInfo
import com.lzq.dawn.util.device.RomUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T23:55:00+08:00
 * @version 1.0.0
 * @description ROM 厂商标记、ROM/SD 卡信息、设备根标记与模拟器标记、语言切换、文件转 Uri 与序列号的外部消费者示例。
 *
 * 前置条件：Robolectric API 28 宿主，Build.BRAND=robolectric、Build.MANUFACTURER=unknown；宿主声明
 * ${applicationId}.init.fileprovider 且 cache/shared 可共享；不访问真实网络、不申请电话权限。
 * 限制：厂商/模拟器判定只覆盖 Robolectric 宿主取值与已登记的拨号解析项，不代表真实厂商设备矩阵。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class DeviceEnvironmentRemaining27Test {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Before fun initializeBridge() = DawnBridge.init(app)

    /** Robolectric 宿主品牌不匹配任何厂商，各厂商标记均为假。 */
    @Test fun vendorFlagsAreFalseOnRobolectricHost() {
        val coolpad = RomUtils.isCoolpad
        assertFalse(coolpad)
        val gionee = RomUtils.isGionee
        assertFalse(gionee)
        val htc = RomUtils.isHtc
        assertFalse(htc)
        val leeco = RomUtils.isLeeco
        assertFalse(leeco)
        val lenovo = RomUtils.isLenovo
        assertFalse(lenovo)
        val lg = RomUtils.isLg
        assertFalse(lg)
        val meizu = RomUtils.isMeizu
        assertFalse(meizu)
        val motorola = RomUtils.isMotorola
        assertFalse(motorola)
        val nubia = RomUtils.isNubia
        assertFalse(nubia)
        val oneplus = RomUtils.isOneplus
        assertFalse(oneplus)
        val smartisan = RomUtils.isSmartisan
        assertFalse(smartisan)
        val sony = RomUtils.isSony
        assertFalse(sony)
        val zte = RomUtils.isZte
        assertFalse(zte)
    }

    /** RomInfo 的名称与版本可写可读。 */
    @Test fun romInfoPropertiesRoundTrip() {
        val info = RomInfo()
        info.name = "示例ROM"
        val name = info.name
        assertEquals("示例ROM", name)
        info.version = "1.2.3"
        val version = info.version
        assertEquals("1.2.3", version)
    }

    /** Windows JVM 上不存在 Android su 路径，根标记为假。 */
    @Test fun rootedFlagIsFalseOnJvmHost() {
        val rooted = DeviceUtils.isDeviceRooted
        assertFalse(rooted)
    }

    /** 宿主登记拨号解析项后，模拟器判定走解析分支并返回假。 */
    @Test fun emulatorFlagIsFalseWhenDialerResolves() {
        val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:123456"))
        // Intent.resolveActivity 会读取 activityInfo.applicationInfo，ResolveInfo 必须按真实解析结果构造。
        val dialerApplication = ApplicationInfo().apply { packageName = "com.android.dialer" }
        val resolveInfo = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = "com.android.dialer"
                name = "com.android.dialer.DialerActivity"
                applicationInfo = dialerApplication
            }
        }
        shadowOf(app.packageManager).addResolveInfoForIntent(dial, resolveInfo)
        val emulator = DeviceUtils.isEmulator
        assertFalse(emulator)
    }

    /** MAC 地址为空或符合标准六段十六进制格式。 */
    @Test fun macAddressIsEmptyOrWellFormed() {
        val mac = DeviceUtils.macAddress
        val pattern = Regex("([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}")
        assertTrue(mac.isEmpty() || pattern.matches(mac))
    }

    /** 应用指定语言后，应用上下文语言与输入一致。 */
    @Test fun applyLanguageUpdatesAppContextLocale() {
        val locale = Locale.US
        LanguageUtils.applyLanguage(locale)
        assertEquals(locale.language, LanguageUtils.appContextLanguage.language)
    }

    /** 带重启动开关的重载同样更新应用上下文语言。 */
    @Test fun applyLanguageWithRelaunchFlagUpdatesAppContextLocale() {
        val locale = Locale.SIMPLIFIED_CHINESE
        val relaunch = false
        LanguageUtils.applyLanguage(locale, relaunch)
        assertEquals(locale.language, LanguageUtils.appContextLanguage.language)
    }

    /** 序列号与平台读取值一致。 */
    @Test fun serialMatchesPlatformValue() {
        val serial = PhoneUtils.serial
        assertEquals(Build.getSerial(), serial)
    }
}
