package com.example.duskmvx.catalog.deviceenvironment;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.telephony.TelephonyManager;
import com.example.duskmvx.catalog.servicenotification.ServiceNotificationApplication;
import com.lzq.dawn.util.device.PhoneUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowBuild;
import static org.junit.Assert.*;

/**
 * @projectName DuskMVX
 * @author Codex
 * @date 2026-11-29
 * @version 1.0
 * @description 电话信息由受控服务提供，拨号与短信只进入影子启动队列并验证拒绝路径
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = ServiceNotificationApplication.class)
public class PhoneEnvironmentCatalogTest {
    private static final String NUMBER = "+15550102027";

    /** 电话制式和是否手机分别检查无电话、移动通信与码分多址输入。 */
    @Test public void phoneTypeAndPhoneCapabilityTrackDistinctRadioInputs() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.phone.setPhoneType(TelephonyManager.PHONE_TYPE_NONE);
            assertEquals(TelephonyManager.PHONE_TYPE_NONE, PhoneUtils.INSTANCE.getPhoneType());
            assertFalse(PhoneUtils.INSTANCE.isPhone());
            fixture.phone.setPhoneType(TelephonyManager.PHONE_TYPE_GSM);
            assertEquals(TelephonyManager.PHONE_TYPE_GSM, PhoneUtils.INSTANCE.getPhoneType());
            assertTrue(PhoneUtils.INSTANCE.isPhone());
            fixture.phone.setPhoneType(TelephonyManager.PHONE_TYPE_CDMA);
            assertEquals(TelephonyManager.PHONE_TYPE_CDMA, PhoneUtils.INSTANCE.getPhoneType());
            assertTrue(PhoneUtils.INSTANCE.isPhone());
        }
    }

    /** 旧设备标识优先；空值逐级回退，拒绝读取权限时保留平台异常。 */
    @Test public void deviceIdKeepsLegacyPriorityAndEmptyFallbacks() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.phone.setDeviceId("legacy-27");
            fixture.phone.setImei("imei-27");
            fixture.phone.setMeid("meid-27");
            assertEquals("legacy-27", PhoneUtils.INSTANCE.getDeviceId());
            fixture.phone.setDeviceId("");
            assertEquals("imei-27", PhoneUtils.INSTANCE.getDeviceId());
            fixture.phone.setImei(null);
            assertEquals("meid-27", PhoneUtils.INSTANCE.getDeviceId());
            fixture.phone.setMeid(null);
            assertEquals("", PhoneUtils.INSTANCE.getDeviceId());
            fixture.phone.setReadPhoneStatePermission(false);
            assertThrows(SecurityException.class, () -> PhoneUtils.INSTANCE.getDeviceId());
        }
    }

    /** 真正调用布尔参数两条分支，双卡标识的字典序与数值大小刻意不同。 */
    @Test public void slotSelectionUsesLexicalMinimumAndRetainsRemainingNonemptySlot() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.phone.setImei(0, "9-imei");
            fixture.phone.setImei(1, "10-imei");
            fixture.phone.setMeid(0, "4-meid");
            fixture.phone.setMeid(1, "3-meid");
            assertEquals("10-imei", PhoneUtils.INSTANCE.getImeiOrMeid(true));
            assertEquals("3-meid", PhoneUtils.INSTANCE.getImeiOrMeid(false));
            fixture.phone.setImei(1, null);
            fixture.phone.setMeid(0, "");
            assertEquals("9-imei", PhoneUtils.INSTANCE.getImeiOrMeid(true));
            assertEquals("3-meid", PhoneUtils.INSTANCE.getImeiOrMeid(false));
            fixture.phone.setImei(0, "");
            fixture.phone.setMeid(1, null);
            assertEquals("", PhoneUtils.INSTANCE.getImeiOrMeid(true));
            assertEquals("", PhoneUtils.INSTANCE.getImeiOrMeid(false));
            fixture.phone.setReadPhoneStatePermission(false);
            assertThrows(SecurityException.class, () -> PhoneUtils.INSTANCE.getImeiOrMeid(true));
        }
    }

    /** 国际移动设备标识属性绑定自己的访问器，而非仅覆盖布尔函数。 */
    @Test public void imeiPropertySelectsOnlyInternationalSlotIdentifiers() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.phone.setImei(0, "imei-800");
            fixture.phone.setImei(1, "imei-100");
            fixture.phone.setMeid(0, "meid-000");
            assertEquals("imei-100", PhoneUtils.INSTANCE.getIMEI());
            fixture.phone.setImei(0, null);
            fixture.phone.setImei(1, null);
            assertEquals("", PhoneUtils.INSTANCE.getIMEI());
        }
    }

    /** 移动设备标识属性独立读取另一组插槽。 */
    @Test public void meidPropertySelectsOnlyMobileSlotIdentifiers() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.phone.setImei(0, "imei-000");
            fixture.phone.setMeid(0, "meid-900");
            fixture.phone.setMeid(1, "meid-200");
            assertEquals("meid-200", PhoneUtils.INSTANCE.getMEID());
            fixture.phone.setMeid(0, null);
            fixture.phone.setMeid(1, null);
            assertEquals("", PhoneUtils.INSTANCE.getMEID());
        }
    }

    /** 用户标识与序列号采用不同固定值，旧系统权限失败必须可观察。 */
    @Test public void subscriberAndSerialRetainTheirOwnControlledValues() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.phone.setSubscriberId("460011234567827");
            ShadowBuild.setSerial("SERIAL-27");
            assertEquals("460011234567827", PhoneUtils.INSTANCE.getIMSI());
            assertEquals("SERIAL-27", PhoneUtils.INSTANCE.getSerial());
            fixture.phone.setSubscriberId("");
            assertEquals("", PhoneUtils.INSTANCE.getIMSI());
            fixture.phone.setReadPhoneStatePermission(false);
            assertThrows(SecurityException.class, () -> PhoneUtils.INSTANCE.getIMSI());
        }
    }

    /** 新系统隐私分支不应尝试读取已拒绝的设备标识。 */
    @Test @Config(sdk = 34) public void privacyRestrictedApiReturnsEmptyHardwareIdsAndDeniedSubscriber() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.phone.setDeviceId("must-not-leak");
            fixture.phone.setImei(0, "must-not-leak");
            fixture.phone.setMeid(0, "must-not-leak");
            fixture.phone.setReadPhoneStatePermission(false);
            assertEquals("", PhoneUtils.INSTANCE.getDeviceId());
            assertEquals("", PhoneUtils.INSTANCE.getImeiOrMeid(true));
            assertEquals("", PhoneUtils.INSTANCE.getImeiOrMeid(false));
            assertEquals("", PhoneUtils.INSTANCE.getIMEI());
            assertEquals("", PhoneUtils.INSTANCE.getMEID());
            assertEquals("", PhoneUtils.INSTANCE.getIMSI());
        }
    }

    /** 卡未插入、锁定和就绪必须有可区分结果。 */
    @Test public void simReadinessDistinguishesAbsentLockedAndReady() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.phone.setSimState(TelephonyManager.SIM_STATE_ABSENT);
            assertFalse(PhoneUtils.INSTANCE.isSimCardReady());
            fixture.phone.setSimState(TelephonyManager.SIM_STATE_PIN_REQUIRED);
            assertFalse(PhoneUtils.INSTANCE.isSimCardReady());
            fixture.phone.setSimState(TelephonyManager.SIM_STATE_READY);
            assertTrue(PhoneUtils.INSTANCE.isSimCardReady());
        }
    }

    /** 运营商显示名不被网络码映射覆盖。 */
    @Test public void simOperatorDisplayNameIsReadWithoutNetworkCodeTranslation() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.phone.setSimOperatorName("受控运营商甲");
            fixture.phone.setSimOperator("46001");
            assertEquals("受控运营商甲", PhoneUtils.INSTANCE.getSimOperatorName());
            fixture.phone.setSimOperatorName("");
            assertEquals("", PhoneUtils.INSTANCE.getSimOperatorName());
        }
    }

    /** 完整覆盖三家运营商所有已公布网络码，以及未知和空值边界。 */
    @Test public void networkCodeMappingUsesIndependentExpectedCarrierNames() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            String[][] inputs = {{"46000", "中国移动"}, {"46002", "中国移动"},
                    {"46007", "中国移动"}, {"46020", "中国移动"},
                    {"46001", "中国联通"}, {"46006", "中国联通"}, {"46009", "中国联通"},
                    {"46003", "中国电信"}, {"46005", "中国电信"}, {"46011", "中国电信"},
                    {"99927", "99927"}, {"", ""}, {null, ""}};
            for (String[] input : inputs) {
                fixture.phone.setSimOperator(input[0]);
                assertEquals(input[0], input[1], PhoneUtils.INSTANCE.getSimOperatorByMnc());
            }
        }
    }

    /** 拨号仅构造带编码号码和新任务位的意图，不会打开真实拨号器。 */
    @Test public void dialDispatchesOnlyTheEncodedDialIntent() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            assertNull(Shadows.shadowOf(fixture.app).getNextStartedActivity());
            PhoneUtils.INSTANCE.dial(NUMBER);
            Intent actual = Shadows.shadowOf(fixture.app).getNextStartedActivity();
            assertNotNull(actual);
            assertEquals(Intent.ACTION_DIAL, actual.getAction());
            assertEquals(Uri.parse("tel:%2B15550102027"), actual.getData());
            assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, actual.getFlags());
            assertNull(actual.getExtras());
            assertNull(Shadows.shadowOf(fixture.app).getNextStartedActivity());
        }
    }

    /** 调用方明确授权后只记录呼叫意图，包管理器无处理入口时保留拒绝。 */
    @Test public void callBuildsAuthorizedIntentAndPropagatesMissingHandler() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.grant(Manifest.permission.CALL_PHONE);
            assertEquals(PackageManager.PERMISSION_GRANTED, fixture.app.checkSelfPermission(Manifest.permission.CALL_PHONE));
            PhoneUtils.INSTANCE.call(NUMBER);
            Intent actual = Shadows.shadowOf(fixture.app).getNextStartedActivity();
            assertNotNull(actual);
            assertEquals(Intent.ACTION_CALL, actual.getAction());
            assertEquals(Uri.parse("tel:%2B15550102027"), actual.getData());
            assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, actual.getFlags());
            assertNull(actual.getExtras());
            fixture.deny(Manifest.permission.CALL_PHONE);
            assertEquals(PackageManager.PERMISSION_DENIED, fixture.app.checkSelfPermission(Manifest.permission.CALL_PHONE));
            Shadows.shadowOf(fixture.app).checkActivities(true);
            assertThrows(ActivityNotFoundException.class, () -> PhoneUtils.INSTANCE.call(NUMBER));
            assertNull(Shadows.shadowOf(fixture.app).getNextStartedActivity());
        }
    }

    /** 短信跳转保留正文，空正文和没有处理入口不会发送短信。 */
    @Test public void smsDispatchesBodyAndNullBodyWithoutSendingAnyMessage() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            PhoneUtils.INSTANCE.sendSms(NUMBER, "受控正文27");
            Intent actual = Shadows.shadowOf(fixture.app).getNextStartedActivity();
            assertNotNull(actual);
            assertEquals(Intent.ACTION_SENDTO, actual.getAction());
            assertEquals(Uri.parse("smsto:%2B15550102027"), actual.getData());
            assertEquals("受控正文27", actual.getStringExtra("sms_body"));
            assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, actual.getFlags());
            PhoneUtils.INSTANCE.sendSms(NUMBER, null);
            Intent empty = Shadows.shadowOf(fixture.app).getNextStartedActivity();
            assertNotNull(empty);
            assertEquals(Uri.parse("smsto:%2B15550102027"), empty.getData());
            assertTrue(empty.hasExtra("sms_body"));
            assertNull(empty.getStringExtra("sms_body"));
            Shadows.shadowOf(fixture.app).checkActivities(true);
            assertThrows(ActivityNotFoundException.class, () -> PhoneUtils.INSTANCE.sendSms(NUMBER, "拒绝"));
            assertNull(Shadows.shadowOf(fixture.app).getNextStartedActivity());
        }
    }
}
