/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:18
 * @version 2.1.0
 * @description: 后台能力异常
 *
 * 统一表达「插件未安装」「参数非法」「下载失败」「处理器缺失」等可恢复错误，
 * 继承 [IllegalStateException] 以便宿主按状态错误统一兜底。
 */
package com.lzq.dusk.work.runtime

/**
 * 后台能力相关错误。
 *
 * @param message 面向开发者的中文说明，可直接进入日志。
 * @param cause 底层原因，可能为空。
 */
class DuskWorkException(
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause)
