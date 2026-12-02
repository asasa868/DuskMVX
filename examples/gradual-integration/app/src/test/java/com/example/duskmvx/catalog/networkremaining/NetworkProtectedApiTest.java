package com.example.duskmvx.catalog.networkremaining;

import android.app.Application;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.lzq.dawn.network.DawnNetWork;
import com.lzq.dawn.network.core.IResponseCode;
import com.lzq.dawn.network.core.IResponseEnvelopeParser;
import com.lzq.dawn.network.error.DawnErrorHandler;
import com.lzq.dawn.network.error.DawnException;
import com.lzq.dawn.network.error.IErrorHandler;
import com.lzq.dawn.network.interceptor.DawnRequestInterceptor;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

/**
 * Legal external subclass probes for protected networking contracts.
 * The abstract middle layer inherits the original declarations without overriding
 * them; concrete policy lives one level below. No same-package access or reflection.
 * Compile and runtime evidence is recorded separately from these consumer assertions.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
public final class NetworkProtectedApiTest {
    @Test
    public void defaultOptionalProtectedContractsAreAbsentAndHandlersAreIndependent() {
        DefaultPolicy probe = new DefaultPolicy();

        assertNull(probe.baseInterceptors());
        assertNull(probe.baseResponseCode());
        assertNull(probe.baseEnvelopeParser());
        IErrorHandler first = probe.baseErrorHandler();
        IErrorHandler second = probe.baseErrorHandler();
        assertTrue(first instanceof DawnErrorHandler);
        assertTrue(second instanceof DawnErrorHandler);
        assertNotSame(first, second);
    }

    @Test
    public void inheritedAbstractContractsExposeTheExactExternalPolicy() {
        DefaultPolicy probe = new DefaultPolicy();
        Request.Builder builder = new Request.Builder().url("https://owned.example.test/headers");

        assertEquals("https://owned.example.test/base/", probe.inheritedBaseUrl());
        assertFalse(probe.inheritedDebug());
        Request.Builder returned = probe.inheritedRequestHeader(builder);

        assertSame(builder, returned);
        assertEquals("fixed-external-header", returned.build().header("X-Contract"));
        assertEquals("https://owned.example.test/headers", returned.build().url().toString());
        assertEquals("GET", returned.build().method());
    }

    @Test
    public void defaultClientUsesFixedCurrentUnitsAndOnlyFrameworkInterceptors() {
        DefaultPolicy probe = new DefaultPolicy();

        OkHttpClient client = probe.baseClient();
        try {
            assertEquals(60000000, client.connectTimeoutMillis());
            assertEquals(60000000, client.readTimeoutMillis());
            assertEquals(60000000, client.writeTimeoutMillis());
            assertEquals(1800000000, client.callTimeoutMillis());
            assertEquals(2, client.interceptors().size());
            assertTrue(client.interceptors().get(1) instanceof DawnRequestInterceptor);
        } finally {
            client.connectionPool().evictAll();
            client.dispatcher().executorService().shutdownNow();
        }
    }

    @Test
    public void configuredClientKeepsTheOwnedInterceptorBetweenLoggingAndFrameworkHandlers() {
        Interceptor owned = chain -> chain.proceed(chain.request());
        List<DawnException> errors = new ArrayList<>();
        ConfiguredPolicy probe = new ConfiguredPolicy(owned, errors::add);

        OkHttpClient client = probe.baseClient();
        try {
            assertTrue(probe.inheritedDebug());
            assertEquals(4, client.interceptors().size());
            assertSame(owned, client.interceptors().get(1));
            assertTrue(client.interceptors().get(3) instanceof DawnRequestInterceptor);
            assertEquals(60000000, client.connectTimeoutMillis());
            assertEquals(1800000000, client.callTimeoutMillis());
            assertTrue(errors.isEmpty());
        } finally {
            client.connectionPool().evictAll();
            client.dispatcher().executorService().shutdownNow();
        }
    }

    @Test
    public void inheritedOptionalContractsDispatchToExactConsumerObjects() {
        Interceptor owned = chain -> chain.proceed(chain.request());
        List<DawnException> errors = new ArrayList<>();
        IErrorHandler handler = errors::add;
        ConfiguredPolicy probe = new ConfiguredPolicy(owned, handler);

        assertEquals(Collections.singletonList(owned), probe.inheritedInterceptors());
        assertSame(handler, probe.inheritedErrorHandler());
        assertSame(probe.contract, probe.inheritedResponseCode());
        assertSame(probe.parser, probe.inheritedEnvelopeParser());
        assertEquals("status", probe.inheritedResponseCode().getCodeName());
        assertEquals("reason", probe.inheritedResponseCode().getMessageName());
        assertEquals("payload", probe.inheritedResponseCode().getDataName());
        assertEquals(204, probe.inheritedResponseCode().isSuccessCode());
        JsonElement response = new Gson().fromJson("{\"payload\":{\"id\":31}}", JsonElement.class);
        assertEquals(31, probe.inheritedEnvelopeParser().parse(response).getAsJsonObject().get("id").getAsInt());
        assertEquals("https://owned.example.test/configured/", probe.inheritedBaseUrl());
        assertTrue(errors.isEmpty());
    }

    interface OwnedApi { }

    /**
     * The super calls bind the framework's open defaults exactly.
     * Inherited calls to abstract methods resolve through this middle layer to
     * DawnNetWork. Actual compiler references must still be checked after adoption.
     */
    private abstract static class ProtectedProbe extends DawnNetWork<OwnedApi> {
        ProtectedProbe() { super(OwnedApi.class); }
        final List<Interceptor> baseInterceptors() { return super.addInterceptor(); }
        final OkHttpClient baseClient() { return super.createOkhttpClient(); }
        final IResponseCode baseResponseCode() { return super.getHttpResponseCode(); }
        final IResponseEnvelopeParser baseEnvelopeParser() { return super.getResponseEnvelopeParser(); }
        final IErrorHandler baseErrorHandler() { return super.getErrorExceptionHandler(); }
        final String inheritedBaseUrl() { return getBaseUrl(); }
        final boolean inheritedDebug() { return isDebug(); }
        final Request.Builder inheritedRequestHeader(Request.Builder builder) { return createRequestHeader(builder); }
        final List<Interceptor> inheritedInterceptors() { return addInterceptor(); }
        final IResponseCode inheritedResponseCode() { return getHttpResponseCode(); }
        final IResponseEnvelopeParser inheritedEnvelopeParser() { return getResponseEnvelopeParser(); }
        final IErrorHandler inheritedErrorHandler() { return getErrorExceptionHandler(); }
    }

    private static final class DefaultPolicy extends ProtectedProbe {
        @Override protected boolean isDebug() { return false; }
        @Override protected String getBaseUrl() { return "https://owned.example.test/base/"; }
        @Override protected Request.Builder createRequestHeader(Request.Builder builder) {
            return builder.header("X-Contract", "fixed-external-header");
        }
    }

    private static final class ConfiguredPolicy extends ProtectedProbe {
        final Interceptor interceptor;
        final IErrorHandler handler;
        final IResponseCode contract = new IResponseCode() {
            @Override public String getCodeName() { return "status"; }
            @Override public String getMessageName() { return "reason"; }
            @Override public String getDataName() { return "payload"; }
            @Override public int isSuccessCode() { return 204; }
        };
        final IResponseEnvelopeParser parser = json -> json.getAsJsonObject().get("payload");
        ConfiguredPolicy(Interceptor interceptor, IErrorHandler handler) {
            this.interceptor = interceptor; this.handler = handler;
        }
        @Override protected boolean isDebug() { return true; }
        @Override protected String getBaseUrl() { return "https://owned.example.test/configured/"; }
        @Override protected Request.Builder createRequestHeader(Request.Builder builder) {
            return builder.header("X-Contract", "configured-external-header");
        }
        @Override protected List<Interceptor> addInterceptor() { return Collections.singletonList(interceptor); }
        @Override protected IResponseCode getHttpResponseCode() { return contract; }
        @Override protected IResponseEnvelopeParser getResponseEnvelopeParser() { return parser; }
        @Override protected IErrorHandler getErrorExceptionHandler() { return handler; }
    }
}
