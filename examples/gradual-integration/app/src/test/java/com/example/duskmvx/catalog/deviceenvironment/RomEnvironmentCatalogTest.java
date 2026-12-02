package com.example.duskmvx.catalog.deviceenvironment;

import android.os.Build;
import com.example.duskmvx.catalog.servicenotification.ServiceNotificationApplication;
import com.lzq.dawn.util.device.RomInfo;
import com.lzq.dawn.util.device.RomUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowBuild;
import static org.junit.Assert.*;

/**
 * @projectName DuskMVX
 * @author Codex
 * @date 2026-11-29
 * @version 1.0
 * @description 对每个品牌提供阳性、阴性及厂商别名输入，版本只验证受控显示值回退
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = ServiceNotificationApplication.class)
public class RomEnvironmentCatalogTest {

    /** huawei 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void huaweiBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.isHuawei());

            fixture.rom("huawei", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.isHuawei());
            assertEquals("huawei", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-HUAWEI", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.isHuawei());
            assertEquals("huawei", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** vivo 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void vivoBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.isVivo());

            fixture.rom("vivo", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.isVivo());
            assertEquals("vivo", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-VIVO", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.isVivo());
            assertEquals("vivo", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** xiaomi 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void xiaomiBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.isXiaomi());

            fixture.rom("xiaomi", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.isXiaomi());
            assertEquals("xiaomi", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-XIAOMI", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.isXiaomi());
            assertEquals("xiaomi", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** oppo 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void oppoBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.isOppo());

            fixture.rom("oppo", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.isOppo());
            assertEquals("oppo", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-OPPO", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.isOppo());
            assertEquals("oppo", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** leeco 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void leecoBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.isLeeco());

            fixture.rom("leeco", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.isLeeco());
            assertEquals("leeco", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-LETV", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.isLeeco());
            assertEquals("leeco", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** 360 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void qikuBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.is360());

            fixture.rom("360", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.is360());
            assertEquals("360", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-QIKU", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.is360());
            assertEquals("360", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** zte 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void zteBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.isZte());

            fixture.rom("zte", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.isZte());
            assertEquals("zte", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-ZTE", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.isZte());
            assertEquals("zte", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** oneplus 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void oneplusBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.isOneplus());

            fixture.rom("oneplus", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.isOneplus());
            assertEquals("oneplus", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-ONEPLUS", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.isOneplus());
            assertEquals("oneplus", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** nubia 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void nubiaBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.isNubia());

            fixture.rom("nubia", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.isNubia());
            assertEquals("nubia", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-NUBIA", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.isNubia());
            assertEquals("nubia", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** coolpad 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void coolpadBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.isCoolpad());

            fixture.rom("coolpad", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.isCoolpad());
            assertEquals("coolpad", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-YULONG", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.isCoolpad());
            assertEquals("coolpad", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** lg 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void lgBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.isLg());

            fixture.rom("lg", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.isLg());
            assertEquals("lg", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-LGE", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.isLg());
            assertEquals("lg", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** google 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void googleBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.isGoogle());

            fixture.rom("google", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.isGoogle());
            assertEquals("google", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-GOOGLE", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.isGoogle());
            assertEquals("google", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** samsung 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void samsungBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.isSamsung());

            fixture.rom("samsung", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.isSamsung());
            assertEquals("samsung", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-SAMSUNG", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.isSamsung());
            assertEquals("samsung", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** meizu 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void meizuBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.isMeizu());

            fixture.rom("meizu", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.isMeizu());
            assertEquals("meizu", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-MEIZU", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.isMeizu());
            assertEquals("meizu", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** lenovo 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void lenovoBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.isLenovo());

            fixture.rom("lenovo", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.isLenovo());
            assertEquals("lenovo", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-LENOVO", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.isLenovo());
            assertEquals("lenovo", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** smartisan 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void smartisanBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.isSmartisan());

            fixture.rom("smartisan", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.isSmartisan());
            assertEquals("smartisan", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-DELTAINNO", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.isSmartisan());
            assertEquals("smartisan", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** htc 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void htcBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.isHtc());

            fixture.rom("htc", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.isHtc());
            assertEquals("htc", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-HTC", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.isHtc());
            assertEquals("htc", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** sony 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void sonyBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.isSony());

            fixture.rom("sony", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.isSony());
            assertEquals("sony", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-SONY", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.isSony());
            assertEquals("sony", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** gionee 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void gioneeBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.isGionee());

            fixture.rom("gionee", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.isGionee());
            assertEquals("gionee", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-AMIGO", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.isGionee());
            assertEquals("gionee", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** motorola 判定同时验证品牌、厂商别名和未命中的固定预期。 */
    @Test public void motorolaBrandAndManufacturerAreDistinguishedFromUnknown() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unlisted-brand", "unlisted-vendor", "CATALOG-42");
            assertFalse(RomUtils.INSTANCE.isMotorola());

            fixture.rom("motorola", "unlisted-vendor", "CATALOG-42");
            assertTrue(RomUtils.INSTANCE.isMotorola());
            assertEquals("motorola", RomUtils.getRomInfo().getName());
            assertEquals("catalog-42", RomUtils.getRomInfo().getVersion());

            fixture.rom("unlisted-brand", "Vendor-MOTOROLA", "CATALOG-73");
            assertTrue(RomUtils.INSTANCE.isMotorola());
            assertEquals("motorola", RomUtils.getRomInfo().getName());
            assertEquals("catalog-73", RomUtils.getRomInfo().getVersion());
        }
    }

    /** 首次结果缓存不受之后的设备输入污染，重新读取夹具才能切换输入。 */
    @Test public void romInfoUsesNormalizedUnknownVendorAndCachesTheFirstResult() {
        try (DeviceEnvironmentFixture fixture = new DeviceEnvironmentFixture()) {
            fixture.rom("unknown-brand", "Unlisted-Vendor", "CATALOG-19");
            RomInfo actual = RomUtils.getRomInfo();
            assertEquals("unlisted-vendor", actual.getName());
            assertEquals("catalog-19", actual.getVersion());
            ShadowBuild.setBrand("huawei");
            assertSame(actual, RomUtils.getRomInfo());
            assertFalse(RomUtils.INSTANCE.isHuawei());

            fixture.rom("huawei", "unlisted-vendor", "EMUI_12.3");
            assertEquals("12.3", RomUtils.getRomInfo().getVersion());
            fixture.rom("", "", "");
            assertEquals("unknown", RomUtils.getRomInfo().getName());
            assertEquals("unknown", RomUtils.getRomInfo().getVersion());
        }
    }
}
