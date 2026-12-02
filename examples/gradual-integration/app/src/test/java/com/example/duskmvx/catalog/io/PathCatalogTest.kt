package com.example.duskmvx.catalog.io

import android.app.Application
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.DhcpInfo
import android.net.NetworkInfo
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Environment
import android.os.Looper
import android.os.Process
import android.telephony.TelephonyManager
import android.util.Log
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.file.*
import com.lzq.dawn.util.execution.thread.*
import com.lzq.dawn.util.execution.shell.*
import com.lzq.dawn.util.execution.process.ProcessUtils
import com.lzq.dawn.util.log.*
import com.lzq.dawn.util.network.*
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileFilter
import java.time.Duration
import java.util.UUID
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import org.junit.Before
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowNetworkInfo

/**
 * @projectName DuskMVX
 * @version 公开依赖零点零三十二
 * @description 在独立消费者中验证公开工具行为，不访问用户数据。
 */
class PathCatalogTest : IoCatalogTestBase() {
    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun rootPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(Environment.getRootDirectory().absolutePath, PathUtils.rootPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun dataPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(Environment.getDataDirectory().absolutePath, PathUtils.dataPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun downloadCachePathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(Environment.getDownloadCacheDirectory().absolutePath, PathUtils.downloadCachePath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun internalAppDataPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.dataDir.absolutePath, PathUtils.internalAppDataPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun internalAppCodeCacheDirMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.codeCacheDir.absolutePath, PathUtils.internalAppCodeCacheDir)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun internalAppCachePathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.cacheDir.absolutePath, PathUtils.internalAppCachePath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun internalAppDbsPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.applicationInfo.dataDir + "/databases", PathUtils.internalAppDbsPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun internalAppFilesPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.filesDir.absolutePath, PathUtils.internalAppFilesPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun internalAppSpPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.applicationInfo.dataDir + "/shared_prefs", PathUtils.internalAppSpPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun internalAppNoBackupFilesPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.noBackupFilesDir.absolutePath, PathUtils.internalAppNoBackupFilesPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalStoragePathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(Environment.getExternalStorageDirectory().absolutePath, PathUtils.externalStoragePath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalStoragePathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalStoragePath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalMusicPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC).absolutePath, PathUtils.externalMusicPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalMusicPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalMusicPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalPodcastsPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PODCASTS).absolutePath, PathUtils.externalPodcastsPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalPodcastsPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalPodcastsPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalRingtonesPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_RINGTONES).absolutePath, PathUtils.externalRingtonesPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalRingtonesPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalRingtonesPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAlarmsPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_ALARMS).absolutePath, PathUtils.externalAlarmsPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAlarmsPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalAlarmsPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalNotificationsPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_NOTIFICATIONS).absolutePath, PathUtils.externalNotificationsPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalNotificationsPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalNotificationsPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalPicturesPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES).absolutePath, PathUtils.externalPicturesPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalPicturesPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalPicturesPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalMoviesPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES).absolutePath, PathUtils.externalMoviesPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalMoviesPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalMoviesPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalDownloadsPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath, PathUtils.externalDownloadsPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalDownloadsPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalDownloadsPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalDcimPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM).absolutePath, PathUtils.externalDcimPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalDcimPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalDcimPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalDocumentsPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS).absolutePath, PathUtils.externalDocumentsPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalDocumentsPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalDocumentsPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppDataPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.externalCacheDir!!.parentFile!!.absolutePath, PathUtils.externalAppDataPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppDataPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalAppDataPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppCachePathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.externalCacheDir!!.absolutePath, PathUtils.externalAppCachePath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppCachePathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalAppCachePath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppFilesPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.getExternalFilesDir(null)!!.absolutePath, PathUtils.externalAppFilesPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppFilesPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalAppFilesPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppMusicPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.getExternalFilesDir(Environment.DIRECTORY_MUSIC)!!.absolutePath, PathUtils.externalAppMusicPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppMusicPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalAppMusicPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppPodcastsPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.getExternalFilesDir(Environment.DIRECTORY_PODCASTS)!!.absolutePath, PathUtils.externalAppPodcastsPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppPodcastsPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalAppPodcastsPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppRingtonesPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.getExternalFilesDir(Environment.DIRECTORY_RINGTONES)!!.absolutePath, PathUtils.externalAppRingtonesPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppRingtonesPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalAppRingtonesPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppAlarmsPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.getExternalFilesDir(Environment.DIRECTORY_ALARMS)!!.absolutePath, PathUtils.externalAppAlarmsPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppAlarmsPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalAppAlarmsPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppNotificationsPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.getExternalFilesDir(Environment.DIRECTORY_NOTIFICATIONS)!!.absolutePath, PathUtils.externalAppNotificationsPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppNotificationsPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalAppNotificationsPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppPicturesPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.getExternalFilesDir(Environment.DIRECTORY_PICTURES)!!.absolutePath, PathUtils.externalAppPicturesPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppPicturesPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalAppPicturesPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppMoviesPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.getExternalFilesDir(Environment.DIRECTORY_MOVIES)!!.absolutePath, PathUtils.externalAppMoviesPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppMoviesPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalAppMoviesPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppDownloadPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)!!.absolutePath, PathUtils.externalAppDownloadPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppDownloadPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalAppDownloadPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppDcimPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.getExternalFilesDir(Environment.DIRECTORY_DCIM)!!.absolutePath, PathUtils.externalAppDcimPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppDcimPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalAppDcimPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppDocumentsPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)!!.absolutePath, PathUtils.externalAppDocumentsPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppDocumentsPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalAppDocumentsPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppObbPathMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals((app.obbDir?.absolutePath ?: ""), PathUtils.externalAppObbPath)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAppObbPathUnavailableReturnsEmpty() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        try {
            assertEquals("", PathUtils.externalAppObbPath)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun rootPathExternalFirstMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(Environment.getExternalStorageDirectory().absolutePath, PathUtils.rootPathExternalFirst)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun appDataPathExternalFirstMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.externalCacheDir!!.parentFile!!.absolutePath, PathUtils.appDataPathExternalFirst)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun filesPathExternalFirstMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.getExternalFilesDir(null)!!.absolutePath, PathUtils.filesPathExternalFirst)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun cachePathExternalFirstMatchesPlatform() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(app.externalCacheDir!!.absolutePath, PathUtils.cachePathExternalFirst)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun databaseNameIsPreserved() {
        assertEquals(app.getDatabasePath("catalog.db").absolutePath, PathUtils.getInternalAppDbPath("catalog.db"))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun isSDCardEnableByEnvironmentBoundary() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        assertFalse(SDCardUtils.isSDCardEnableByEnvironment)
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertTrue(SDCardUtils.isSDCardEnableByEnvironment)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun sDCardPathByEnvironmentBoundary() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
        assertEquals("", SDCardUtils.sDCardPathByEnvironment)
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertEquals(Environment.getExternalStorageDirectory().absolutePath, SDCardUtils.sDCardPathByEnvironment)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalTotalSizeBoundary() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertTrue(SDCardUtils.externalTotalSize >= 0L)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun externalAvailableSizeBoundary() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertTrue(SDCardUtils.externalAvailableSize >= 0L)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun internalTotalSizeBoundary() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertTrue(SDCardUtils.internalTotalSize >= 0L)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun internalAvailableSizeBoundary() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        assertTrue(SDCardUtils.internalAvailableSize >= 0L)
    }
}
