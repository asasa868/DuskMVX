/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 18:47
 * @version 2.1.0
 * @description: 应用内更新统一异常
 *
 * 更新链路上的失败都以本异常抛出，宿主按 [DuskUpdateError] 区分提示文案与重试策略，
 * 不需要解析异常消息文本。
 */
package com.lzq.dusk.core.update

/** 更新流程的失败原因。 */
enum class DuskUpdateError {
    /** SHA-256 不匹配、安装包大小不符、安装包无法解析或更新信息不合法。 */
    VERIFICATION_FAILED,

    /** 安装包包名与当前应用不一致。 */
    PACKAGE_MISMATCH,

    /** 安装包版本号低于更新信息声明的版本号。 */
    VERSION_TOO_LOW,

    /** 系统没有可处理 APK 安装的应用。 */
    INSTALLER_MISSING,

    /** 下载、连接或落盘失败。 */
    DOWNLOAD_FAILED,
}

/**
 * 更新流程的统一异常。
 *
 * @property reason 失败原因分类，宿主可据此决定提示文案与是否重试。
 * @param message 面向开发者的中文说明，不包含凭据等敏感信息。
 * @param cause 原始异常，便于诊断。
 */
class DuskUpdateException(
    val reason: DuskUpdateError,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
