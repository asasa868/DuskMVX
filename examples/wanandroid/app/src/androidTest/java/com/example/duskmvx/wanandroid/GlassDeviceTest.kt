/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/16 20:44
 * @version 2.9.0
 * @description: 硬件背景采样、滚动降级与前景清晰度取证
 */
package com.example.duskmvx.wanandroid

import android.os.Build
import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.lzq.dusk.ui.component.glass.*
import com.lzq.dusk.ui.theme.DuskTheme
import com.lzq.dusk.ui.token.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.After
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

class GlassDeviceTest {
    @get:Rule(order=0) val guard=DeviceGuardRule()
    @get:Rule(order=1) val compose=createComposeRule()
    private val device get()=UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private var animationScale: String?=null

    @Before fun enableSamplingConditions() {
        animationScale=device.executeShellCommand("settings get global animator_duration_scale").trim()
        device.executeShellCommand("settings put global animator_duration_scale 1")
        compose.waitUntil(5000) { ValueAnimator.areAnimatorsEnabled() }
    }

    @After fun restoreAnimationScale() {
        animationScale?.let { value ->
            device.executeShellCommand(if(value=="null") "settings delete global animator_duration_scale" else "settings put global animator_duration_scale $value")
        }
    }

    @Test fun hardwareSamplingDiffersFromScrollFallbackAndKeepsForegroundSharp() {
        var scrolling by mutableStateOf(false)
        var contrast by mutableStateOf(false)
        var accelerated=false
        compose.setContent {
            DuskTheme {
                CompositionLocalProvider(
                    LocalDuskReducedMotion provides false,
                    LocalDuskGlassPolicy provides DuskGlassPolicy(effectsEnabled=true,scrolling=scrolling,highContrast=contrast),
                ) {
                    val view=LocalView.current
                    SideEffect { accelerated=view.isHardwareAccelerated }
                    DuskGlassBackdrop(Modifier.size(200.dp),background={
                        Canvas(Modifier.fillMaxSize()) {
                            val stripe=4.dp.toPx()
                            for(index in 0..(size.width/stripe).toInt()) {
                                drawRect(if(index%2==0) Color.Black else Color.White,Offset(index*stripe,0f),Size(stripe,size.height))
                            }
                        }
                    }) {
                        Box(Modifier.size(160.dp).align(Alignment.Center).duskGlass().testTag("glass"),contentAlignment=Alignment.Center) {
                            Box(Modifier.size(24.dp).background(Color.Blue))
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        assertTrue("必须在硬件加速窗口验证",accelerated)
        fun pixels()=compose.onNodeWithTag("glass").captureToImage().toPixelMap().also { image ->
            val center=image[image.width/2,image.height/2]
            assertTrue("前景应保持纯蓝",center.blue>0.98f&&center.red<0.02f&&center.green<0.02f)
        }
        val live=pixels()
        compose.runOnIdle { scrolling=true }
        compose.waitForIdle()
        val fallback=pixels()
        var changed=0
        for(y in live.height/8 until live.height/3) for(x in live.width/3 until live.width*2/3) {
            val a=live[x,y];val b=fallback[x,y]
            if(abs(a.red-b.red)+abs(a.green-b.green)+abs(a.blue-b.blue)>0.02f)changed++
        }
        if(Build.VERSION.SDK_INT>=31)assertTrue("硬件采样必须区别于静态滚动降级：$changed",changed>100)
        else assertEquals("API31以前始终使用相同静态材质",0,changed)
        compose.runOnIdle { scrolling=false;contrast=true }
        compose.waitForIdle()
        pixels()
    }
}
