/**
 * @projectName io.github.asasa868.duskmvx.fixture.uicore
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 14:20
 * @version 2.10.0
 * @description: 非阅读 UI 核心消费夹具的通用组件与页面模板场景
 *
 * 仅使用 dusk-ui 公开 API 与 Compose Foundation 基础容器，不引入阅读业务、示例模块或 Material3 控件。
 */
package io.github.asasa868.duskmvx.fixture.uicore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.component.button.DuskIconButton
import com.lzq.dusk.ui.component.display.DuskCard
import com.lzq.dusk.ui.component.display.DuskCardVariant
import com.lzq.dusk.ui.component.display.DuskListItem
import com.lzq.dusk.ui.component.display.DuskSectionHeader
import com.lzq.dusk.ui.component.input.DuskCheckbox
import com.lzq.dusk.ui.component.input.DuskSlider
import com.lzq.dusk.ui.component.input.DuskSwitch
import com.lzq.dusk.ui.component.input.DuskTextField
import com.lzq.dusk.ui.component.scaffold.DuskBottomBar
import com.lzq.dusk.ui.component.scaffold.DuskBottomBarItem
import com.lzq.dusk.ui.component.scaffold.DuskTabRow
import com.lzq.dusk.ui.form.DuskFormController
import com.lzq.dusk.ui.form.DuskFormField
import com.lzq.dusk.ui.form.DuskFormRule
import com.lzq.dusk.ui.icon.DuskIcons
import com.lzq.dusk.ui.page.DuskDetailPageScaffold
import com.lzq.dusk.ui.page.DuskFormPageScaffold
import com.lzq.dusk.ui.page.DuskSettingsPageScaffold
import com.lzq.dusk.ui.theme.DuskGlassTheme
import com.lzq.dusk.ui.theme.DuskTheme
import com.lzq.dusk.ui.token.DuskDensity
import com.lzq.dusk.ui.token.LocalDuskReducedMotion

/** 夹具展示的页面场景。 */
enum class UiCoreScene {
    /** 通用组件与详情模板组合。 */
    SHOWCASE,

    /** 表单模板。 */
    FORM,

    /** 设置模板。 */
    SETTINGS,

    /** 玻璃外层与嵌套关闭对照。 */
    GLASS_TOGGLE,
}

/**
 * 渲染夹具场景。
 *
 * @param scene 页面场景。
 * @param dark 是否使用默认暗色主题。
 * @param glass 是否显式启用玻璃组件主题。
 * @param rtl 是否使用从右向左布局。
 * @param largeText 是否使用 1.6 倍字号。
 */
@Composable
fun UiCoreFixture(
    scene: UiCoreScene,
    dark: Boolean = false,
    glass: Boolean = false,
    rtl: Boolean = false,
    largeText: Boolean = false,
) {
    DuskGlassTheme(enabled = glass) {
        DuskTheme(darkTheme = dark) {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalDensity provides Density(1f, if (largeText) 1.6f else 1f),
                LocalDuskReducedMotion provides true,
            ) {
                Box(
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .testTag("ui-core-frame"),
                ) {
                    when (scene) {
                        UiCoreScene.SHOWCASE -> ShowcaseScreen()
                        UiCoreScene.FORM -> FormScreen()
                        UiCoreScene.SETTINGS -> SettingsScreen(compact = largeText)
                        UiCoreScene.GLASS_TOGGLE -> GlassToggleScreen()
                    }
                }
            }
        }
    }
}

@Composable
private fun ShowcaseScreen() {
    DuskDetailPageScaffold(
        title = "Core UI",
        onBack = {},
        backContentDescription = "Back",
        actions = {
            DuskIconButton(
                icon = DuskIcons.MoreVert,
                contentDescription = "More",
                onClick = {},
            )
        },
        bottomBar = { FixtureBottomBar() },
    ) {
        DuskTabRow(
            tabs = listOf("Overview", "Style", "Motion"),
            selectedIndex = 0,
            onSelect = {},
        )
        Spacer(Modifier.height(12.dp))
        DuskCard(
            modifier = Modifier.fillMaxWidth(),
            variant = DuskCardVariant.ELEVATED,
        ) {
            DuskSectionHeader(
                title = "Appearance",
                supportingText = "Neutral by default",
            )
            DuskTextField(
                value = "System blue",
                onValueChange = {},
                label = "Accent",
            )
            Spacer(Modifier.height(8.dp))
            DuskSwitch(
                checked = true,
                onCheckedChange = {},
                label = "Reduce motion",
            )
        }
        Spacer(Modifier.height(12.dp))
        DuskCard(
            modifier = Modifier.fillMaxWidth(),
            variant = DuskCardVariant.FILLED,
        ) {
            DuskListItem(
                headline = "Profile",
                supportingText = "Custom Foundation rows",
                leadingIcon = DuskIcons.Search,
                onClick = {},
            )
            DuskCheckbox(
                checked = true,
                onCheckedChange = {},
                label = "Show details",
            )
            Spacer(Modifier.height(4.dp))
            DuskSlider(
                value = 0.6f,
                onValueChange = {},
                contentDescription = "Scale",
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DuskButton(
                text = "Continue",
                onClick = {},
                modifier = Modifier.weight(1f),
            )
            DuskButton(
                text = "Cancel",
                onClick = {},
                modifier = Modifier.weight(1f),
                variant = DuskButtonVariant.SECONDARY,
            )
        }
    }
}

@Composable
private fun GlassToggleScreen() {
    DuskDetailPageScaffold(
        title = "Glass toggle",
        onBack = {},
        backContentDescription = "Back",
    ) {
        DuskCard(
            modifier = Modifier.fillMaxWidth(),
            variant = DuskCardVariant.ELEVATED,
        ) {
            DuskSectionHeader(
                title = "Outer glass",
                supportingText = "Explicit theme",
            )
            DuskButton(
                text = "Glass action",
                onClick = {},
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(12.dp))
        DuskGlassTheme(enabled = false) {
            DuskCard(
                modifier = Modifier.fillMaxWidth(),
                variant = DuskCardVariant.FILLED,
            ) {
                DuskSectionHeader(
                    title = "Nested off",
                    supportingText = "Plain neutral surface",
                )
                DuskButton(
                    text = "Plain action",
                    onClick = {},
                    modifier = Modifier.fillMaxWidth(),
                    variant = DuskButtonVariant.SECONDARY,
                )
            }
        }
    }
}

@Composable
private fun FormScreen() {
    val controller = remember {
        DuskFormController().apply {
            register("title", "Quiet interface", DuskFormRule.required("Title is required"))
            register("note", "", DuskFormRule.required("Add a note"))
        }
    }
    DuskFormPageScaffold(
        title = "New item",
        submitText = "Save",
        onSubmit = {},
    ) {
        DuskCard(
            modifier = Modifier.fillMaxWidth(),
            variant = DuskCardVariant.FILLED,
        ) {
            DuskFormField(
                controller = controller,
                key = "title",
                label = "Title",
            )
            Spacer(Modifier.height(10.dp))
            DuskFormField(
                controller = controller,
                key = "note",
                label = "Note",
            )
        }
        Spacer(Modifier.height(12.dp))
        DuskCard(
            modifier = Modifier.fillMaxWidth(),
            variant = DuskCardVariant.OUTLINED,
        ) {
            DuskSwitch(
                checked = false,
                onCheckedChange = {},
                label = "Pin to top",
            )
            DuskCheckbox(
                checked = true,
                onCheckedChange = {},
                label = "Include summary",
            )
        }
    }
}

@Composable
private fun SettingsScreen(compact: Boolean) {
    DuskSettingsPageScaffold(
        title = "Settings",
        onBack = {},
        backContentDescription = "Back",
        actions = {
            DuskIconButton(
                icon = DuskIcons.Search,
                contentDescription = "Search",
                onClick = {},
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(DuskDensity.page),
        ) {
            DuskSectionHeader(
                title = "General",
                supportingText = "System appearance",
            )
            DuskCard(
                modifier = Modifier.fillMaxWidth(),
                variant = DuskCardVariant.FILLED,
            ) {
                DuskListItem(
                    headline = "Theme",
                    supportingText = "Follow system",
                    leadingIcon = DuskIcons.Search,
                    trailingText = "Auto",
                    onClick = {},
                )
                DuskSwitch(
                    checked = true,
                    onCheckedChange = {},
                    label = "Reduce motion",
                )
                if (compact) {
                    DuskCheckbox(
                        checked = true,
                        onCheckedChange = {},
                        label = "Large controls",
                    )
                }
            }
            if (!compact) {
                Spacer(Modifier.height(16.dp))
                DuskSectionHeader(title = "Controls")
                DuskCard(
                    modifier = Modifier.fillMaxWidth(),
                    variant = DuskCardVariant.OUTLINED,
                ) {
                    DuskCheckbox(
                        checked = true,
                        onCheckedChange = {},
                        label = "Large controls",
                    )
                    DuskSlider(
                        value = 0.4f,
                        onValueChange = {},
                        contentDescription = "Text scale",
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            DuskButton(
                text = "Apply",
                onClick = {},
                modifier = Modifier.fillMaxWidth(),
            )
            if (!compact) {
                Spacer(Modifier.height(16.dp))
                FixtureBottomBar()
            }
        }
    }
}

@Composable
private fun FixtureBottomBar() {
    DuskBottomBar(
        items = listOf(
            DuskBottomBarItem(
                label = "Home",
                icon = DuskIcons.Search,
                selected = true,
                onClick = {},
            ),
            DuskBottomBarItem(
                label = "Search",
                icon = DuskIcons.MoreVert,
                selected = false,
                onClick = {},
            ),
        ),
    )
}
