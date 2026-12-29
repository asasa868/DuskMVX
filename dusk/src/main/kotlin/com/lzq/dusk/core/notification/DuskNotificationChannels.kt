/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13 06:10
 * @version 2.4.0
 * @description: 通知渠道与分组管理
 *
 * 系统规定渠道重要性在创建后不可修改：`ensure` 只创建、不覆盖既有渠道，
 * 请求值与既有值不一致时返回 [DuskChannelOutcome.IMPORTANCE_LOWERED]。
 * 注意 API 26+ 会记住被删除的渠道：用同一 id 重建时系统可能恢复旧设置，
 * 因此删除重建不保证提升重要性；需要可靠升级时应改用新的渠道 id。
 */
package com.lzq.dusk.core.notification

import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.media.AudioAttributes
import androidx.annotation.AnyThread
import androidx.core.net.toUri
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorText

/** 通知渠道重要性，与系统 `NotificationManager.IMPORTANCE_*` 一一对应。 */
enum class DuskNotificationImportance { NONE, MIN, LOW, DEFAULT, HIGH }

/**
 * 渠道声明。
 *
 * @param id 渠道标识，创建后不可改。
 * @param name 展示在系统通知设置页的渠道名称。
 * @param importance 重要性，创建后系统不允许修改。
 * @param description 渠道用途说明。
 * @param groupId 所属分组标识；分组需先经 [DuskNotificationChannels.createGroup] 创建。
 * @param soundUri 提示音 Uri，空值表示系统默认。
 * @param vibration 是否震动。
 * @param lights 是否使用呼吸灯。
 */
data class DuskNotificationChannelSpec(
    val id: String,
    val name: String,
    val importance: DuskNotificationImportance,
    val description: String? = null,
    val groupId: String? = null,
    val soundUri: String? = null,
    val vibration: Boolean = true,
    val lights: Boolean = false,
) {
    init {
        require(id.isNotBlank()) {
            DuskErrorText.resolveKey("dusk_error_notification_channel_id_required")
        }
        require(name.isNotBlank()) {
            DuskErrorText.resolveKey("dusk_error_notification_channel_name_required")
        }
        require(soundUri == null || soundUri.isNotBlank()) {
            DuskErrorText.resolveKey("dusk_error_notification_sound_uri_required")
        }
    }
}

/** `ensure` 的结果。 */
enum class DuskChannelOutcome {
    /** 本次新建。 */
    CREATED,

    /** 渠道已存在且重要性一致。 */
    EXISTS,

    /** 渠道已存在但重要性不一致；系统不允许修改，需要删除后重建。 */
    IMPORTANCE_LOWERED,
}

/** 渠道的只读快照。 */
data class DuskNotificationChannelSnapshot(val id: String, val importance: Int, val groupId: String?)

/** 内置默认渠道分类。 */
enum class DuskDefaultChannel { CALL, MESSAGE, MEDIA, DOWNLOAD }

/**
 * 通知渠道管理入口。
 *
 * 全部方法依赖已装配的应用上下文（`Core` 插件安装后可用）；
 * 业务通知本身仍由宿主发送，本入口只负责渠道与分组这类系统资源。
 */
@AnyThread
object DuskNotificationChannels {
    /**
     * 内置默认渠道定义，宿主可原样使用，也可按需覆写后自行创建。
     *
     * 每次访问按当前语言解析名称与说明，避免静态初始化早于应用上下文或语言切换后冻结旧文案。
     */
    val defaults: Map<DuskDefaultChannel, DuskNotificationChannelSpec>
        get() = mapOf(
            /** 内置通话渠道：来电与通话状态。 */
            DuskDefaultChannel.CALL to DuskNotificationChannelSpec(
                id = "dusk_call",
                name = DuskErrorText.resolveKey("dusk_text_notification_calls"),
                importance = DuskNotificationImportance.HIGH,
                description = DuskErrorText.resolveKey("dusk_text_notification_incoming_call_status_alerts"),
            ),
            /** 内置消息渠道：即时消息。 */
            DuskDefaultChannel.MESSAGE to DuskNotificationChannelSpec(
                id = "dusk_message",
                name = DuskErrorText.resolveKey("dusk_text_notification_messages"),
                importance = DuskNotificationImportance.HIGH,
                description = DuskErrorText.resolveKey("dusk_text_channel_messages_description"),
            ),
            /** 内置媒体渠道：播放控制。 */
            DuskDefaultChannel.MEDIA to DuskNotificationChannelSpec(
                id = "dusk_media",
                name = DuskErrorText.resolveKey("dusk_text_notification_media_playback"),
                importance = DuskNotificationImportance.LOW,
                description = DuskErrorText.resolveKey("dusk_text_notification_audio_video_playback_controls"),
            ),
            /** 内置下载渠道：下载与离线任务进度。 */
            DuskDefaultChannel.DOWNLOAD to DuskNotificationChannelSpec(
                id = "dusk_download",
                name = DuskErrorText.resolveKey("dusk_text_notification_downloads"),
                importance = DuskNotificationImportance.LOW,
                description = DuskErrorText.resolveKey("dusk_text_notification_download_offline_task_progress_alerts"),
            ),
        )

    /**
     * 确保渠道存在。
     *
     * 重要性与分组不覆盖既有渠道设置：重要性一致时仅在名称或说明变化的情况下同步文案，
     * 返回 [DuskChannelOutcome.EXISTS]；不一致返回
     * [DuskChannelOutcome.IMPORTANCE_LOWERED]。创建后以系统实际保存的重要性为准：
     * API 26+ 可能恢复同 id 已删除渠道的旧设置，此时同样返回 [DuskChannelOutcome.IMPORTANCE_LOWERED]。
     */
    fun ensure(spec: DuskNotificationChannelSpec): DuskChannelOutcome {
        val manager = manager()
        val existing = manager.getNotificationChannel(spec.id)
        if (existing != null) {
            if (existing.importance != spec.importance.toPlatform()) {
                return DuskChannelOutcome.IMPORTANCE_LOWERED
            }
            if (existing.name != spec.name || existing.description != spec.description) {
                manager.createNotificationChannel(existing.copyWithText(spec))
            }
            return DuskChannelOutcome.EXISTS
        }
        val channel = NotificationChannel(spec.id, spec.name, spec.importance.toPlatform()).apply {
            description = spec.description
            group = spec.groupId
            enableVibration(spec.vibration)
            enableLights(spec.lights)
            if (spec.soundUri != null) {
                setSound(spec.soundUri.toUri(), NOTIFICATION_AUDIO_ATTRIBUTES)
            }
        }
        manager.createNotificationChannel(channel)
        // 以系统实际保存的重要性为准：可能恢复同 id 已删除渠道的旧设置。
        val created = manager.getNotificationChannel(spec.id)
        return if (created?.importance == spec.importance.toPlatform()) {
            DuskChannelOutcome.CREATED
        } else {
            DuskChannelOutcome.IMPORTANCE_LOWERED
        }
    }

    /** 创建全部内置默认渠道；幂等，重复调用不会修改既有渠道。 */
    fun ensureDefaults() = defaults.values.forEach(::ensure)

    /** 查询渠道快照，不存在时返回空值。 */
    fun find(id: String): DuskNotificationChannelSnapshot? =
        manager().getNotificationChannel(id)?.let { channel ->
            DuskNotificationChannelSnapshot(channel.id, channel.importance, channel.group)
        }

    /** 删除渠道；用户在该渠道上的历史设置与选择会一并清除。 */
    fun delete(id: String) = manager().deleteNotificationChannel(id)

    /** 创建分组，供渠道按业务聚合展示。 */
    fun createGroup(id: String, name: String) {
        require(id.isNotBlank()) {
            DuskErrorText.resolveKey("dusk_error_notification_group_id_required")
        }
        require(name.isNotBlank()) {
            DuskErrorText.resolveKey("dusk_error_notification_group_name_required")
        }
        manager().createNotificationChannelGroup(NotificationChannelGroup(id, name))
    }

    /** 删除分组；分组下的渠道本身不会被删除。 */
    fun deleteGroup(id: String) = manager().deleteNotificationChannelGroup(id)

    private fun manager(): NotificationManager {
        val context = DuskContainer.current().application
            ?: throw IllegalStateException(
                DuskErrorText.resolveKey("dusk_error_notification_core_not_initialized"),
            )
        return context.getSystemService(NotificationManager::class.java)
            ?: throw IllegalStateException(
                DuskErrorText.resolveKey(context, "dusk_error_notification_channels_unsupported"),
            )
    }
}

/** 仅同步渠道名称与说明，保留系统保存的重要性、分组、提示音与震动设置。 */
private fun NotificationChannel.copyWithText(spec: DuskNotificationChannelSpec): NotificationChannel =
    NotificationChannel(id, spec.name, importance).apply {
        description = spec.description
        group = this@copyWithText.group
        enableVibration(this@copyWithText.shouldVibrate())
        enableLights(this@copyWithText.shouldShowLights())
        setSound(this@copyWithText.sound, this@copyWithText.audioAttributes)
    }

/** 框架重要性映射为系统常量。 */
internal fun DuskNotificationImportance.toPlatform(): Int = when (this) {
    DuskNotificationImportance.NONE -> NotificationManager.IMPORTANCE_NONE
    DuskNotificationImportance.MIN -> NotificationManager.IMPORTANCE_MIN
    DuskNotificationImportance.LOW -> NotificationManager.IMPORTANCE_LOW
    DuskNotificationImportance.DEFAULT -> NotificationManager.IMPORTANCE_DEFAULT
    DuskNotificationImportance.HIGH -> NotificationManager.IMPORTANCE_HIGH
}

/** 提示音统一按通知类声音播放。 */
private val NOTIFICATION_AUDIO_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
    .build()
