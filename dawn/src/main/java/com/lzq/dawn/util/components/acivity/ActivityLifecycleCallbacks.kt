package com.lzq.dawn.util.components.acivity

import android.app.Activity
import androidx.lifecycle.Lifecycle

/**
 * className :ActivityLifecycleCallbacks
 * createTime :2022/7/8 15:48
 *
 * 可继承并按需覆写回调，通过 ActivityUtils 或 DawnBridge 注册以观察生命周期。
 * 默认回调为空实现；移除注册后停止接收对应作用域的事件。
 *
 * @Author :  Lzq
 */
open class ActivityLifecycleCallbacks {
    open fun onActivityCreated(activity: Activity) { /**/
    }

    open fun onActivityStarted(activity: Activity) { /**/
    }

    open fun onActivityResumed(activity: Activity) { /**/
    }

    open fun onActivityPaused(activity: Activity) { /**/
    }

    open fun onActivityStopped(activity: Activity) { /**/
    }

    open fun onActivityDestroyed(activity: Activity) { /**/
    }

    open fun onLifecycleChanged(activity: Activity, event: Lifecycle.Event?) { /**/
    }
}
