package com.lzq.dawn.init;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.runners.model.FrameworkMethod;
import org.junit.runners.model.InitializationError;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.internal.AndroidSandbox;

/**
 * 初始化是进程级的一次性操作；每个单测使用独立类加载沙箱，避免前例的已提交状态污染后例。
 * 不向生产代码加入重置入口，也不把沙箱隔离当作 Android 多进程验证。
 */
public final class FreshInitializationTestRunner extends RobolectricTestRunner {
    private final Map<FrameworkMethod, AndroidSandbox> sandboxes = new LinkedHashMap<>();

    public FreshInitializationTestRunner(Class<?> type) throws InitializationError { super(type); }

    @Override protected synchronized AndroidSandbox getSandbox(FrameworkMethod method) {
        return sandboxes.computeIfAbsent(method, key -> {
            try { return new Factory(getTestClass().getJavaClass()).create(key); }
            catch (InitializationError failure) { throw new IllegalStateException(failure); }
        });
    }

    @Override protected AndroidSandbox getSandboxForSandboxMapping(FrameworkMethod method) {
        return getSandbox(method);
    }

    @Override protected void afterClass() {
        try { super.afterClass(); }
        finally {
            for (AndroidSandbox sandbox : sandboxes.values()) sandbox.shutdown();
            sandboxes.clear();
        }
    }

    private static final class Factory extends RobolectricTestRunner {
        Factory(Class<?> type) throws InitializationError { super(type, defaultInjector().build()); }
        AndroidSandbox create(FrameworkMethod method) { return super.getSandbox(method); }
    }
}
