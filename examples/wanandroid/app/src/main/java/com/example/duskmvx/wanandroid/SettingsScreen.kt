package com.example.duskmvx.wanandroid

import androidx.compose.runtime.Composable
import com.example.duskmvx.wanandroid.core.WanViewModel

/** 嵌入式入口保留无返回按钮的交互。 */
@Composable
fun SettingsScreen(
    model: WanViewModel,
    onOpenHelp: () -> Unit = {},
    onOpenExternal: () -> Unit = {},
    onOpenDebugPanel: () -> Unit = {},
) = SettingsContent(model, null, onOpenHelp, onOpenExternal, onOpenDebugPanel)

/** 兼容旧设置行入口。 */
@Composable
fun SettingSwitch(title: String, description: String, checked: Boolean, tag: String, enabled: Boolean = true, change: (Boolean) -> Unit) =
    SettingSwitchV2(title, description, checked, tag, enabled, change)
