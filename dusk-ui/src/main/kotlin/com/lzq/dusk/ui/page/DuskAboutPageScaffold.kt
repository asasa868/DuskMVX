/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 19:20
 * @version 2.10.0
 * @description: 关于页面模板
 *
 * 标识区 + 版本信息 + 可滚动条目与页脚；应用名、版本与描述均由宿主传入。
 */
package com.lzq.dusk.ui.page

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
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
import com.lzq.dusk.ui.component.scaffold.DuskTopAppBar
import com.lzq.dusk.ui.icon.DuskIcons

/**
 * 关于页面模板。
 *
 * @param title 顶栏标题。
 * @param appName 应用名。
 * @param version 版本号。
 * @param modifier 外部修饰符。
 * @param onBack 返回回调，为空时不渲染返回按钮。
 * @param backContentDescription 返回按钮描述。
 * @param actions 顶栏右侧操作槽。
 * @param logo 标识区内容槽。
 * @param description 应用描述。
 * @param footer 页脚内容槽。
 * @param content 条目内容槽（协议、开源许可等），同时作为尾随 lambda。
 */
@UiThread
@Composable
fun DuskAboutPageScaffold(
    title: String,
    appName: String,
    version: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backContentDescription: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    logo: (@Composable () -> Unit)? = null,
    description: String? = null,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(modifier = modifier.fillMaxSize().duskPageCanvas()) {
        DuskTopAppBar(
            title = title,
            navigationIcon = if (onBack == null) null else DuskIcons.ArrowBack,
            navigationContentDescription = backContentDescription,
            onNavigationClick = onBack,
            actions = actions,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(duskThemeTokens().density.page),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.md),
        ) {
            if (logo != null) {
                logo()
            }
            DuskText(text = appName, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            DuskText(
                text = version,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (description != null) {
                DuskText(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.sm)) {
                content()
            }
            if (footer != null) {
                footer()
            }
        }
    }
}
