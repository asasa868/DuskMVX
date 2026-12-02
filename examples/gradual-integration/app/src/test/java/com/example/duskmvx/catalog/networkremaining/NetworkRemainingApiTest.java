package com.example.duskmvx.catalog.networkremaining;

import android.app.Application;
import com.google.gson.Gson;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import com.lzq.dawn.DawnBridge;
import com.lzq.dawn.network.bean.DawnHttpResult;
import com.lzq.dawn.network.core.DawnResponseCall;
import com.lzq.dawn.network.core.DawnResponseJsonDeserializer;
import com.lzq.dawn.network.error.DawnErrorHandler;
import com.lzq.dawn.network.error.DawnException;
import com.lzq.dawn.network.error.IErrorHandler;
import com.lzq.dawn.network.interceptor.DawnRequestInterceptor;
import com.lzq.dawn.util.log.LogUtils;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import okhttp3.Connection;
import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.ResponseBody;
import okio.Buffer;
import okio.BufferedSource;
import okio.Timeout;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

import static org.junit.Assert.*;

/**
 * External Java consumer for the precise public 1.0.0 JVM contracts.
 * No reflection, same-package access, production sources, socket, or device is used.
 * Compile and runtime evidence is recorded separately from these consumer assertions.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
public final class NetworkRemainingApiTest {
    @Test
    public void specificCallConstructionAndExecuteKeepTypedDataAndRawResponse() throws IOException {
        Response<String> original = Response.success("owned-value", rawResponse(202, "Accepted"));
        ScriptedCall<String> delegate = new ScriptedCall<>(original);
        List<DawnException> errors = new ArrayList<>();
        DawnResponseCall<String> call = new DawnResponseCall<>(delegate, errors::add);

        Response<DawnHttpResult<String>> actual = call.execute();

        assertTrue(actual.body() instanceof DawnHttpResult.Success);
        assertEquals("owned-value", ((DawnHttpResult.Success<?>) actual.body()).getData());
        assertEquals(202, actual.code());
        assertSame(original.raw(), actual.raw());
        assertSame(original, actual.body().getHttpResponse());
        assertEquals("raw-owned", actual.headers().get("X-Owned"));
        assertEquals(1, delegate.executeCount);
        assertTrue(errors.isEmpty());
    }

    @Test
    public void specificCancelAndCanceledStateDelegateWithoutExecuting() {
        ScriptedCall<String> delegate = new ScriptedCall<>(Response.success("unused"));
        DawnResponseCall<String> call = new DawnResponseCall<>(delegate, null);
        assertFalse(call.isCanceled());
        assertFalse(call.isExecuted());

        call.cancel();

        assertTrue(call.isCanceled());
        assertTrue(delegate.canceled);
        assertEquals(1, delegate.cancelCount);
        assertFalse(call.isExecuted());
        assertEquals(0, delegate.executeCount);
    }

    @Test
    public void specificExecutedStateChangesOnlyWhenDelegateExecutes() throws IOException {
        ScriptedCall<String> delegate = new ScriptedCall<>(Response.success("executed"));
        DawnResponseCall<String> call = new DawnResponseCall<>(delegate, null);
        assertFalse(call.isExecuted());

        call.execute();

        assertTrue(call.isExecuted());
        assertEquals(1, delegate.executeCount);
        assertFalse(call.isCanceled());
    }

    @Test
    public void specificCloneKeepsAnIndependentExecutionAndCancellationState() throws IOException {
        ScriptedCall<String> delegate = new ScriptedCall<>(Response.success("cloned-value"));
        DawnResponseCall<String> original = new DawnResponseCall<>(delegate, null);
        original.execute();

        DawnResponseCall<String> cloned = original.clone();

        assertNotSame(original, cloned);
        assertEquals(1, delegate.cloneCount);
        assertNotSame(delegate, delegate.lastClone);
        assertTrue(original.isExecuted());
        assertFalse(cloned.isExecuted());
        original.cancel();
        assertTrue(original.isCanceled());
        assertFalse(cloned.isCanceled());
        Response<DawnHttpResult<String>> result = cloned.execute();
        assertEquals("cloned-value", ((DawnHttpResult.Success<?>) result.body()).getData());
        assertTrue(cloned.isExecuted());
        assertEquals(1, delegate.lastClone.executeCount);
    }

    @Test
    public void specificRequestReturnsTheExactDelegateRequest() {
        ScriptedCall<String> delegate = new ScriptedCall<>(Response.success("request"));
        DawnResponseCall<String> call = new DawnResponseCall<>(delegate, null);

        Request actual = call.request();

        assertSame(delegate.ownedRequest, actual);
        assertEquals("https://owned.example.test/item?fixed=7", actual.url().toString());
        assertEquals("GET", actual.method());
        assertFalse(call.isExecuted());
    }

    @Test
    public void specificTimeoutReturnsTheExactConfiguredDelegateTimeout() {
        ScriptedCall<String> delegate = new ScriptedCall<>(Response.success("timeout"));
        delegate.ownedTimeout.timeout(175, TimeUnit.MILLISECONDS);
        DawnResponseCall<String> call = new DawnResponseCall<>(delegate, null);

        Timeout actual = call.timeout();

        assertSame(delegate.ownedTimeout, actual);
        assertEquals(175000000L, actual.timeoutNanos());
        assertFalse(call.isExecuted());
    }

    @Test
    public void specificEnqueueDeliversOneTypedResponseAndIgnoresDuplicateTerminalSignals() {
        Response<String> response = Response.success("queued-value", rawResponse(201, "Created"));
        ScriptedCall<String> delegate = new ScriptedCall<>(response);
        DawnResponseCall<String> call = new DawnResponseCall<>(delegate, null);
        RecordingCallback<String> callback = new RecordingCallback<>();

        call.enqueue(callback);
        assertTrue(call.isExecuted());
        assertEquals(0, callback.responses);
        delegate.respond(response);
        delegate.fail(new IOException("duplicate terminal"));

        assertEquals(1, callback.responses);
        assertEquals(0, callback.failures);
        assertSame(call, callback.lastCall);
        assertEquals("queued-value", ((DawnHttpResult.Success<?>) callback.response.body()).getData());
        assertSame(response, callback.response.body().getHttpResponse());
        assertNull(callback.failure);
    }

    /** 受控 503 响应经调用适配器映射为失败结果，同时保留原始响应并回调业务异常 code。 */
    @Test
    public void specificEnqueueMapsHttpFailureAndKeepsItsRawResponse() {
        MemoryBody errorBody = new MemoryBody("fixed service failure");
        Response<String> response = Response.error(errorBody, rawResponse(503, "Unavailable"));
        ScriptedCall<String> delegate = new ScriptedCall<>(response);
        List<DawnException> errors = new ArrayList<>();
        DawnResponseCall<String> call = new DawnResponseCall<>(delegate, errors::add);
        RecordingCallback<String> callback = new RecordingCallback<>();
        try {
            call.enqueue(callback);
            delegate.respond(response);

            assertEquals(1, callback.responses);
            assertEquals(0, callback.failures);
            DawnHttpResult.Failure<?> failure = (DawnHttpResult.Failure<?>) callback.response.body();
            assertEquals(503, failure.getCode());
            assertEquals("Unavailable", failure.getMessage());
            assertSame(response, failure.getHttpResponse());
            assertSame(errorBody, failure.getHttpResponse().errorBody());
            assertEquals(1, errors.size());
            assertEquals(503, errors.get(0).getCode());
        } finally {
            errorBody.close();
        }
    }

    @Test
    public void specificEnqueueKeepsCancellationOnTheFailureChannel() {
        Response<String> response = Response.success("must-not-be-delivered");
        ScriptedCall<String> delegate = new ScriptedCall<>(response);
        List<DawnException> errors = new ArrayList<>();
        DawnResponseCall<String> call = new DawnResponseCall<>(delegate, errors::add);
        RecordingCallback<String> callback = new RecordingCallback<>();

        call.enqueue(callback);
        call.cancel();
        delegate.respond(response);

        assertEquals(0, callback.responses);
        assertEquals(1, callback.failures);
        assertTrue(callback.failure instanceof IOException);
        assertEquals("Canceled", callback.failure.getMessage());
        assertSame(call, callback.lastCall);
        assertTrue(errors.isEmpty());
    }

    @Test
    public void specificEnqueueNotifiesAnOriginalBusinessExceptionOnlyOnce() {
        ScriptedCall<String> delegate = new ScriptedCall<>(Response.success("unused"));
        List<DawnException> errors = new ArrayList<>();
        DawnResponseCall<String> call = new DawnResponseCall<>(delegate, errors::add);
        DawnException businessFailure = new DawnException(401, "fixed-denied");
        RecordingCallback<String> callback = new RecordingCallback<>();

        call.enqueue(callback);
        delegate.fail(businessFailure);
        delegate.fail(businessFailure);

        assertEquals(1, callback.responses);
        assertEquals(0, callback.failures);
        DawnHttpResult.Failure<?> failure = (DawnHttpResult.Failure<?>) callback.response.body();
        assertEquals(1200, failure.getCode());
        assertEquals("fixed-denied", failure.getMessage());
        assertEquals(1, errors.size());
        assertSame(businessFailure, errors.get(0));
    }

    @Test
    public void rawHttpResponsePropertySupportsItsPublicJavaGetterAndSetter() {
        DawnHttpResult<String> value = new DawnHttpResult.Success<>("property-value");
        Response<String> response = Response.success("source-value", rawResponse(202, "Accepted"));
        assertNull(value.getHttpResponse());

        value.setHttpResponse$dawn(response);

        assertSame(response, value.getHttpResponse());
        assertEquals(202, value.getHttpResponse().code());
        assertEquals("raw-owned", value.getHttpResponse().headers().get("X-Owned"));
        value.setHttpResponse$dawn(null);
        assertNull(value.getHttpResponse());
    }

    @Test
    public void deserializerConstructsAndDelegatesTheExactPayloadTypeAndJson() {
        DawnResponseJsonDeserializer<Payload> deserializer = new DawnResponseJsonDeserializer<>();
        JsonElement json = new Gson().fromJson("{\"id\":23,\"label\":\"direct-owned\"}", JsonElement.class);
        Type wrappedType = new TypeToken<DawnHttpResult<Payload>>() { }.getType();
        RecordingContext context = new RecordingContext();

        Payload actual = deserializer.deserialize(json, wrappedType, context);

        assertEquals(23, actual.id);
        assertEquals("direct-owned", actual.label);
        assertEquals(1, context.calls);
        assertSame(json, context.json);
        assertEquals(Payload.class, context.type);
    }

    @Test
    public void deserializerRejectsNonParameterizedAndNullTypesBeforeDelegation() {
        DawnResponseJsonDeserializer<Object> deserializer = new DawnResponseJsonDeserializer<>();
        JsonElement json = new Gson().fromJson("{}", JsonElement.class);
        RecordingContext context = new RecordingContext();

        DawnException rawFailure = assertThrows(DawnException.class,
                () -> deserializer.deserialize(json, String.class, context));
        DawnException nullFailure = assertThrows(DawnException.class,
                () -> deserializer.deserialize(json, null, context));

        assertEquals(10002, rawFailure.getCode());
        assertEquals("Type must be parameterized", rawFailure.getMessage());
        assertEquals(10002, nullFailure.getCode());
        assertEquals("Type must be parameterized", nullFailure.getMessage());
        assertEquals(0, context.calls);
    }

    @Test
    public void requestInterceptorConstructsAndAddsEveryFixedHeaderWithoutLosingTheRequest() throws IOException {
        Request original = new Request.Builder().url("https://owned.example.test/intercept")
                .header("X-Owned", "preserved-value").build();
        RecordingChain chain = new RecordingChain(original);
        DawnRequestInterceptor interceptor = new DawnRequestInterceptor();

        okhttp3.Response actual = interceptor.intercept(chain);

        try {
            assertSame(chain.response, actual);
            assertEquals(1, chain.proceedCount);
            assertEquals("max-age=0", chain.proceeded.header("Cache-Control"));
            assertEquals("1", chain.proceeded.header("Upgrade-Insecure-Requests"));
            assertEquals("Android", chain.proceeded.header("X-Platform"));
            assertEquals("Keep-Alive", chain.proceeded.header("Connection"));
            assertEquals("preserved-value", chain.proceeded.header("X-Owned"));
            assertEquals("https://owned.example.test/intercept", chain.proceeded.url().toString());
            assertEquals("GET", chain.proceeded.method());
            assertNull(original.header("X-Platform"));
        } finally {
            actual.close();
        }
    }

    @Test
    public void defaultErrorHandlerConstructsAndWritesTheFixedBusinessCodeAndMessage() {
        Application app = RuntimeEnvironment.getApplication();
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        List<String> messages = new ArrayList<>();
        LogUtils.Config config = null;
        try {
            DawnBridge.INSTANCE.init(app, true);
            config = new LogUtils.Config().setGlobalTag("network-remaining-owned")
                    .setLogHeadSwitch(false).setBorderSwitch(false).setSingleTagSwitch(false)
                    .setConsoleSwitch(true).setLog2FileSwitch(false).setConsoleFilter(3)
                    .setOnConsoleOutputListener((type, tag, content) -> messages.add(content));
            LogUtils.INSTANCE.init$dawn(config);
            config.setLogSwitch(true);
            DawnErrorHandler handler = new DawnErrorHandler();

            handler.handleError(new DawnException(451, "owned-denied"));

            assertEquals(Collections.singletonList("DawnErrorHandler---handleError:code:451 message:owned-denied"), messages);
            messages.clear();
            handler.handleError(new DawnException(498, "owned-second"));
            assertEquals(Collections.singletonList("DawnErrorHandler---handleError:code:498 message:owned-second"), messages);
        } finally {
            try {
                if (config != null) config.setOnConsoleOutputListener(null);
                LogUtils.INSTANCE.init$dawn();
            } finally {
                Thread.setDefaultUncaughtExceptionHandler(previous);
            }
        }
    }

    private static okhttp3.Response rawResponse(int code, String message) {
        return new okhttp3.Response.Builder().request(new Request.Builder()
                .url("https://owned.example.test/item?fixed=7").build())
                .protocol(Protocol.HTTP_1_1).code(code).message(message)
                .header("X-Owned", "raw-owned").body(new MemoryBody("")).build();
    }

    private static final class ScriptedCall<T> implements Call<T> {
        final Request ownedRequest = new Request.Builder().url("https://owned.example.test/item?fixed=7").build();
        final Timeout ownedTimeout = new Timeout();
        final Response<T> response;
        Callback<T> callback;
        boolean canceled;
        boolean executed;
        int executeCount;
        int cancelCount;
        int cloneCount;
        ScriptedCall<T> lastClone;

        ScriptedCall(Response<T> response) { this.response = response; }
        @Override public Response<T> execute() throws IOException {
            executed = true; executeCount++;
            if (canceled) throw new IOException("scripted canceled");
            return response;
        }
        @Override public void enqueue(Callback<T> callback) { executed = true; this.callback = callback; }
        void respond(Response<T> value) {
            if (callback == null) throw new AssertionError("enqueue must precede scripted response");
            callback.onResponse(this, value);
        }
        void fail(Throwable failure) {
            if (callback == null) throw new AssertionError("enqueue must precede scripted failure");
            callback.onFailure(this, failure);
        }
        @Override public boolean isExecuted() { return executed; }
        @Override public void cancel() { canceled = true; cancelCount++; }
        @Override public boolean isCanceled() { return canceled; }
        @Override public ScriptedCall<T> clone() {
            cloneCount++; lastClone = new ScriptedCall<>(response); return lastClone;
        }
        @Override public Request request() { return ownedRequest; }
        @Override public Timeout timeout() { return ownedTimeout; }
    }

    private static final class RecordingCallback<T> implements Callback<DawnHttpResult<T>> {
        int responses;
        int failures;
        Call<DawnHttpResult<T>> lastCall;
        Response<DawnHttpResult<T>> response;
        Throwable failure;
        @Override public void onResponse(Call<DawnHttpResult<T>> call, Response<DawnHttpResult<T>> response) {
            responses++; lastCall = call; this.response = response;
        }
        @Override public void onFailure(Call<DawnHttpResult<T>> call, Throwable failure) {
            failures++; lastCall = call; this.failure = failure;
        }
    }

    private static final class Payload { int id; String label; }

    private static final class RecordingContext implements JsonDeserializationContext {
        int calls;
        JsonElement json;
        Type type;
        @Override public <T> T deserialize(JsonElement json, Type typeOfT) throws JsonParseException {
            calls++; this.json = json; this.type = typeOfT;
            return new Gson().fromJson(json, typeOfT);
        }
    }

    private static final class MemoryBody extends ResponseBody {
        private final byte[] bytes;
        private final Buffer buffer;
        MemoryBody(String content) {
            bytes = content.getBytes(StandardCharsets.UTF_8); buffer = new Buffer().write(bytes);
        }
        @Override public MediaType contentType() { return null; }
        @Override public long contentLength() { return bytes.length; }
        @Override public BufferedSource source() { return buffer; }
    }

    /** Every unneeded method fails visibly; intercept never opens a socket. */
    private static final class RecordingChain implements Interceptor.Chain {
        final Request original;
        final okhttp3.Response response;
        Request proceeded;
        int proceedCount;
        RecordingChain(Request request) {
            original = request;
            response = new okhttp3.Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(200).message("owned-ok").body(new MemoryBody("owned-response")).build();
        }
        @Override public Request request() { return original; }
        @Override public okhttp3.EventListener getEventListener() { return okhttp3.EventListener.NONE; }
        @Override public okhttp3.Response proceed(Request request) { proceeded = request; proceedCount++; return response; }
        @Override public Connection connection() { return null; }
        @Override public okhttp3.Call call() { throw new AssertionError("interceptor must not request a network call"); }
        @Override public int connectTimeoutMillis() { return 1000; }
        @Override public Interceptor.Chain withConnectTimeout(int timeout, TimeUnit unit) { return this; }
        @Override public int readTimeoutMillis() { return 1000; }
        @Override public Interceptor.Chain withReadTimeout(int timeout, TimeUnit unit) { return this; }
        @Override public int writeTimeoutMillis() { return 1000; }
        @Override public Interceptor.Chain withWriteTimeout(int timeout, TimeUnit unit) { return this; }
        // Resolved OkHttp 5.5.1 adds chain configuration methods. This fixture
        // records request/proceed only; unexpected configuration access fails visibly.
        @Override public boolean getFollowSslRedirects() { throw new AssertionError("Unexpected chain configuration: getFollowSslRedirects"); }
        @Override public boolean getFollowRedirects() { throw new AssertionError("Unexpected chain configuration: getFollowRedirects"); }
        @Override public okhttp3.Dns getDns() { throw new AssertionError("Unexpected chain configuration: getDns"); }
        @Override public okhttp3.Interceptor.Chain withDns(okhttp3.Dns arg0) { throw new AssertionError("Unexpected chain configuration: withDns"); }
        @Override public javax.net.SocketFactory getSocketFactory() { throw new AssertionError("Unexpected chain configuration: getSocketFactory"); }
        @Override public okhttp3.Interceptor.Chain withSocketFactory(javax.net.SocketFactory arg0) { throw new AssertionError("Unexpected chain configuration: withSocketFactory"); }
        @Override public boolean getRetryOnConnectionFailure() { throw new AssertionError("Unexpected chain configuration: getRetryOnConnectionFailure"); }
        @Override public okhttp3.Interceptor.Chain withRetryOnConnectionFailure(boolean arg0) { throw new AssertionError("Unexpected chain configuration: withRetryOnConnectionFailure"); }
        @Override public okhttp3.Authenticator getAuthenticator() { throw new AssertionError("Unexpected chain configuration: getAuthenticator"); }
        @Override public okhttp3.Interceptor.Chain withAuthenticator(okhttp3.Authenticator arg0) { throw new AssertionError("Unexpected chain configuration: withAuthenticator"); }
        @Override public okhttp3.CookieJar getCookieJar() { throw new AssertionError("Unexpected chain configuration: getCookieJar"); }
        @Override public okhttp3.Interceptor.Chain withCookieJar(okhttp3.CookieJar arg0) { throw new AssertionError("Unexpected chain configuration: withCookieJar"); }
        @Override public okhttp3.Cache getCache() { throw new AssertionError("Unexpected chain configuration: getCache"); }
        @Override public okhttp3.Interceptor.Chain withCache(okhttp3.Cache arg0) { throw new AssertionError("Unexpected chain configuration: withCache"); }
        @Override public java.net.Proxy getProxy() { throw new AssertionError("Unexpected chain configuration: getProxy"); }
        @Override public okhttp3.Interceptor.Chain withProxy(java.net.Proxy arg0) { throw new AssertionError("Unexpected chain configuration: withProxy"); }
        @Override public java.net.ProxySelector getProxySelector() { throw new AssertionError("Unexpected chain configuration: getProxySelector"); }
        @Override public okhttp3.Interceptor.Chain withProxySelector(java.net.ProxySelector arg0) { throw new AssertionError("Unexpected chain configuration: withProxySelector"); }
        @Override public okhttp3.Authenticator getProxyAuthenticator() { throw new AssertionError("Unexpected chain configuration: getProxyAuthenticator"); }
        @Override public okhttp3.Interceptor.Chain withProxyAuthenticator(okhttp3.Authenticator arg0) { throw new AssertionError("Unexpected chain configuration: withProxyAuthenticator"); }
        @Override public javax.net.ssl.SSLSocketFactory getSslSocketFactoryOrNull() { throw new AssertionError("Unexpected chain configuration: getSslSocketFactoryOrNull"); }
        @Override public okhttp3.Interceptor.Chain withSslSocketFactory(javax.net.ssl.SSLSocketFactory arg0, javax.net.ssl.X509TrustManager arg1) { throw new AssertionError("Unexpected chain configuration: withSslSocketFactory"); }
        @Override public javax.net.ssl.X509TrustManager getX509TrustManagerOrNull() { throw new AssertionError("Unexpected chain configuration: getX509TrustManagerOrNull"); }
        @Override public javax.net.ssl.HostnameVerifier getHostnameVerifier() { throw new AssertionError("Unexpected chain configuration: getHostnameVerifier"); }
        @Override public okhttp3.Interceptor.Chain withHostnameVerifier(javax.net.ssl.HostnameVerifier arg0) { throw new AssertionError("Unexpected chain configuration: withHostnameVerifier"); }
        @Override public okhttp3.CertificatePinner getCertificatePinner() { throw new AssertionError("Unexpected chain configuration: getCertificatePinner"); }
        @Override public okhttp3.Interceptor.Chain withCertificatePinner(okhttp3.CertificatePinner arg0) { throw new AssertionError("Unexpected chain configuration: withCertificatePinner"); }
        @Override public okhttp3.ConnectionPool getConnectionPool() { throw new AssertionError("Unexpected chain configuration: getConnectionPool"); }
        @Override public okhttp3.Interceptor.Chain withConnectionPool(okhttp3.ConnectionPool arg0) { throw new AssertionError("Unexpected chain configuration: withConnectionPool"); }

    }
}
