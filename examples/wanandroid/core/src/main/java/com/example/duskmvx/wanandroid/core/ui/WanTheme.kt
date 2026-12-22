@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.example.duskmvx.wanandroid.core.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.duskmvx.wanandroid.core.WanSettings

private val Light = lightColorScheme(
    primary=Color(0xFF5340B8), onPrimary=Color.White, primaryContainer=Color(0xFFE5DEFF), onPrimaryContainer=Color(0xFF1C1055),
    secondary=Color(0xFF5F5A76), onSecondary=Color.White, secondaryContainer=Color(0xFFE9E2F8), onSecondaryContainer=Color(0xFF201A33),
    tertiary=Color(0xFF8F4A3A), onTertiary=Color.White, tertiaryContainer=Color(0xFFFFDBD1), onTertiaryContainer=Color(0xFF3A0710),
    background=Color(0xFFFEF7FF), onBackground=Color(0xFF1D1B20), surface=Color(0xFFFEF7FF), onSurface=Color(0xFF1D1B20),
    surfaceContainerLowest=Color.White, surfaceContainerLow=Color(0xFFF7F2FA), surfaceContainer=Color(0xFFF1ECF4),
    surfaceContainerHigh=Color(0xFFEBE6EE), surfaceContainerHighest=Color(0xFFE5E1E6), surfaceVariant=Color(0xFFE7E0EC), onSurfaceVariant=Color(0xFF49454F),
    outline=Color(0xFF79747E), outlineVariant=Color(0xFFCAC4D0), inverseSurface=Color(0xFF322F35), inverseOnSurface=Color(0xFFF5EFF7), inversePrimary=Color(0xFFC6BFFF))
private val Dark = darkColorScheme(
    primary=Color(0xFFC6BFFF), onPrimary=Color(0xFF2C1E8A), primaryContainer=Color(0xFF43338F), onPrimaryContainer=Color(0xFFE5DEFF),
    secondary=Color(0xFFCCC2DC), onSecondary=Color(0xFF332D41), secondaryContainer=Color(0xFF4A4458), onSecondaryContainer=Color(0xFFE8DEF8),
    tertiary=Color(0xFFFFB4A3), onTertiary=Color(0xFF561F14), tertiaryContainer=Color(0xFF743527), onTertiaryContainer=Color(0xFFFFDBD1),
    background=Color(0xFF141318), onBackground=Color(0xFFE6E1E5), surface=Color(0xFF141318), onSurface=Color(0xFFE6E1E5),
    surfaceContainerLowest=Color(0xFF0F0E13), surfaceContainerLow=Color(0xFF1C1B1F), surfaceContainer=Color(0xFF201F23),
    surfaceContainerHigh=Color(0xFF2B292D), surfaceContainerHighest=Color(0xFF36343A), surfaceVariant=Color(0xFF49454F), onSurfaceVariant=Color(0xFFCAC4D0),
    outline=Color(0xFF938F99), outlineVariant=Color(0xFF49454F), inverseSurface=Color(0xFFE6E1E5), inverseOnSurface=Color(0xFF322F35), inversePrimary=Color(0xFF5340B8))

/** 暮光设计系统：全局表面和动效统一由主题角色驱动。 */
@Composable
fun WanTheme(settings: WanSettings = WanSettings(), content: @Composable () -> Unit) {
    var minute by remember {mutableIntStateOf(java.time.LocalTime.now().let{it.hour*60+it.minute})}
    val context=LocalContext.current
    DisposableEffect(context,settings.darkMode) {
        val receiver=object:android.content.BroadcastReceiver(){override fun onReceive(context:android.content.Context,intent:android.content.Intent){minute=java.time.LocalTime.now().let{it.hour*60+it.minute}}}
        if(settings.darkMode=="auto") {minute=java.time.LocalTime.now().let{it.hour*60+it.minute};val filter=android.content.IntentFilter().apply{addAction(android.content.Intent.ACTION_TIME_TICK);addAction(android.content.Intent.ACTION_TIME_CHANGED);addAction(android.content.Intent.ACTION_TIMEZONE_CHANGED)};androidx.core.content.ContextCompat.registerReceiver(context,receiver,filter,androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)}
        onDispose {if(settings.darkMode=="auto")context.unregisterReceiver(receiver)}
    }
    val dark=settings.isDark(isSystemInDarkTheme(),minute)
    val brand=if(dark) Dark else Light
    val scheme=if(settings.dynamic && Build.VERSION.SDK_INT>=31) { if(dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context) }
        else if(settings.style=="coral") brand.copy(primary=brand.tertiary,onPrimary=brand.onTertiary,primaryContainer=brand.tertiaryContainer,onPrimaryContainer=brand.onTertiaryContainer) else brand
    MaterialExpressiveTheme(colorScheme=scheme, motionScheme=MotionScheme.expressive(),
        shapes=Shapes(RoundedCornerShape(6.dp),RoundedCornerShape(10.dp),RoundedCornerShape(14.dp),RoundedCornerShape(20.dp),RoundedCornerShape(28.dp))) {
        SideEffect {
            var host=context
            while(host is android.content.ContextWrapper && host !is android.app.Activity) host=host.baseContext
            (host as? android.app.Activity)?.window?.let { window ->
                @Suppress("DEPRECATION")
                window.statusBarColor=scheme.background.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor=scheme.background.toArgb()
                window.decorView.post {
                    androidx.core.view.WindowInsetsControllerCompat(window,window.decorView).apply { isAppearanceLightStatusBars=!dark; isAppearanceLightNavigationBars=!dark }
                }
            }
        }
        WanGlassTheme {
            content()
        }
    }
}

/** 所有自动化定位集中维护，测试不依赖文案或绝对坐标。 */
object WanTestTags {
    const val NAV="nav-"
    const val TAB="tab-"
    const val LIST="feed-list"
    const val ARTICLE="article-"
    const val FAVORITE="favorite-"
    const val SEARCH="search"
    const val SEARCH_INPUT="search-input"
    const val SEARCH_SUBMIT="search-submit"
    const val REFRESH="refresh"
    const val RETRY="retry"
    const val CANCEL="cancel"
    const val MORE="load-more"
    const val BACK="back"
    const val LOGIN="login"
    const val USERNAME="username"
    const val PASSWORD="password"
    const val REPEATED="repeated-password"
    const val SUBMIT="form-submit"
    const val TITLE="form-title"
    const val CONTENT="form-content"
    const val LINK="form-link"
    const val AUTHOR="form-author"
    const val ADD="add"
    const val EDIT="edit-"
    const val DELETE="delete-"
    const val DONE="done-"
    const val READER="reader"
    const val READER_STATUS="reader-status"
    const val READER_RETRY="reader-retry"
    const val READER_ZOOM="reader-zoom"
    const val READER_OFFLINE="reader-offline"
    const val FAVORITE_SYNC="favorite-sync"
    const val SETTINGS="settings-"
    const val MENU="menu-"
    const val GALLERY="gallery"
    const val GALLERY_TEMPLATE="gallery-template-"
    const val GALLERY_DEMO="gallery-demo-"
    const val WIDE="wide-reader"
    const val MEDIA_STATE="media-state"
    const val MEDIA_PROGRESS="media-progress"
    const val MEDIA_ERROR="media-error"
    const val MEDIA_SURFACE="media-surface"
    const val MEDIA_PREPARE="media-prepare"
    const val MEDIA_PLAY="media-play"
    const val MEDIA_PAUSE="media-pause"
    const val MEDIA_SEEK="media-seek"
    const val MEDIA_STOP="media-stop"
    const val MEDIA_RETRY="media-retry"
    const val CAMERA_STATE="camera-state"
    const val CAMERA_PREVIEW="camera-preview"
    const val CAMERA_SWITCH="camera-switch"
    const val CAMERA_FLASH="camera-flash"
    const val CAMERA_ZOOM="camera-zoom"
    const val CAMERA_FOCUS="camera-focus"
    const val CAMERA_PHOTO="camera-photo"
    const val CAMERA_RECORD="camera-record"
    const val CAMERA_DENY="camera-deny"
    const val CAMERA_ANALYZER="camera-analyzer"
    const val CAMERA_FRAMES="camera-frames"
    const val CAMERA_PHOTO_URI="camera-photo-uri"
    const val CAMERA_VIDEO_URI="camera-video-uri"
}
