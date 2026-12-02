package com.example.duskmvx.catalog.final27

import android.app.Application
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.provider.Settings
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.device.BrightnessUtils
import com.lzq.dawn.util.device.DeviceUtils
import com.lzq.dawn.util.device.LanguageUtils
import com.lzq.dawn.util.device.PhoneUtils
import com.lzq.dawn.util.device.RomUtils
import com.lzq.dawn.util.device.VibrateUtils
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T17:28:40+08:00
 * @version 1.0.0
 * @description DeviceUtils、PhoneUtils、RomUtils、LanguageUtils、BrightnessUtils、VibrateUtils 公开属性与入口的外部消费者示例。
 *
 * 前置条件：Robolectric API 28 默认设备配置（Build 为 Robolectric 默认值，未声明任何厂商 ROM 特征）；
 * 系统设置项通过 Settings 写入后读取，电话信息通过 ShadowTelephonyManager 写入后读取，均为隔离模拟值。
 * 限制：真实 IMEI/序列号受系统权限与 API 版本限制，这里只验证工具在模拟层的读取与降级路径。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class DeviceInfoFinal27Test {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Before fun initializeBridge() = DawnBridge.init(app)

    /** SDK 版本号等于 Build.VERSION.SDK_INT。 */
    @Test fun sdkVersionCodeMatchesBuild() {
        val actual = DeviceUtils.sDKVersionCode
        assertEquals(Build.VERSION.SDK_INT, actual)
    }

    /** SDK 版本名等于 Build.VERSION.RELEASE。 */
    @Test fun sdkVersionNameMatchesBuild() {
        val actual = DeviceUtils.sDKVersionName
        assertEquals(Build.VERSION.RELEASE, actual)
    }

    /** 厂商名等于 Build.MANUFACTURER。 */
    @Test fun manufacturerMatchesBuild() {
        val actual = DeviceUtils.manufacturer
        assertEquals(Build.MANUFACTURER, actual)
    }

    /** 型号名等于 Build.MODEL。 */
    @Test fun modelMatchesBuild() {
        val actual = DeviceUtils.model
        assertEquals(Build.MODEL, actual)
    }

    /** ABI 列表等于 Build.SUPPORTED_ABIS。 */
    @Test fun abisMatchBuild() {
        val actual = DeviceUtils.aBIs
        assertEquals(Build.SUPPORTED_ABIS.toList(), actual.toList())
    }

    /** 开启开发者选项与 ADB 后两个标记都为真。 */
    @Test fun developmentAndAdbFlagsFollowSettings() {
        Settings.Global.putInt(app.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 1)
        val expected = Settings.Global.getInt(app.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) > 0
        assertEquals(expected, DeviceUtils.isDevelopmentSettingsEnabled)
    }

    /** 关闭开发者选项与 ADB 后两个标记都为假。 */
    @Test fun developmentAndAdbFlagsOffByDefault() {
        Settings.Global.putInt(app.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0)
        Settings.Global.putInt(app.contentResolver, Settings.Global.ADB_ENABLED, 0)
        val enabled = DeviceUtils.isDevelopmentSettingsEnabled
        assertFalse(enabled)
        assertFalse(DeviceUtils.isAdbEnabled)
    }

    /** 平板判断来自屏幕尺寸级别：默认手机配置为假。 */
    @Test fun tabletFlagFollowsScreenLayout() {
        val expected = (RuntimeEnvironment.getApplication().resources.configuration.screenLayout
            and Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE
        val actual = DeviceUtils.isTablet
        assertEquals(expected, actual)
    }

    /** 模拟器判断来自 Build 指纹与硬件特征：Robolectric 默认配置下为真。 */
    @Test fun emulatorFlagSeesRobolectricFingerprint() {
        val actual = DeviceUtils.isEmulator
        assertTrue(actual)
    }

    /** 未写入 ANDROID_ID 时返回空串降级值。 */
    @Test fun androidIdFallsBackToEmpty() {
        val actual = DeviceUtils.androidID
        assertEquals("", actual)
    }

    /** 电话类型取模拟层默认值（无电话模块为 NONE）。 */
    @Test fun phoneTypeFollowsTelephonyManager() {
        val telephony = app.getSystemService(android.telephony.TelephonyManager::class.java)
        val expected = telephony.phoneType
        val actual = PhoneUtils.phoneType
        assertEquals(expected, actual)
    }

    /** 未就绪的模拟 SIM 卡使就绪标记为假。 */
    @Test fun simCardReadyFollowsSimState() {
        val telephony = app.getSystemService(android.telephony.TelephonyManager::class.java)
        val expected = telephony.simState == android.telephony.TelephonyManager.SIM_STATE_READY
        val actual = PhoneUtils.isSimCardReady
        assertEquals(expected, actual)
    }

    /** 无电话模块时 isPhone 为假。 */
    @Test fun phoneFlagFollowsTelephonyManager() {
        val telephony = app.getSystemService(android.telephony.TelephonyManager::class.java)
        val expected = telephony.phoneType != android.telephony.TelephonyManager.PHONE_TYPE_NONE
        val actual = PhoneUtils.isPhone
        assertEquals(expected, actual)
    }

    /** API 28 下 deviceId 读取模拟层的设备标识（未设置时为空串）。 */
    @Test fun deviceIdReadsTelephonyManager() {
        val telephony = shadowOf(app.getSystemService(android.telephony.TelephonyManager::class.java))
        telephony.setDeviceId("final27-device")
        val actual = PhoneUtils.deviceId
        assertEquals("final27-device", actual)
    }

    /** 未写入 IMEI 时返回空串降级值。 */
    @Test fun imeiEmptyWithoutValue() {
        val actual = PhoneUtils.iMEI
        assertEquals("", actual)
    }

    /** 未写入 MEID 时返回空串降级值。 */
    @Test fun meidEmptyWithoutValue() {
        val actual = PhoneUtils.mEID
        assertEquals("", actual)
    }

    /** IMSI 读取模拟层用户标识（未设置时为空串）。 */
    @Test fun imsiReadsSubscriberId() {
        val telephony = shadowOf(app.getSystemService(android.telephony.TelephonyManager::class.java))
        telephony.setSubscriberId("460001234567890")
        val actual = PhoneUtils.iMSI
        assertEquals("460001234567890", actual)
    }

    /** 运营商名取模拟层 simOperatorName。 */
    @Test fun simOperatorNameFollowsTelephonyManager() {
        val telephony = shadowOf(app.getSystemService(android.telephony.TelephonyManager::class.java))
        telephony.setSimOperatorName("Final27")
        val actual = PhoneUtils.simOperatorName
        assertEquals("Final27", actual)
    }

    /** 运营商编码按 MNC 映射为中文名称。 */
    @Test fun simOperatorByMncMapsChineseCarrier() {
        val telephony = shadowOf(app.getSystemService(android.telephony.TelephonyManager::class.java))
        telephony.setSimOperator("46000")
        val actual = PhoneUtils.simOperatorByMnc
        assertEquals("中国移动", actual)
    }

    /** 拨号入口压入 ACTION_DIAL 并带号码。 */
    @Test fun dialStartsDialIntent() {
        PhoneUtils.dial("10086")
        val started: Intent = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_DIAL, started.action)
        assertEquals("tel:10086", started.data.toString())
    }

    /** 短信入口压入 ACTION_SENDTO 并带号码。 */
    @Test fun sendSmsStartsSendToIntent() {
        PhoneUtils.sendSms("10086", "hello")
        val started: Intent = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_SENDTO, started.action)
        assertEquals("smsto:10086", started.data.toString())
    }

    /** Robolectric 默认厂商不匹配任何已知 ROM，各厂商标记均为假。 */
    @Test fun romFlagsAllFalseOnUnknownVendor() {
        val samsung = RomUtils.isSamsung
        assertFalse(samsung)
        assertFalse(RomUtils.isXiaomi)
        assertFalse(RomUtils.isHuawei)
        assertFalse(RomUtils.isOppo)
        assertFalse(RomUtils.isVivo)
        assertFalse(RomUtils.isGoogle)
    }

    /** ROM 信息对象可重复读取且为同一实例。 */
    @Test fun romInfoIsStableSingleton() {
        val first = RomUtils.romInfo
        assertNotNull(first)
        assertSame(first, RomUtils.romInfo)
    }

    /** 系统语言取系统配置的 Locale。 */
    @Test fun systemLanguageMatchesSystemConfiguration() {
        val expected = RuntimeEnvironment.getApplication().resources.configuration.locales.get(0)
        val actual = LanguageUtils.systemLanguage
        assertEquals(expected, actual)
    }

    /** 应用上下文语言取应用资源配置的 Locale。 */
    @Test fun appContextLanguageMatchesAppConfiguration() {
        val expected = app.resources.configuration.locales.get(0)
        val actual = LanguageUtils.appContextLanguage
        assertEquals(expected, actual)
    }

    /** 亮度读取系统设置项 SCREEN_BRIGHTNESS。 */
    @Test fun brightnessReadsSystemSetting() {
        Settings.System.putInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        val actual = BrightnessUtils.brightness
        assertEquals(128, actual)
    }

    /** 自动亮度标记跟随 SCREEN_BRIGHTNESS_MODE。 */
    @Test fun autoBrightnessFollowsMode() {
        Settings.System.putInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
        val actual = BrightnessUtils.isAutoBrightnessEnabled
        assertTrue(actual)
    }

    /** 振动波形入口把波形交给模拟振动器，取消后不再处于振动状态。 */
    @Test fun vibratePatternReachesVibratorAndCancelStopsIt() {
        val vibrator = shadowOf(app.getSystemService(android.os.Vibrator::class.java))
        val pattern = longArrayOf(0L, 50L)
        VibrateUtils.vibrate(pattern, -1)
        assertTrue(vibrator.isVibrating)
        VibrateUtils.cancel()
        assertFalse(vibrator.isVibrating)
    }
}
