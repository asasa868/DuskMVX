package com.example.duskmvx.catalog.completion566architecture;

import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import com.lzq.dawn.base.app.BaseApplicationLifecycle;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import kotlin.jvm.functions.Function0;

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 经测试资源服务描述符注册的模块，用静态事件列表记录代理真实分发；未编译未执行。
 */
public final class Completion566ModuleLifecycle implements BaseApplicationLifecycle {

    /** 代理与断言共享的模块事件列表；每个测试前后清空。 */
    public static final List<String> EVENTS = new CopyOnWriteArrayList<>();

    /** 清空静态事件，保证用例之间互不污染。 */
    public static void reset() {
        EVENTS.clear();
    }

    @Override
    public void attachBaseContext(Context context) {
        EVENTS.add("attach:" + (context == null ? "null" : context.getPackageName()));
    }

    @Override
    public void onCreate(Application application) {
        EVENTS.add("create:" + application.getPackageName());
    }

    @Override
    public void onTerminate(Application application) {
        EVENTS.add("terminate");
    }

    @Override
    public void onLowMemory(Application application) {
        EVENTS.add("low-memory");
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        EVENTS.add("configuration:" + newConfig.fontScale);
    }

    @Override
    public List<Function0<String>> initForeground() {
        EVENTS.add("foreground");
        return Collections.singletonList(new Function0<String>() {
            @Override
            public String invoke() {
                return "completion-566-foreground";
            }
        });
    }

    @Override
    public void initBackground() {
        EVENTS.add("background");
    }
}
