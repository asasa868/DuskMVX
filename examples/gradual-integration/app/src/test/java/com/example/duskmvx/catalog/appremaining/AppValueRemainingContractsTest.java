package com.example.duskmvx.catalog.appremaining;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.lzq.dawn.util.app.AndroidVersion;
import com.lzq.dawn.util.app.AppInfo;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * 外部消费者公开常量与 AppInfo 值契约草稿。
 * 尚未采用、编译或执行；Java 常量引用可能内联，不构成运行期 getstatic 证明。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public final class AppValueRemainingContractsTest {

    @Test
    public void android_14HasFixedApiLevel() {
        assertEquals(34, AndroidVersion.ANDROID_14);
    }

    @Test
    public void android_13HasFixedApiLevel() {
        assertEquals(33, AndroidVersion.ANDROID_13);
    }

    @Test
    public void android_12_lHasFixedApiLevel() {
        assertEquals(32, AndroidVersion.ANDROID_12_L);
    }

    @Test
    public void android_12HasFixedApiLevel() {
        assertEquals(31, AndroidVersion.ANDROID_12);
    }

    @Test
    public void android_11HasFixedApiLevel() {
        assertEquals(30, AndroidVersion.ANDROID_11);
    }

    @Test
    public void android_10HasFixedApiLevel() {
        assertEquals(29, AndroidVersion.ANDROID_10);
    }

    @Test
    public void android_9HasFixedApiLevel() {
        assertEquals(28, AndroidVersion.ANDROID_9);
    }

    @Test
    public void android_8_1HasFixedApiLevel() {
        assertEquals(27, AndroidVersion.ANDROID_8_1);
    }

    @Test
    public void android_8HasFixedApiLevel() {
        assertEquals(26, AndroidVersion.ANDROID_8);
    }

    @Test
    public void android_7_1HasFixedApiLevel() {
        assertEquals(25, AndroidVersion.ANDROID_7_1);
    }

    @Test
    public void android_7HasFixedApiLevel() {
        assertEquals(24, AndroidVersion.ANDROID_7);
    }

    @Test
    public void android_6HasFixedApiLevel() {
        assertEquals(23, AndroidVersion.ANDROID_6);
    }

    @Test
    public void android_5_1HasFixedApiLevel() {
        assertEquals(22, AndroidVersion.ANDROID_5_1);
    }

    @Test
    public void android_5HasFixedApiLevel() {
        assertEquals(21, AndroidVersion.ANDROID_5);
    }

    @Test
    public void android_4_4HasFixedApiLevel() {
        assertEquals(19, AndroidVersion.ANDROID_4_4);
    }

    @Test
    public void android_4_3HasFixedApiLevel() {
        assertEquals(18, AndroidVersion.ANDROID_4_3);
    }

    @Test
    public void android_4_2HasFixedApiLevel() {
        assertEquals(17, AndroidVersion.ANDROID_4_2);
    }

    @Test
    public void android_4_1HasFixedApiLevel() {
        assertEquals(16, AndroidVersion.ANDROID_4_1);
    }

    @Test
    public void appInfoConstructorRetainsAllSevenFixedArguments() {
        AppInfo info = new AppInfo(
                "com.example.task27.app.values", "Task 27 App", null,
                "/fixture/task27-app.apk", "2.7.1", 20701, true);
        assertEquals("com.example.task27.app.values", info.getPackageName());
        assertEquals("Task 27 App", info.getName());
        assertNull(info.getIcon());
        assertEquals("/fixture/task27-app.apk", info.getPackagePath());
        assertEquals("2.7.1", info.getVersionName());
        assertEquals(20701, info.getVersionCode());
        assertTrue(info.isSystem());
    }

    @Test
    public void appInfoToStringMatchesEntireFixedRepresentation() {
        AppInfo info = new AppInfo(
                "com.example.task27.app.values", "Task 27 App", null,
                "/fixture/task27-app.apk", "2.7.1", 20701, true);
        assertEquals("{\n"
                + "    pkg name: com.example.task27.app.values\n"
                + "    app icon: null\n"
                + "    app name: Task 27 App\n"
                + "    app path: /fixture/task27-app.apk\n"
                + "    app version name: 2.7.1\n"
                + "    app version code: 20701\n"
                + "    is system: true\n"
                + "}", info.toString());
    }
}
