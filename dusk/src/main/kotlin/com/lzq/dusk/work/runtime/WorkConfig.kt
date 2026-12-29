/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:18
 * @version 2.1.0
 * @description: 后台能力配置与冻结选项
 *
 * 配置只在插件安装期读取一次并冻结为 [DuskWorkOptions]，安装动作不创建
 * `WorkManager`、不建通知渠道、不起线程，保证冷启动零后台初始化。
 */
package com.lzq.dusk.work.runtime

import com.lzq.dusk.core.i18n.DuskErrorText
import okhttp3.OkHttpClient

/**
 * 后台能力配置。
 *
 * 宿主在 `DuskMVX.initialize` 的配置块里通过 `install(WorkPlugin) { ... }` 微调；
 * 未显式赋值的项使用下面的安全默认值。
 */
class WorkConfig {
    /** 是否启用后台能力，关闭后插件不登记运行时，门面调用会抛出 [DuskWorkException]。 */
    var enabled: Boolean = true

    /** 进度通知所属的通知渠道标识。 */
    var notificationChannelId: String = DEFAULT_NOTIFICATION_CHANNEL_ID

    private var explicitNotificationChannelName: String? = null

    /** 进度通知所属的通知渠道名称；未显式设置时按当前语言解析默认文案。 */
    var notificationChannelName: String
        get() = explicitNotificationChannelName
            ?: DuskErrorText.resolveKey("dusk_text_work_background_tasks")
        set(value) {
            explicitNotificationChannelName = value
        }

    /** 进度通知的小图标资源，默认使用系统下载图标兜底。 */
    var smallIcon: Int = android.R.drawable.stat_sys_download

    /** 是否把下载进度展示为前台服务通知。 */
    var progressNotificationEnabled: Boolean = true

    /** 单个下载在首次尝试之后允许的最大重试次数。 */
    var maxDownloadRetries: Int = DEFAULT_MAX_DOWNLOAD_RETRIES

    /** 单个离线操作的累计尝试次数上限（含首次）。 */
    var operationMaxAttempts: Int = DEFAULT_OPERATION_MAX_ATTEMPTS

    /** 前台服务类型，当前只支持数据同步。 */
    var foregroundServiceType: DuskForegroundServiceType = DuskForegroundServiceType.DATA_SYNC

    /**
     * 下载使用的 OkHttp 客户端工厂，为空时复用网络插件登记的单例客户端。
     *
     * 工厂只在真正开始下载时调用一次，安装期不创建连接池或线程；
     * 框架会在此基础上用 `newBuilder()` 覆盖下载专用超时。
     */
    var clientProvider: (() -> OkHttpClient)? = null

    /** 冻结为不可变选项，参数非法时在安装期直接失败。 */
    internal fun snapshot(): DuskWorkOptions {
        require(notificationChannelId.isNotBlank()) {
            DuskErrorText.resolveKey("dusk_error_notification_channel_id_required")
        }
        require(notificationChannelName.isNotBlank()) {
            DuskErrorText.resolveKey("dusk_error_notification_channel_name_required")
        }
        require(maxDownloadRetries in 0..MAX_DOWNLOAD_RETRIES_LIMIT) {
            DuskErrorText.resolveKey(
                "dusk_error_work_max_download_retries_range",
                MAX_DOWNLOAD_RETRIES_LIMIT,
                maxDownloadRetries,
            )
        }
        require(operationMaxAttempts in 1..MAX_OPERATION_ATTEMPTS_LIMIT) {
            DuskErrorText.resolveKey(
                "dusk_error_work_operation_max_attempts_range",
                MAX_OPERATION_ATTEMPTS_LIMIT,
                operationMaxAttempts,
            )
        }
        return DuskWorkOptions(
            enabled = enabled,
            notificationChannelId = notificationChannelId,
            explicitNotificationChannelName = explicitNotificationChannelName,
            smallIcon = smallIcon,
            progressNotificationEnabled = progressNotificationEnabled,
            maxDownloadRetries = maxDownloadRetries,
            operationMaxAttempts = operationMaxAttempts,
            foregroundServiceType = foregroundServiceType,
            clientProvider = clientProvider,
        )
    }
}

/**
 * 冻结后的后台能力选项。
 *
 * 字段语义与 [WorkConfig] 一致，构造后不可变，运行期只读。
 */
internal class DuskWorkOptions(
    val enabled: Boolean,
    val notificationChannelId: String,
    private val explicitNotificationChannelName: String?,
    val smallIcon: Int,
    val progressNotificationEnabled: Boolean,
    val maxDownloadRetries: Int,
    val operationMaxAttempts: Int,
    val foregroundServiceType: DuskForegroundServiceType,
    val clientProvider: (() -> OkHttpClient)?,
) {
    /** 进度通知所属的通知渠道名称；未显式设置时按当前语言解析默认文案。 */
    val notificationChannelName: String
        get() = explicitNotificationChannelName
            ?: DuskErrorText.resolveKey("dusk_text_work_background_tasks")
}

/** 默认通知渠道标识。 */
internal const val DEFAULT_NOTIFICATION_CHANNEL_ID: String = "dusk_work"

/** 默认下载重试次数。 */
internal const val DEFAULT_MAX_DOWNLOAD_RETRIES: Int = 3

/** 默认离线操作尝试次数。 */
internal const val DEFAULT_OPERATION_MAX_ATTEMPTS: Int = 3

/** 下载重试次数上限，避免宿主写出无限重试导致电量与流量失控。 */
private const val MAX_DOWNLOAD_RETRIES_LIMIT: Int = 10

/** 离线操作尝试次数上限。 */
private const val MAX_OPERATION_ATTEMPTS_LIMIT: Int = 10
