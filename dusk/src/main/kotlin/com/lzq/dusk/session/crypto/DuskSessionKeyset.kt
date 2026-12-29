/**
 * @projectName com.lzq.dusk.session.crypto
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 17:20
 * @version 2.12.0
 * @description: 加密会话密钥集的进程隔离命名
 */
package com.lzq.dusk.session.crypto

import com.lzq.dusk.core.system.DuskProcessDetector
import com.lzq.dusk.core.system.DuskProcessIdentity
import com.lzq.dusk.storage.crypto.DuskTink

/** 一次会话创建使用的密钥集名称、偏好文件名与主密钥 URI。 */
internal data class DuskSessionKeysetSpec(
    val keysetName: String,
    val prefFileName: String,
    val masterKeyUri: String,
)

/**
 * 按进程边界派生加密会话密钥集存储位置。
 *
 * 主进程与未知回退保持 `${name}_keyset`、原有偏好文件与主密钥 URI 不变；
 * 非主进程同时隔离密钥集名称、偏好文件和主密钥别名，避免多个进程并发写同一份
 * SharedPreferences，或争用同一 Keystore 主密钥条目。
 */
internal object DuskSessionKeyset {
    fun resolve(name: String, processIdentity: DuskProcessIdentity): DuskSessionKeysetSpec {
        if (processIdentity.isMainProcess) {
            return DuskSessionKeysetSpec(
                keysetName = "${name}_keyset",
                prefFileName = DuskTink.PREF_FILE_NAME,
                masterKeyUri = DuskTink.ANDROID_MASTER_KEY_URI,
            )
        }
        val processKey = DuskProcessDetector.sanitizeProcessName(processIdentity.processName)
        return DuskSessionKeysetSpec(
            keysetName = "${processKey}_${name}_keyset",
            prefFileName = "${DuskTink.PREF_FILE_NAME}_$processKey",
            masterKeyUri = "${DuskTink.ANDROID_MASTER_KEY_URI}_$processKey",
        )
    }
}
