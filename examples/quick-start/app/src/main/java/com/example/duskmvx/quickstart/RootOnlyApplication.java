package com.example.duskmvx.quickstart;

import android.content.Context;
import com.lzq.dawn.base.app.RootApplication;

/** Java消费者可继承JVM公开的根应用；选择此路径时在自己的Manifest指定此类。 */
public final class RootOnlyApplication extends RootApplication {
    @Override public void attachBaseContext(Context context) {
        super.attachBaseContext(context);
    }
}
