package com.example.duskmvx.wanandroid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTheme

/** 调试构建设计系统快照入口，保持组件验证与真实网络无关。 */
class DesignReviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WanTheme(WanSettings(darkMode=if(intent.getBooleanExtra("dark",false)) "dark" else "light")) {
            Surface { Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Text("暮光阅读",style=MaterialTheme.typography.headlineLarge)
                Text("让好内容，成为日常。",style=MaterialTheme.typography.bodyLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
                ChipFlow(listOf("每日推荐" to {},"学习路线" to {},"开发灵感" to {}))
                ArticleCard(Article(1,"用更少的样板代码，写出更好的 Android 应用","https://wanandroid.com/1/","鸿洋","架构",niceDate="刚刚",superChapterName="移动开发",chapterId=1,fresh=true),{},{})
                ArticleCard(Article(2,"探索 Material 3 Expressive：把阅读变成一种愉悦","https://wanandroid.com/2/","暮光编辑部","设计",niceDate="今天",superChapterName="界面与交互",chapterId=1),{},{},selected=true)
                ExpandGroup("今天，继续探索",subtitle="属于开发者的知识花园") { MenuRow("体系与教程","从一个问题，走向一整片知识",{}) }
            } }
        } }
    }
}
