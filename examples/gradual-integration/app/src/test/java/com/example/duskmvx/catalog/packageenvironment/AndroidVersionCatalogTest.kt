package com.example.duskmvx.catalog.packageenvironment

import android.app.Application
import android.os.Build
import com.lzq.dawn.util.app.AndroidVersion
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 在三个固定系统版本分别断言八个公开版本判断，不读取框架版本常量。 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AndroidVersionCatalogTest {
    @Test
    @Config(sdk = [28])
    fun api28MatchesFixedVersionMatrix() {
        assertEquals(28, Build.VERSION.SDK_INT)
        assertEquals(true, AndroidVersion.isAndroid6())
        assertEquals(true, AndroidVersion.isAndroid8())
        assertEquals(true, AndroidVersion.isAndroid9())
        assertEquals(false, AndroidVersion.isAndroid10())
        assertEquals(false, AndroidVersion.isAndroid11())
        assertEquals(false, AndroidVersion.isAndroid12())
        assertEquals(false, AndroidVersion.isAndroid13())
        assertEquals(false, AndroidVersion.isAndroid14())
    }

    @Test
    @Config(sdk = [33])
    fun api33MatchesFixedVersionMatrix() {
        assertEquals(33, Build.VERSION.SDK_INT)
        assertEquals(true, AndroidVersion.isAndroid6())
        assertEquals(true, AndroidVersion.isAndroid8())
        assertEquals(true, AndroidVersion.isAndroid9())
        assertEquals(true, AndroidVersion.isAndroid10())
        assertEquals(true, AndroidVersion.isAndroid11())
        assertEquals(true, AndroidVersion.isAndroid12())
        assertEquals(true, AndroidVersion.isAndroid13())
        assertEquals(false, AndroidVersion.isAndroid14())
    }

    @Test
    @Config(sdk = [34])
    fun api34MatchesFixedVersionMatrix() {
        assertEquals(34, Build.VERSION.SDK_INT)
        assertEquals(true, AndroidVersion.isAndroid6())
        assertEquals(true, AndroidVersion.isAndroid8())
        assertEquals(true, AndroidVersion.isAndroid9())
        assertEquals(true, AndroidVersion.isAndroid10())
        assertEquals(true, AndroidVersion.isAndroid11())
        assertEquals(true, AndroidVersion.isAndroid12())
        assertEquals(true, AndroidVersion.isAndroid13())
        assertEquals(true, AndroidVersion.isAndroid14())
    }
}
