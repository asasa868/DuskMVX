package com.example.duskmvx.catalog.packageenvironment

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.content.pm.SigningInfo
import android.graphics.drawable.ColorDrawable
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.components.acivity.ActivityLifecycleImpl
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowPackageManager
import org.robolectric.util.ReflectionHelpers
import java.io.File

/** 为公开产物查询准备两个内存包，并恢复宿主和初始化状态。 */
abstract class PackageEnvironmentFixture {
    protected lateinit var app: Application
    protected lateinit var packages: ShadowPackageManager
    protected lateinit var host: PackageInfo
    protected lateinit var guest: PackageInfo
    private var previousHost: PackageInfo? = null
    private var previousApp: Application? = null
    protected val archive = ControlledArchiveFile(true)

    @Before
    fun preparePackageEnvironment() {
        app = RuntimeEnvironment.getApplication()
        assertEquals(HOST, app.packageName)
        packages = shadowOf(app.packageManager)
        previousHost = app.packageManager.getPackageInfo(HOST, PackageManager.GET_SIGNING_CERTIFICATES)
        previousApp = ReflectionHelpers.getStaticField(DawnBridge::class.java, "mApp")
        // 强制走首次初始化分支，避免开启崩溃处理器或日志执行器。
        ReflectionHelpers.setStaticField(DawnBridge::class.java, "mApp", null)
        DawnBridge.init(app)
        host = packageInfo(HOST, "只读宿主", "/task27-owned/host.apk", "2.7.1", 271, 10271,
            ApplicationInfo.FLAG_DEBUGGABLE, 0xff123456.toInt())
        guest = packageInfo(GUEST, "只读系统包", "/task27-owned/guest.apk", "4.2.0", 420, 10420,
            ApplicationInfo.FLAG_SYSTEM, 0xff654321.toInt())
        packages.installPackage(host)
        packages.installPackage(guest)
    }

    @After
    fun restorePackageEnvironment() {
        if (::packages.isInitialized) {
            packages.setPackageArchiveInfo(archive.absolutePath, null)
            packages.removePackage(GUEST)
            packages.removePackage(HOST)
            previousHost?.let(packages::installPackage)
            packages.setApplicationIcon(HOST, null)
            packages.setApplicationIcon(GUEST, null)
            packages.addDrawableResolution(HOST, ICON_ID, null)
            packages.addDrawableResolution(GUEST, ICON_ID, null)
        }
        if (::app.isInitialized) {
            ActivityLifecycleImpl.INSTANCE.unInit(app)
            ReflectionHelpers.setStaticField(DawnBridge::class.java, "mApp", previousApp)
        }
    }

    protected fun packageInfo(
        packageName: String, label: String, path: String, version: String, code: Int,
        uid: Int, flags: Int, color: Int
    ): PackageInfo {
        val drawable = ColorDrawable(color)
        packages.addDrawableResolution(packageName, ICON_ID, drawable)
        packages.setApplicationIcon(packageName, drawable)
        return PackageInfo().apply {
            this.packageName = packageName
            versionName = version
            setLongVersionCode(code.toLong())
            firstInstallTime = 1000L
            lastUpdateTime = 1000L
            applicationInfo = ApplicationInfo().apply {
                this.packageName = packageName
                nonLocalizedLabel = label
                sourceDir = path
                publicSourceDir = path
                this.uid = uid
                this.flags = flags
                enabled = true
                icon = ICON_ID
            }
            signingInfo = signingInfo(arrayOf(Signature(byteArrayOf(97, 98, 99))))
        }
    }

    protected fun signingInfo(current: Array<Signature>, history: Array<Signature>? = null): SigningInfo {
        val value = Shadow.newInstanceOf(SigningInfo::class.java)
        shadowOf(value).setSignatures(current)
        shadowOf(value).setPastSigningCertificates(history)
        return value
    }

    /** 只模拟文件存在性，不创建、读取或删除磁盘文件。 */
    protected class ControlledArchiveFile(private val present: Boolean) : File("task27-package-environment/archive.apk") {
        override fun isFile(): Boolean = present
        override fun exists(): Boolean = present
    }

    protected companion object {
        const val HOST = "com.example.duskmvx.gradual"
        const val GUEST = "com.example.task27.readonly.guest"
        const val MISSING = "com.example.task27.readonly.absent"
        const val ICON_ID = 0x7f7e0027
    }
}
