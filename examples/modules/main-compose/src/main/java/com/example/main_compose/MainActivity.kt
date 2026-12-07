package com.example.main_compose

import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import com.example.main_compose.content.ContentDemoDependencies
import com.example.main_compose.content.ContentListRoute
import com.example.main_compose.content.ContentListViewModel
import com.example.main_compose.ui.theme.DuskTheme

/** 宿主拥有导航，模型与仓库不保存活动或界面回调。 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val dependencies = application as ContentDemoDependencies
        val model = ViewModelProvider(this, dependencies.contentViewModelFactory())[ContentListViewModel::class.java]
        setContent {
            DuskTheme {
                Surface(Modifier.safeDrawingPadding()) {
                    ContentListRoute(model.state, model.tasks, model.effects, model::onQueryChanged,
                        { model.refresh() }, { model.retry() },
                        { Toast.makeText(applicationContext, it, Toast.LENGTH_SHORT).show() },
                        { _, url -> openContent(url) })
                }
            }
        }
    }

    private fun openContent(url: String) {
        val uri = Uri.parse(url)
        if (uri.scheme !in setOf("http", "https") || uri.host.isNullOrBlank()) return
        val intent = Intent(Intent.ACTION_VIEW, uri)
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(applicationContext, "没有可打开内容的应用", Toast.LENGTH_SHORT).show()
        }
    }
}
