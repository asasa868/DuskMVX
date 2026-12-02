package com.example.duskmvx.catalog.contracts;

import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.provider.MediaStore;
import android.net.Uri;
import com.lzq.dawn.DawnBridge;
import com.lzq.dawn.util.components.intent.IntentUtils;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/**
 * 以固定输入验证公开 Intent 构造与 DawnBridge 转换包装。
 * 仅构造并检查对象，不启动 Activity、不访问文件或相册。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class IntentBridgeContractsTest {
    private static final String TARGET_PACKAGE = "com.example.contract.target";
    private static final String TARGET_CLASS = "com.example.contract.target.EntryActivity";
    private static final String PHONE = "+15550102000";
    private static final String URI_TEXT = "content://com.example.duskmvx.contracts/output.jpg";

    /** 两参数组件重载仅设置指定组件。 */
    @Test public void componentIntentTwoArgumentsSetsOnlyComponent() {
        Intent actual = IntentUtils.INSTANCE.getComponentIntent(TARGET_PACKAGE, TARGET_CLASS);
        assertEquals(new ComponentName(TARGET_PACKAGE, TARGET_CLASS), actual.getComponent());
        assertNull(actual.getAction());
        assertNull(actual.getData());
        assertNull(actual.getType());
        assertNull(actual.getExtras());
        assertEquals(0, actual.getFlags());
    }

    /** 布尔组件重载仅按参数控制新任务位。 */
    @Test public void componentIntentBooleanOverloadControlsNewTask() {
        Intent withoutNewTask = IntentUtils.INSTANCE.getComponentIntent(TARGET_PACKAGE, TARGET_CLASS, false);
        Intent withNewTask = IntentUtils.INSTANCE.getComponentIntent(TARGET_PACKAGE, TARGET_CLASS, true);
        assertEquals(new ComponentName(TARGET_PACKAGE, TARGET_CLASS), withoutNewTask.getComponent());
        assertEquals(new ComponentName(TARGET_PACKAGE, TARGET_CLASS), withNewTask.getComponent());
        assertNull(withoutNewTask.getAction());
        assertNull(withNewTask.getAction());
        assertNull(withoutNewTask.getData());
        assertNull(withNewTask.getData());
        assertNull(withoutNewTask.getType());
        assertNull(withNewTask.getType());
        assertNull(withoutNewTask.getExtras());
        assertNull(withNewTask.getExtras());
        assertEquals(0, withoutNewTask.getFlags());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, withNewTask.getFlags());
    }

    /** Bundle 组件重载复制全部指定 extra。 */
    @Test public void componentIntentBundleOverloadCopiesEveryExtra() {
        Bundle supplied = new Bundle();
        supplied.putString("contract.label", "fixed-value");
        supplied.putInt("contract.count", 37);

        Intent actual = IntentUtils.INSTANCE.getComponentIntent(TARGET_PACKAGE, TARGET_CLASS, supplied);
        assertEquals(new ComponentName(TARGET_PACKAGE, TARGET_CLASS), actual.getComponent());
        assertEquals("fixed-value", actual.getStringExtra("contract.label"));
        assertEquals(37, actual.getIntExtra("contract.count", -1));
        assertEquals(2, actual.getExtras().size());
        assertEquals(0, actual.getFlags());
        assertNull(actual.getData());
        assertNull(actual.getType());
    }

    /** Bundle 与布尔组件重载同时保留 extra 并控制新任务位。 */
    @Test public void componentIntentBundleAndBooleanOverloadKeepsExtrasAndFlag() {
        Bundle supplied = new Bundle();
        supplied.putString("contract.mode", "explicit");

        Intent withoutNewTask = IntentUtils.INSTANCE.getComponentIntent(TARGET_PACKAGE, TARGET_CLASS, supplied, false);
        Intent withNewTask = IntentUtils.INSTANCE.getComponentIntent(TARGET_PACKAGE, TARGET_CLASS, supplied, true);
        for (Intent actual : new Intent[] { withoutNewTask, withNewTask }) {
            assertEquals(new ComponentName(TARGET_PACKAGE, TARGET_CLASS), actual.getComponent());
            assertEquals("explicit", actual.getStringExtra("contract.mode"));
            assertEquals(1, actual.getExtras().size());
            assertNull(actual.getAction());
            assertNull(actual.getData());
            assertNull(actual.getType());
        }
        assertEquals(0, withoutNewTask.getFlags());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, withNewTask.getFlags());
    }

    /** 拨号意图对号码编码并添加新任务位。 */
    @Test public void dialIntentEncodesPhoneAndAddsNewTask() {
        Intent actual = IntentUtils.INSTANCE.getDialIntent(PHONE);
        assertEquals(Intent.ACTION_DIAL, actual.getAction());
        assertEquals(Uri.parse("tel:%2B15550102000"), actual.getData());
        assertEquals("tel", actual.getData().getScheme());
        assertNull(actual.getComponent());
        assertNull(actual.getType());
        assertNull(actual.getExtras());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, actual.getFlags());
    }

    /** 短信意图对号码编码并保留正文。 */
    @Test public void smsIntentEncodesPhoneAndPreservesBody() {
        Intent actual = IntentUtils.INSTANCE.getSendSmsIntent(PHONE, "fixed message");
        assertEquals(Intent.ACTION_SENDTO, actual.getAction());
        assertEquals(Uri.parse("smsto:%2B15550102000"), actual.getData());
        assertEquals("smsto", actual.getData().getScheme());
        assertEquals("fixed message", actual.getStringExtra("sms_body"));
        assertEquals(1, actual.getExtras().size());
        assertNull(actual.getComponent());
        assertNull(actual.getType());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, actual.getFlags());
    }

    /** 文本分享验证 chooser 与固定负载。 */
    @Test public void shareTextIntentUsesChooserWithExactTextPayload() {
        Intent chooser = IntentUtils.INSTANCE.getShareTextIntent("fixed share text");
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
        assertNull(chooser.getComponent());
        assertNull(chooser.getData());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, chooser.getFlags());
        assertEquals("", chooser.getCharSequenceExtra(Intent.EXTRA_TITLE).toString());
        assertEquals(2, chooser.getExtras().size());

        Intent target = (Intent) chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertNotNull(target);
        assertEquals(Intent.ACTION_SEND, target.getAction());
        assertEquals("text/plain", target.getType());
        assertEquals("fixed share text", target.getStringExtra(Intent.EXTRA_TEXT));
        assertEquals(1, target.getExtras().size());
        assertNull(target.getData());
        assertEquals(0, target.getFlags());
    }

    /** 图片 URI 分享验证完整 chooser 负载和读授权。 */
    @Test public void shareTextImageUriIntentPreservesUriAndReadGrant() {
        Uri supplied = Uri.parse(URI_TEXT);
        Intent chooser = IntentUtils.INSTANCE.getShareTextImageIntent("fixed caption", supplied);
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
        assertNull(chooser.getData());
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, chooser.getFlags());
        assertEquals("", chooser.getCharSequenceExtra(Intent.EXTRA_TITLE).toString());
        assertEquals(2, chooser.getExtras().size());

        Intent target = (Intent) chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertNotNull(target);
        assertEquals(Intent.ACTION_SEND, target.getAction());
        assertEquals("image/*", target.getType());
        assertEquals("fixed caption", target.getStringExtra(Intent.EXTRA_TEXT));
        assertEquals(supplied, target.getParcelableExtra(Intent.EXTRA_STREAM));
        assertEquals(2, target.getExtras().size());
        assertNull(target.getData());
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, target.getFlags());
    }

    /** 单 URI 拍摄重载验证输出位置、读授权与默认任务位。 */
    @Test public void captureIntentUriOverloadKeepsOutputAndReadGrantWithoutNewTask() {
        Uri supplied = Uri.parse(URI_TEXT);
        Intent actual = IntentUtils.INSTANCE.getCaptureIntent(supplied);
        assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, actual.getAction());
        assertEquals(supplied, actual.getParcelableExtra(MediaStore.EXTRA_OUTPUT));
        assertEquals(1, actual.getExtras().size());
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, actual.getFlags());
        assertNull(actual.getData());
        assertNull(actual.getType());
        assertNull(actual.getComponent());
    }

    /** URI 与布尔拍摄重载验证输出位置和任务位差异。 */
    @Test public void captureIntentUriAndBooleanOverloadControlsNewTask() {
        Uri supplied = Uri.parse(URI_TEXT);
        Intent withoutNewTask = IntentUtils.INSTANCE.getCaptureIntent(supplied, false);
        Intent withNewTask = IntentUtils.INSTANCE.getCaptureIntent(supplied, true);
        for (Intent actual : new Intent[] { withoutNewTask, withNewTask }) {
            assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, actual.getAction());
            assertEquals(supplied, actual.getParcelableExtra(MediaStore.EXTRA_OUTPUT));
            assertEquals(1, actual.getExtras().size());
            assertNull(actual.getData());
            assertNull(actual.getType());
            assertNull(actual.getComponent());
        }
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, withoutNewTask.getFlags());
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK, withNewTask.getFlags());
    }

    /** 字节转十六进制核对大小写固定结果与 null 行为。 */
    @Test public void bridgeBytesToHexUsesFixedUppercaseAndNullContract() {
        assertEquals("000F80FF", DawnBridge.INSTANCE.bytes2HexString(new byte[] { 0x00, 0x0f, (byte) 0x80, (byte) 0xff }));
        assertEquals("", DawnBridge.INSTANCE.bytes2HexString(null));
    }

    /** 十六进制转字节核对固定结果与 null 异常边界。 */
    @Test public void bridgeHexToBytesParsesFixedValueAndRejectsNull() {
        assertArrayEquals(new byte[] { 0x00, (byte) 0xaf }, DawnBridge.INSTANCE.hexString2Bytes("00aF"));
        assertThrows(NullPointerException.class, () -> DawnBridge.INSTANCE.hexString2Bytes(null));
    }

    /** 字符串转字节核对 UTF-8 结果和可空输入。 */
    @Test public void bridgeStringToBytesUsesUtf8AndPreservesNull() {
        assertArrayEquals("Aé".getBytes(StandardCharsets.UTF_8), DawnBridge.INSTANCE.string2Bytes("Aé"));
        assertNull(DawnBridge.INSTANCE.string2Bytes(null));
    }

    /** 字节转字符串核对 UTF-8 结果和 null 异常边界。 */
    @Test public void bridgeBytesToStringUsesUtf8AndRejectsNull() {
        byte[] utf8 = "Aé".getBytes(StandardCharsets.UTF_8);
        assertEquals("Aé", DawnBridge.INSTANCE.bytes2String(utf8));
        assertThrows(NullPointerException.class, () -> DawnBridge.INSTANCE.bytes2String(null));
    }

    /** JSONObject 转字节核对独立 JSON 字面量和 null 行为。 */
    @Test public void bridgeJsonObjectToBytesUsesFixedJsonAndPreservesNull() throws Exception {
        JSONObject supplied = new JSONObject().put("count", 7);
        assertArrayEquals("{\"count\":7}".getBytes(StandardCharsets.UTF_8), DawnBridge.INSTANCE.jsonObject2Bytes(supplied));
        assertNull(DawnBridge.INSTANCE.jsonObject2Bytes(null));
    }

    /** 字节转 JSONObject 核对固定字段和值及 null 行为。 */
    @Test public void bridgeBytesToJsonObjectParsesFixedJsonAndPreservesNull() throws Exception {
        JSONObject actual = DawnBridge.INSTANCE.bytes2JSONObject("{\"count\":7}".getBytes(StandardCharsets.UTF_8));
        assertNotNull(actual);
        assertEquals(1, actual.length());
        assertEquals(7, actual.getInt("count"));
        assertNull(DawnBridge.INSTANCE.bytes2JSONObject(null));
    }

    /** JSONArray 转字节核对独立 JSON 字面量和 null 行为。 */
    @Test public void bridgeJsonArrayToBytesUsesFixedJsonAndPreservesNull() throws Exception {
        JSONArray supplied = new JSONArray().put("fixed").put(7);
        assertArrayEquals("[\"fixed\",7]".getBytes(StandardCharsets.UTF_8), DawnBridge.INSTANCE.jsonArray2Bytes(supplied));
        assertNull(DawnBridge.INSTANCE.jsonArray2Bytes(null));
    }

    /** 字节转 JSONArray 核对数组顺序和值及 null 行为。 */
    @Test public void bridgeBytesToJsonArrayParsesFixedJsonAndPreservesNull() throws Exception {
        JSONArray actual = DawnBridge.INSTANCE.bytes2JSONArray("[\"fixed\",7]".getBytes(StandardCharsets.UTF_8));
        assertNotNull(actual);
        assertEquals(2, actual.length());
        assertEquals("fixed", actual.getString(0));
        assertEquals(7, actual.getInt(1));
        assertNull(DawnBridge.INSTANCE.bytes2JSONArray(null));
    }

    /** Base64 编码核对固定载荷与 null 的空字节结果。 */
    @Test public void bridgeBase64EncodeUsesFixedPayloadAndEmptyNullResult() {
        byte[] payload = new byte[] { 0x00, 0x01, 0x02, (byte) 0xff };
        assertArrayEquals("AAEC/w==".getBytes(StandardCharsets.US_ASCII), DawnBridge.INSTANCE.base64Encode(payload));
        assertArrayEquals(new byte[0], DawnBridge.INSTANCE.base64Encode((byte[]) null));
    }

    /** Base64 解码核对固定载荷与 null 的空字节结果。 */
    @Test public void bridgeBase64DecodeUsesFixedPayloadAndEmptyNullResult() {
        assertArrayEquals(new byte[] { 0x00, 0x01, 0x02, (byte) 0xff }, DawnBridge.INSTANCE.base64Decode("AAEC/w==".getBytes(StandardCharsets.US_ASCII)));
        assertArrayEquals(new byte[0], DawnBridge.INSTANCE.base64Decode((byte[]) null));
    }
}
