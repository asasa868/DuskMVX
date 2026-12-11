/**
 * @projectName com.example.dusk.consumer2
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 10:10
 * @version 2.0.0
 * @description: 单层 Compose 页面示例
 *
 * 1.x 的 `BaseMvvmActivity` / `BaseMviActivity` 与 ViewBinding 页面迁移为
 * `DuskComposeActivity`：沉浸式、主题、启动画面门闩与全局弹层宿主全部由基类托管。
 */
package com.example.dusk.consumer2

import android.os.Bundle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lzq.dusk.Dusk
import com.lzq.dusk.compose.activity.DuskComposeActivity

/** 迁移后的首页：不再有布局 XML 与 ViewBinding。 */
class ConsumerActivity : DuskComposeActivity() {
    override fun beforeSetContent(savedInstanceState: Bundle?) {
        // 建页前装配依赖，`setContent` 之后页面直接取用。
        installSessionBindings((application as ConsumerApplication).sessionStore)
    }

    // region snippet:migration.activity
    /** 页面内容由 Compose 描述，全局提示通过 `Dusk.snackbar` 投递给基类托管的浮层宿主。 */
    @Composable
    override fun content() {
        Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            Text(text = "DuskMVX 2.0 单坐标迁移样例")
            Button(onClick = { Dusk.snackbar("已通过单坐标解析 2.0") }) {
                Text(text = "全局提示")
            }
        }
    }
    // endregion
}
