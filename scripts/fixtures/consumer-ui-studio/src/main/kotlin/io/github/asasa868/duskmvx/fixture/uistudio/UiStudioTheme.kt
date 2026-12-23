/**
 * @projectName io.github.asasa868.duskmvx.fixture.uistudio
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 12:20"
 * @version 2.11.0
 * @description 
 *
 * 仅消费公开 UI API，作为独立非阅读场景验证。
 */
package io.github.asasa868.duskmvx.fixture.uistudio

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lzq.dusk.ui.preview.DuskThemePreview
import com.lzq.dusk.ui.preview.DuskThemePreviewConfig
import com.lzq.dusk.ui.theme.DuskSkin

/** 直接消费库的固定预览 API，预览画布由库负责隔离宿主。 */
@Composable
fun UiStudioTheme(skin: DuskSkin, config: DuskThemePreviewConfig, modifier: Modifier = Modifier,
    dynamicColorScheme: ColorScheme? = null, content: @Composable () -> Unit) {
    DuskThemePreview(skin, config, dynamicColorScheme, modifier, content)
}

