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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.display.DuskCard
import com.lzq.dusk.ui.component.display.DuskSectionHeader
import com.lzq.dusk.ui.component.input.*
import com.lzq.dusk.ui.component.scaffold.DuskTabRow
import com.lzq.dusk.ui.page.DuskDetailPageScaffold
import com.lzq.dusk.ui.preview.DuskThemePreviewConfig
import com.lzq.dusk.ui.theme.*
import com.lzq.dusk.ui.theme.export.DuskThemeExport
import com.lzq.dusk.ui.token.*

/** 可交互的工作台状态，截图和交互测试使用同一组控件。 */
@Stable
class StudioFixtureState {
    var checked by mutableStateOf(false)
    var selected by mutableIntStateOf(0)
    var name by mutableStateOf("Violet")
    var slider by mutableFloatStateOf(0.4f)
    var error by mutableStateOf<String?>(null)
    var exportResult by mutableStateOf("Ready to export")
    var clicks by mutableIntStateOf(0)
}

/** 设计令牌与主题预览工作台，无阅读业务，不随大字号删减控件。 */
@Composable
fun UiStudioFixture(
    skin: DuskSkin = StudioSkinFixture.Compact,
    config: DuskThemePreviewConfig = DuskThemePreviewConfig(),
    state: StudioFixtureState = remember { StudioFixtureState() },
    nestedOff: Boolean = false,
    scrolling: Boolean = false,
) {
    Box(Modifier.fillMaxSize().testTag("ui-studio-frame")) {
        UiStudioTheme(skin, config, Modifier.fillMaxSize()) {
            val policy = LocalDuskGlassPolicy.current
            CompositionLocalProvider(LocalDuskGlassPolicy provides policy.copy(effectsEnabled = false, scrolling = scrolling)) {
                StudioWorkbench(skin, config, state, nestedOff)
            }
        }
    }
}

@Composable
private fun StudioWorkbench(skin: DuskSkin, config: DuskThemePreviewConfig, state: StudioFixtureState, nestedOff: Boolean) {
    val tokens = duskThemeTokens()
    DuskDetailPageScaffold("Theme studio", modifier = Modifier.testTag("studio-page"), bottomBar = {
        Column {
        BasicText(state.exportResult, Modifier.padding(horizontal = tokens.density.page),
            style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onBackground))
        Row(Modifier.fillMaxWidth().padding(horizontal = tokens.density.page, vertical = tokens.spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
            DuskButton("JSON", {
                val snapshot = DuskThemeExport.snapshot(skin, config.dark, config.highContrast, config.reducedMotion, config.glassEnabled)
                state.exportResult = "JSON: " + snapshot.skinId + "/" + if (snapshot.dark) "dark" else "light"
                check(DuskThemeExport.toJson(snapshot).isNotEmpty())
            }, Modifier.weight(1f).semantics { contentDescription = "Export generic JSON" })
            DuskButton("Native", {
                val snapshot = DuskThemeExport.snapshot(skin, config.dark, config.highContrast, config.reducedMotion, config.glassEnabled)
                state.exportResult = "Native: " + snapshot.skinId
                check(DuskThemeExport.toTokensStudioJson(snapshot).isNotEmpty())
            }, Modifier.weight(1f).semantics { contentDescription = "Export Tokens Studio" })
        }
        }
    }) {
        DuskTabRow(listOf("Tokens", "Style"), state.selected, { state.selected = it }, Modifier.testTag("studio-tabs"))
        Spacer(Modifier.height(tokens.spacing.md).testTag("studio-gap"))
        DuskCard(Modifier.fillMaxWidth().testTag("studio-card")) {
            DuskSectionHeader("Appearance", supportingText = "Design tokens and controls")
            DuskTextField(state.name, { state.name = it; state.error = null }, label = "Accent", errorText = state.error,
                modifier = Modifier.fillMaxWidth().testTag("studio-input"))
            DuskSwitch(state.checked, { state.checked = it }, label = "Live preview", modifier = Modifier.testTag("studio-switch"))
            DuskCheckbox(true, {}, label = "Show labels", modifier = Modifier.testTag("studio-checkbox"))
            DuskSlider(state.slider, { state.slider = it }, contentDescription = "Preview scale", modifier = Modifier.testTag("studio-slider"))
        }
        Spacer(Modifier.height(tokens.spacing.md))
        DuskGlassTheme(enabled = config.glassEnabled && !nestedOff) {
            DuskCard(Modifier.fillMaxWidth().testTag("studio-action-card")) {
                DuskButton("Apply", {
                    state.clicks++
                    state.error = if (state.name.isBlank()) "Name is required" else null
                }, Modifier.fillMaxWidth().testTag("studio-apply"))
            }
        }
    }
}

