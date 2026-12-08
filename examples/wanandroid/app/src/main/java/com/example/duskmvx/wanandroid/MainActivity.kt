package com.example.duskmvx.wanandroid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.compose.material3.windowsizeclass.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTheme
import com.example.duskmvx.wanandroid.databinding.ActivityMainBinding

/** 保留视图绑定承载组合界面，活动级模型在界面重建时继续持有页面状态。 */
class MainActivity : ComponentActivity() {
    lateinit var model: WanViewModel
        private set
    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        val splash=installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setOnExitAnimationListener { provider ->
            if(android.animation.ValueAnimator.areAnimatorsEnabled()) provider.view.animate().alpha(0f).setDuration(240).withEndAction {provider.remove()}.start() else provider.remove()
        }
        val app=application as WanApplication
        app.configureBaseUrl(intent.getStringExtra("wan_base_url"))
        model=ViewModelProvider(this,object: ViewModelProvider.Factory {
            override fun <T:ViewModel> create(modelClass: Class<T>):T {
                @Suppress("UNCHECKED_CAST")
                return WanViewModel(app.client,app.cookies) as T
            }
        })[WanViewModel::class.java]
        val binding=ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        binding.root.setContent {
            val settings by app.storage.settings.collectAsStateWithLifecycle()
            WanTheme(settings) { WanApp(model,calculateWindowSizeClass(this).widthSizeClass) }
        }
    }
}
