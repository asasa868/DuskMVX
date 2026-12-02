package com.example.duskmvx.catalog.remaining49.notification;

import android.app.Application;

/**
 * @projectName DuskMVX
 * @author Git🤖
 * @date 2026-11-30 04:00:06
 * @version 待审草稿
 * @description 平台夹具仅隐藏用例应用的statusbar服务，供缺服务路径断言。
 */
public final class MissingStatusBarApplication extends Application {
    @Override
    public Object getSystemService(String name) {
        if ("statusbar".equals(name)) {
            return null;
        }
        return super.getSystemService(name);
    }
}
