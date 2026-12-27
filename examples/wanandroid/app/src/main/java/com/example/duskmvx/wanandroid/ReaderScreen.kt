package com.example.duskmvx.wanandroid

import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.duskmvx.wanandroid.core.CachedArticle
import com.example.duskmvx.wanandroid.core.FavoritePending
import com.example.duskmvx.wanandroid.core.WanViewModel

/** 保留原阅读入口，统一使用当前阅读器。 */
@Composable
fun ReaderScreen(model: WanViewModel, destination: ReaderDestination, back: () -> Unit, navigator: WanNavigator) =
    ReaderScreenV2(model, destination, back, navigator)

/** 原文加载沿用当前阅读器的重试和销毁逻辑。 */
@Composable
fun WebArticle(url: String, zoom: Int, modifier: Modifier = Modifier, noImages: Boolean = false, onWeb: (WebView?) -> Unit = {}) =
    WebArticleV2(url, zoom, modifier, noImages, onWeb)

/** 保留旧的收藏状态条入口。 */
@Composable
fun FavoriteSyncBanner(pending: FavoritePending, retry: () -> Unit) = ReaderFavoriteSyncBanner(pending, retry)

/** 缓存正文与当前阅读器共用安全设置。 */
@Composable
fun CachedArticleBody(cached: CachedArticle, zoom: Int, modifier: Modifier = Modifier, noImages: Boolean = false) =
    CachedArticleBodyV2(cached, zoom, modifier, noImages)
