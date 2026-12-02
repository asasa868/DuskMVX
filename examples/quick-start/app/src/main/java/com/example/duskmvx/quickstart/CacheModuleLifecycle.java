package com.example.duskmvx.quickstart;

import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import com.lzq.dawn.base.app.BaseApplicationLifecycle;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import kotlin.jvm.functions.Function0;

/** 标准ServiceLoader模块；前台任务有返回值，后台准备完成由future交付给使用者。 */
public final class CacheModuleLifecycle implements BaseApplicationLifecycle {
    public static final List<String> EVENTS = new CopyOnWriteArrayList<>();
    public static volatile CompletableFuture<Void> backgroundReady = new CompletableFuture<>();
    public static volatile Application createdApplication;
    public static volatile Context attachedContext;

    @Override public void attachBaseContext(Context context) {
        if (context == null) throw new IllegalArgumentException("模块需要宿主上下文");
        EVENTS.clear();
        backgroundReady = new CompletableFuture<>();
        attachedContext = context;
        EVENTS.add("attach");
    }
    @Override public void onCreate(Application application) {
        createdApplication = application;
        EVENTS.add("create");
    }
    @Override public List<Function0<String>> initForeground() {
        List<Function0<String>> tasks = new ArrayList<>();
        tasks.add(() -> { EVENTS.add("foreground"); return "cache ready"; });
        return tasks;
    }
    @Override public void initBackground() {
        EVENTS.add("background");
        backgroundReady.complete(null);
    }
    @Override public void onLowMemory(Application application) { EVENTS.add("low-memory"); }
    @Override public void onConfigurationChanged(Configuration configuration) {
        EVENTS.add("configuration:" + configuration.fontScale);
    }
    @Override public void onTerminate(Application application) {
        EVENTS.add("terminate");
        attachedContext = null;
        createdApplication = null;
    }
}
