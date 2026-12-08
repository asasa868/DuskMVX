@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.example.duskmvx.wanandroid

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dawn.util.clipboard.ClipboardUtils
import com.lzq.dawn.util.components.intent.IntentUtils
import com.lzq.dawn.util.log.LogUtils
import kotlinx.coroutines.delay

/** 同一阅读器用于全屏路由和宽屏详情栏，离开时销毁网页及计时任务。 */
@Composable
fun ReaderScreen(model: WanViewModel, destination: ReaderDestination, back: ()->Unit, navigator: WanNavigator) {
    var article by rememberSaveable(destination.article.link) {mutableStateOf(com.google.gson.Gson().toJson(destination.article))}
    val current=remember(article){com.google.gson.Gson().fromJson(article,Article::class.java)}
    val title=remember(current.title){plainText(current.title)}
    val state by model.state.collectAsStateWithLifecycle()
    val settings by model.storage.settings.collectAsStateWithLifecycle()
    val context=LocalContext.current
    var menu by remember {mutableStateOf(false)}
    var zoom by remember {mutableStateOf(false)}
    var web by remember {mutableStateOf<WebView?>(null)}
    val goBack:()->Unit={web?.takeIf { it.canGoBack() }?.goBack() ?: back()}
    BackHandler {goBack()}
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title={Text(title,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)},navigationIcon={IconButton(goBack,Modifier.testTag(WanTestTags.BACK)){Icon(Icons.AutoMirrored.Rounded.ArrowBack,"返回")}},actions={
            val selected=state.favoriteOverrides[current.link] ?: model.isFavorite(current)
            FilledIconToggleButton(selected,{model.favorite(current)},modifier=Modifier.testTag(WanTestTags.FAVORITE+current.id)){Icon(if(selected)Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,"收藏文章")}
            IconButton({runCatching {context.startActivity(IntentUtils.getShareTextIntent(title+"\n"+current.link))}.onFailure{model.notice("暂时无法分享")}},Modifier.testTag("reader-share")){Icon(Icons.Rounded.Share,"分享")}
            Box {IconButton({menu=true}){Icon(Icons.Rounded.MoreVert,"更多阅读选项")};DropdownMenu(menu,{menu=false}) {
                DropdownMenuItem({Text("复制链接")},{menu=false;ClipboardUtils.copyText(current.link);model.notice("链接已复制")})
                DropdownMenuItem({Text("浏览器打开")},{menu=false;openBrowser(context,current.link,model)})
                DropdownMenuItem({Text("阅读字号")},{menu=false;zoom=true},modifier=Modifier.testTag(WanTestTags.READER_ZOOM))
                DropdownMenuItem({Text("查看作者文章")},{menu=false;navigator.feed(FeedDestination(PageKey(Feed.ARTICLES,query=current.author.ifBlank{current.shareUser}),current.author.ifBlank{current.shareUser}))})
            }}
        },windowInsets=WindowInsets(0))
        WebArticle(current.link,settings.textZoom,Modifier.weight(1f),noImages=settings.noImages,onWeb={web=it})
        if(destination.siblings.isNotEmpty()) {
            val index=destination.siblings.indexOfFirst{it.id==current.id && it.link==current.link}
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                TextButton({val next=destination.siblings[index-1];model.storage.rememberArticle(next);article=com.google.gson.Gson().toJson(next)},enabled=index>0,modifier=Modifier.testTag("reader-previous")){Text("上一篇")}
                TextButton({val next=destination.siblings[index+1];model.storage.rememberArticle(next);article=com.google.gson.Gson().toJson(next)},enabled=index>=0 && index<destination.siblings.lastIndex,modifier=Modifier.testTag("reader-next")){Text("下一篇")}
            }
        }
    }
    if(zoom) AlertDialog(onDismissRequest={model.storage.persistSettings();zoom=false},title={Text("阅读字号")},text={Column {Text(settings.textZoom.toString()+"%");Slider(settings.textZoom.toFloat(),{value->model.storage.previewTextZoom(value.toInt())},onValueChangeFinished={model.storage.persistSettings()},valueRange=100f..145f,steps=8,modifier=Modifier.testTag("reader-zoom-slider"))}},confirmButton={TextButton({model.storage.persistSettings();zoom=false}){Text("完成")}})
}

/** 只允许网页地址；不开放文件权限、脚本桥或证书绕过。 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebArticle(url: String, zoom: Int, modifier: Modifier = Modifier, noImages:Boolean = false, onWeb: (WebView?)->Unit = {}, onCanGoBack: (Boolean)->Unit = {}) {
    var generation by remember(url) {mutableIntStateOf(0)}
    var progress by remember(url,generation) {mutableIntStateOf(0)}
    var error by remember(url,generation) {mutableStateOf(if(safeWebUrl(url)) "" else "无效的原文地址")}
    var loading by remember(url,generation) {mutableStateOf(safeWebUrl(url))}
    val background=MaterialTheme.colorScheme.surface.toArgb()
    val foreground=MaterialTheme.colorScheme.onSurface.toArgb()
    val linkColor=MaterialTheme.colorScheme.primary.toArgb()
    val dark=MaterialTheme.colorScheme.background.red<0.5f
    val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var owned by remember {mutableStateOf<WebView?>(null)}
    val latestWeb by rememberUpdatedState(onWeb)
    val latestBack by rememberUpdatedState(onCanGoBack)
    val latestColors by rememberUpdatedState(Triple(background,foreground,linkColor))
    fun style(page:WebView) {
        val colors=latestColors
        fun css(color:Int)="#%06X".format(color and 0xffffff)
        val rules="html,body{background-color:"+css(colors.first)+"!important;color:"+css(colors.second)+"!important;color-scheme:"+(if(dark)"dark" else "light")+"}a{color:"+css(colors.third)+"!important}"
        page.evaluateJavascript("(function(){var s=document.getElementById('dusk-reader-theme');if(!s){s=document.createElement('style');s.id='dusk-reader-theme';document.head.appendChild(s);}s.textContent="+com.google.gson.Gson().toJson(rules)+";})()",null)
    }
    fun fail(message:String) {loading=false;error=message;owned?.stopLoading();LogUtils.e("阅读器",message)}
    LaunchedEffect(url,generation,loading) {if(loading){delay(20000);if(loading)fail("原文加载超时（20 秒），请重试")}}
    DisposableEffect(owned,lifecycle) {
        val page=owned
        val observer=object:DefaultLifecycleObserver {override fun onPause(owner:LifecycleOwner){page?.onPause()};override fun onResume(owner:LifecycleOwner){page?.onResume()}}
        lifecycle.addObserver(observer)
        onDispose {lifecycle.removeObserver(observer)}
    }
    Column(modifier.fillMaxWidth().testTag(WanTestTags.READER)) {
        if(loading) LinearWavyProgressIndicator(progress={progress/100f},modifier=Modifier.fillMaxWidth())
        Text(if(error.isNotBlank())error else if(loading)"正在加载原文…" else "原文加载完成",Modifier.padding(horizontal=16.dp,vertical=4.dp).testTag(WanTestTags.READER_STATUS),style=MaterialTheme.typography.labelSmall,color=if(error.isNotBlank())MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        if(error.isNotBlank()) {FeedStatus(FeedState(error=WanFailure.Business(-1,error)),{generation++},{},Modifier.weight(1f));TextButton({generation++},Modifier.testTag(WanTestTags.READER_RETRY)){Text("重试原文")}}
        else key(url,generation,dark) {
            AndroidView(factory={context->WebView(android.view.ContextThemeWrapper(context,if(dark)android.R.style.Theme_Material_NoActionBar else android.R.style.Theme_Material_Light_NoActionBar)).apply {
                owned=this;latestWeb(this);latestBack(false);setBackgroundColor(background)
                settings.javaScriptEnabled=true;settings.domStorageEnabled=true
                settings.allowFileAccess=false;settings.allowContentAccess=false;settings.mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.textZoom=zoom;settings.blockNetworkImage=noImages;settings.loadsImagesAutomatically=!noImages;settings.setSupportMultipleWindows(false)
                if(WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING))WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings,dark)
                webChromeClient=object:WebChromeClient(){override fun onProgressChanged(view:WebView,value:Int){progress=value}}
                webViewClient=object:WebViewClient() {
                    override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest)=!safeWebUrl(request.url.toString())
                    override fun onPageStarted(view:WebView,link:String,icon:Bitmap?){loading=true;progress=0;latestBack(view.canGoBack())}
                    override fun onPageFinished(view:WebView,link:String){if(error.isBlank()){style(view);loading=false;progress=100};latestBack(view.canGoBack())}
                    override fun onReceivedError(view:WebView,request:WebResourceRequest,failure:WebResourceError){if(request.isForMainFrame)fail("原文暂时无法访问，请重试")}
                    override fun onReceivedHttpError(view:WebView,request:WebResourceRequest,response:WebResourceResponse){if(request.isForMainFrame)fail("原文服务器返回 "+response.statusCode+"，请重试")}
                    override fun onReceivedSslError(view:WebView,handler:SslErrorHandler,failure:android.net.http.SslError){handler.cancel();fail("证书校验失败，请检查原文地址")}
                    override fun onRenderProcessGone(view:WebView,detail:RenderProcessGoneDetail):Boolean {fail("原文渲染进程退出，请重试");return true}
                }
                loadUrl(url)
            }},modifier=Modifier.fillMaxWidth().weight(1f),update={page->page.settings.textZoom=zoom;page.settings.blockNetworkImage=noImages;page.settings.loadsImagesAutomatically=!noImages;page.setBackgroundColor(background);if(!loading)style(page)},onRelease={page->if(owned===page){owned=null;latestWeb(null);latestBack(false)};page.stopLoading();page.webChromeClient=null;page.webViewClient=WebViewClient();page.removeAllViews();page.destroy()})
        }
    }
}
