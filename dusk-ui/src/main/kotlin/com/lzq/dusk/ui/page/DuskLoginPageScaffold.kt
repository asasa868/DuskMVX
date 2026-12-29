/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 19:17
 * @version 2.10.0
 * @description: 登录页面模板
 *
 * 标识区 + 表单槽 + 主次操作；标题、副标题、按钮文案与表单全部由宿主提供，
 * 组件不内置任何登录方式假设。
 */
package com.lzq.dusk.ui.page

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant

/**
 * 登录页面模板。
 *
 * @param title 主标题。
 * @param primaryText 主操作文案。
 * @param onPrimaryClick 主操作回调。
 * @param modifier 外部修饰符。
 * @param subtitle 副标题。
 * @param logo 标识区内容槽。
 * @param primaryEnabled 主操作是否可用。
 * @param primaryLoading 主操作是否加载中。
 * @param secondaryText 次操作文案，为空时不渲染。
 * @param onSecondaryClick 次操作回调。
 * @param content 表单内容槽。
 */
@UiThread
@Composable
fun DuskLoginPageScaffold(
    title: String,
    primaryText: String,
    onPrimaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    logo: (@Composable () -> Unit)? = null,
    primaryEnabled: Boolean = true,
    primaryLoading: Boolean = false,
    secondaryText: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize().duskPageCanvas()
            .verticalScroll(rememberScrollState())
            .padding(duskThemeTokens().density.page),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.md),
    ) {
        if (logo != null) {
            logo()
        }
        DuskText(text = title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
        if (subtitle != null) {
            DuskText(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.md)) {
            content()
        }
        DuskButton(
            text = primaryText,
            onClick = onPrimaryClick,
            modifier = Modifier.fillMaxWidth(),
            enabled = primaryEnabled,
            loading = primaryLoading,
        )
        if (secondaryText != null && onSecondaryClick != null) {
            DuskButton(text = secondaryText, onClick = onSecondaryClick, variant = DuskButtonVariant.TEXT)
        }
    }
}
