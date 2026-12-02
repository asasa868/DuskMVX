package com.example.duskmvx.catalog.contracts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.google.gson.TypeAdapter;
import com.lzq.dawn.network.core.DawnCallAdapterFactory;
import com.lzq.dawn.network.core.DawnConverterFactory;
import com.lzq.dawn.network.core.DawnResponseBodyConverter;
import com.lzq.dawn.network.core.IResponseCode;
import com.lzq.dawn.network.core.IResponseEnvelopeParser;
import com.lzq.dawn.network.error.DawnException;
import com.lzq.dawn.network.error.IErrorHandler;
import com.lzq.dawn.util.execution.thread.ThreadUtils;
import com.lzq.dawn.util.network.LocalNetworkPermission;
import com.lzq.dawn.util.network.NetworkType;
import com.lzq.dawn.util.network.NetworkUtils;
import java.io.IOException;
import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.List;
import okhttp3.MediaType;
import okhttp3.ResponseBody;
import okio.Buffer;
import okio.BufferedSource;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import retrofit2.Converter;
import retrofit2.Retrofit;

/**
 * @projectName DuskMVX
 * @version 公开依赖零点零三十二
 * @description 由Java直接调用完整JVM签名的网络契约、配置工厂与公开辅助入口。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public final class JavaVisibleHelpersContractTest {
    @Test
    public void fixedRateCalculatesStrictlyFuturePeriodsAndRejectsInvalidPeriod() {
        assertEquals(110L, ThreadUtils.INSTANCE.nextFixedRateExecution$dawn(100L, 105L, 10L));
        assertEquals(120L, ThreadUtils.INSTANCE.nextFixedRateExecution$dawn(100L, 110L, 10L));
        assertEquals(155L, ThreadUtils.INSTANCE.nextFixedRateExecution$dawn(100L, 145L, 10L));
        assertThrows(IllegalArgumentException.class, () ->
                ThreadUtils.INSTANCE.nextFixedRateExecution$dawn(100L, 105L, 0L));
    }

    @Test
    public void cellularSubtypeMappingUsesFixedGenerationBoundaries() {
        assertEquals(NetworkType.NETWORK_2G, NetworkUtils.INSTANCE
                .classifyCellularNetworkType$dawn(android.telephony.TelephonyManager.NETWORK_TYPE_GSM, null));
        assertEquals(NetworkType.NETWORK_3G, NetworkUtils.INSTANCE
                .classifyCellularNetworkType$dawn(android.telephony.TelephonyManager.NETWORK_TYPE_UMTS, null));
        assertEquals(NetworkType.NETWORK_4G, NetworkUtils.INSTANCE
                .classifyCellularNetworkType$dawn(android.telephony.TelephonyManager.NETWORK_TYPE_LTE, null));
        assertEquals(NetworkType.NETWORK_5G, NetworkUtils.INSTANCE
                .classifyCellularNetworkType$dawn(android.telephony.TelephonyManager.NETWORK_TYPE_NR, null));
        assertEquals(NetworkType.NETWORK_3G, NetworkUtils.INSTANCE.classifyCellularNetworkType$dawn(-1, "wCdMa"));
        assertEquals(NetworkType.NETWORK_UNKNOWN, NetworkUtils.INSTANCE.classifyCellularNetworkType$dawn(-1, null));
    }

    @Test
    public void localPermissionThresholdRequiresBothSystemAndTargetBoundary() {
        assertFalse(LocalNetworkPermission.INSTANCE.requiresPermission$dawn(36, 37));
        assertFalse(LocalNetworkPermission.INSTANCE.requiresPermission$dawn(37, 36));
        assertTrue(LocalNetworkPermission.INSTANCE.requiresPermission$dawn(37, 37));
        assertTrue(LocalNetworkPermission.INSTANCE.requiresPermission$dawn(38, 38));
    }

    @Test
    public void dawnExceptionRetainsCodeAndNotifiesAHandlerOnlyOnce() {
        DawnException failure = new DawnException(401, "denied");
        assertEquals(401, failure.getCode());

        failure.handleOnce$dawn(null);
        List<DawnException> observed = new ArrayList<>();
        IErrorHandler handler = observed::add;
        failure.handleOnce$dawn(handler);
        failure.handleOnce$dawn(handler);

        assertEquals(1, observed.size());
        assertSame(failure, observed.get(0));
        assertEquals("denied", failure.getMessage());
    }

    @Test
    public void responseCodeContractReturnsEveryConfiguredField() {
        IResponseCode responseCode = new IResponseCode() {
            @Override public String getCodeName() { return "status"; }
            @Override public String getMessageName() { return "reason"; }
            @Override public String getDataName() { return "payload"; }
            @Override public int isSuccessCode() { return 204; }
        };

        assertEquals("status", responseCode.getCodeName());
        assertEquals("reason", responseCode.getMessageName());
        assertEquals("payload", responseCode.getDataName());
        assertEquals(204, responseCode.isSuccessCode());
    }

    @Test
    public void javaVisibleCallAdapterConstructorsKeepBothEntryPoints() {
        IErrorHandler handler = failure -> { };
        DawnCallAdapterFactory defaultFactory = new DawnCallAdapterFactory();
        DawnCallAdapterFactory configuredFactory = new DawnCallAdapterFactory(handler);
        DawnCallAdapterFactory companionFactory = DawnCallAdapterFactory.Companion.create(handler);

        assertEquals(DawnCallAdapterFactory.class, defaultFactory.getClass());
        assertEquals(DawnCallAdapterFactory.class, configuredFactory.getClass());
        assertEquals(DawnCallAdapterFactory.class, companionFactory.getClass());
    }

    @Test
    public void javaVisibleConverterFactoryConstructorsAndCompanionMethodsRemainCallable() throws IOException {
        Gson gson = new Gson();
        IErrorHandler handler = failure -> { };
        IResponseCode responseCode = new IResponseCode() {
            @Override public String getCodeName() { return "code"; }
            @Override public String getMessageName() { return "message"; }
            @Override public String getDataName() { return "data"; }
            @Override public int isSuccessCode() { return 0; }
        };
        IResponseEnvelopeParser parser = response -> response.getAsJsonObject().get("data");
        DawnConverterFactory legacyConstructor = new DawnConverterFactory(gson, responseCode, handler);
        DawnConverterFactory envelopeConstructor = new DawnConverterFactory(gson, null, handler, parser);
        DawnConverterFactory defaultLegacy = DawnConverterFactory.Companion.create(responseCode, handler);
        DawnConverterFactory explicitLegacy = DawnConverterFactory.Companion.create(gson, responseCode, handler);
        DawnConverterFactory defaultEnvelope = DawnConverterFactory.Companion
                .createWithEnvelopeParser(parser, handler);
        DawnConverterFactory explicitEnvelope = DawnConverterFactory.Companion
                .createWithEnvelopeParser(gson, parser, handler);

        assertFactoryPayload(legacyConstructor,
                "{\"code\":0,\"message\":\"ok\",\"data\":{\"id\":7,\"label\":\"legacy\"}}", 7, "legacy");
        assertFactoryPayload(defaultLegacy,
                "{\"code\":0,\"message\":\"ok\",\"data\":{\"id\":8,\"label\":\"default\"}}", 8, "default");
        assertFactoryPayload(explicitLegacy,
                "{\"code\":0,\"message\":\"ok\",\"data\":{\"id\":9,\"label\":\"configured\"}}", 9, "configured");
        assertFactoryPayload(envelopeConstructor,
                "{\"status\":\"ok\",\"data\":{\"id\":10,\"label\":\"envelope\"}}", 10, "envelope");
        assertFactoryPayload(defaultEnvelope,
                "{\"status\":\"ok\",\"data\":{\"id\":11,\"label\":\"default-envelope\"}}", 11, "default-envelope");
        assertFactoryPayload(explicitEnvelope,
                "{\"status\":\"ok\",\"data\":{\"id\":12,\"label\":\"configured-envelope\"}}", 12, "configured-envelope");
    }

    @Test
    public void errorHandlerInterfaceReceivesTheProvidedFailure() {
        DawnException failure = new DawnException(429, "limited");
        List<DawnException> observed = new ArrayList<>();
        IErrorHandler handler = observed::add;

        handler.handleError(failure);

        assertEquals(1, observed.size());
        assertSame(failure, observed.get(0));
    }

    @Test
    public void javaVisibleResponseConverterOverloadParsesFixedJson() throws IOException {
        Gson gson = new Gson();
        TypeAdapter<Payload> adapter = gson.getAdapter(Payload.class);
        DawnResponseBodyConverter<Payload> converter =
                new DawnResponseBodyConverter<>(gson, adapter, null, failure -> { });
        ResponseBody body = new ResponseBody() {
            private final Buffer buffer = new Buffer().writeUtf8("{\"id\":7,\"label\":\"Dusk\"}");

            @Override public MediaType contentType() { return null; }
            @Override public long contentLength() { return -1; }
            @Override public BufferedSource source() { return buffer; }
        };

        Payload parsed = converter.convert(body);

        assertEquals(7, parsed.id);
        assertEquals("Dusk", parsed.label);
    }

    private static void assertFactoryPayload(
            DawnConverterFactory factory, String json, int id, String label) throws IOException {
        Converter<ResponseBody, ?> converter = factory.responseBodyConverter(
                Payload.class, new Annotation[0], new Retrofit.Builder().baseUrl("https://example.test/").build());
        ResponseBody body = new ResponseBody() {
            private final Buffer buffer = new Buffer().writeUtf8(json);

            @Override public MediaType contentType() { return null; }
            @Override public long contentLength() { return -1; }
            @Override public BufferedSource source() { return buffer; }
        };
        Payload parsed = (Payload) converter.convert(body);

        assertEquals(id, parsed.id);
        assertEquals(label, parsed.label);
    }

    private static final class Payload {
        int id;
        String label;
    }
}
