/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 01:25
 * @version 2.0.0
 * @description: 系统工具测试
 *
 * 覆盖网络监视器启停幂等、系统栏内边距读取与分区存储 Uri 流式拷贝。
 */
package com.lzq.dusk.core.system

import android.app.Application
import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.ConnectivityManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.view.WindowInsetsCompat
import androidx.core.graphics.Insets
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.system.AndroidNetworkMonitor
import com.lzq.dusk.core.system.DuskNetworkType
import com.lzq.dusk.core.system.ScopedStorageUriHelper
import com.lzq.dusk.core.ui.SystemBarInsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
class SystemToolsTest {
    private val application: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun networkMonitorStartAndStopAreIdempotent() {
        val monitor = AndroidNetworkMonitor(application)
        val connectivityManager = application.getSystemService(ConnectivityManager::class.java)
        val registeredBefore = Shadows.shadowOf(connectivityManager).networkCallbacks.size

        assertEquals(DuskNetworkType.UNKNOWN, monitor.networkType.value)
        assertFalse(monitor.isConnected.value)

        monitor.start()
        monitor.start()
        assertEquals(
            "重复启动只允许保留一个系统网络回调",
            registeredBefore + 1,
            Shadows.shadowOf(connectivityManager).networkCallbacks.size,
        )

        monitor.stop()
        monitor.stop()
        assertEquals(
            "重复停止必须彻底注销系统网络回调",
            registeredBefore,
            Shadows.shadowOf(connectivityManager).networkCallbacks.size,
        )
    }

    @Test
    fun systemBarInsetsReadAllEdges() {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(10, 20, 30, 40))
            .build()

        val result = SystemBarInsets.from(insets)

        assertEquals(20, result.statusBarTop)
        assertEquals(40, result.navigationBarBottom)
        assertEquals(10, result.left)
        assertEquals(30, result.right)
    }

    @Test
    fun uriHelperStreamsContentToOutputStream() {
        val resolver = application.contentResolver
        val uri = Uri.parse("content://com.lzq.dusk.test/payload")
        Shadows.shadowOf(resolver).registerInputStream(uri, ByteArrayInputStream("流式内容".toByteArray()))
        val output = ByteArrayOutputStream()

        val copied = ScopedStorageUriHelper.copyTo(resolver, uri, output)

        assertEquals("流式内容".toByteArray().size.toLong(), copied)
        assertEquals("流式内容", output.toString(Charsets.UTF_8.name()))
    }

    @Test
    fun uriHelperReadsDisplayNameSizeAndMimeType() {
        val resolver: ContentResolver = application.contentResolver
        val authority = "com.lzq.dusk.metadata"
        registerMetadataProvider(authority)
        val uri = Uri.parse("content://$authority/document/1")

        assertEquals("报告.pdf", ScopedStorageUriHelper.queryDisplayName(resolver, uri))
        assertEquals(2048L, ScopedStorageUriHelper.querySize(resolver, uri) ?: -1L)
        assertEquals("application/pdf", ScopedStorageUriHelper.queryMimeType(resolver, uri))
    }

    /** 注册一个只提供元数据查询的测试内容提供者。 */
    private fun registerMetadataProvider(authority: String) {
        val provider = object : ContentProvider() {
            override fun onCreate(): Boolean = true

            override fun query(
                uri: Uri,
                projection: Array<out String>?,
                selection: String?,
                selectionArgs: Array<out String>?,
                sortOrder: String?,
            ): Cursor {
                val cursor = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE))
                cursor.addRow(arrayOf<Any?>("报告.pdf", 2048L))
                return cursor
            }

            override fun getType(uri: Uri): String = "application/pdf"

            override fun insert(uri: Uri, values: ContentValues?): Uri? = null

            override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

            override fun update(
                uri: Uri,
                values: ContentValues?,
                selection: String?,
                selectionArgs: Array<out String>?,
            ): Int = 0
        }
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal(authority, provider)
    }
}
