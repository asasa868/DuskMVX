/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:18
 * @version 2.1.0
 * @description: 前台服务类型声明
 *
 * 只暴露当前版本真正交付的类型，避免宿主写出系统并不存在的声明；
 * 类型值与 `android.content.pm.ServiceInfo` 的前台服务常量一一对应。
 */
package com.lzq.dusk.work.runtime

/** 后台任务使用的前台服务类型。 */
enum class DuskForegroundServiceType {
    /**
     * 数据同步类短时任务，对应系统常量 `FOREGROUND_SERVICE_TYPE_DATA_SYNC`。
     *
     * 该类型适用于下载、离线队列回放等有明确起止时间的同步动作，
     * 不适用于定位、通话、媒体播放等长时场景。
     */
    DATA_SYNC,
}
