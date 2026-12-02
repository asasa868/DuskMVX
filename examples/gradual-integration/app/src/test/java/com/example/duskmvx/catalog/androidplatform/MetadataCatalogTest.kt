package com.example.duskmvx.catalog.androidplatform

import android.app.Application
import android.content.ComponentName
import android.os.Bundle
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.metaData.MetaDataUtils
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 此处包管理器由模拟夹具供给；真实注册声明另交主代理合并。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 33], application = Application::class)
class MetadataCatalogTest {
    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun installScopedPackageManagerFixtures() {
        DawnBridge.init(app)
        val pm = shadowOf(app.packageManager)
        pm.getInternalMutablePackageInfo(app.packageName).applicationInfo!!.metaData = metadata("app")
        pm.addActivityIfNotPresent(ComponentName(app, CatalogMetadataActivity::class.java)).metaData = metadata("activity")
        pm.addServiceIfNotPresent(ComponentName(app, CatalogMetadataService::class.java)).metaData = metadata("service")
        pm.addReceiverIfNotPresent(ComponentName(app, CatalogMetadataReceiver::class.java)).metaData = metadata("receiver")
    }

    @Test
    fun applicationMetadataPreservesTextNumbersAndMissingKeyContract() {
        assertEquals("app", MetaDataUtils.getMetaDataInApp("scope"))
        assertEquals("42", MetaDataUtils.getMetaDataInApp("number"))
        assertEquals("", MetaDataUtils.getMetaDataInApp("empty"))
        assertEquals("null", MetaDataUtils.getMetaDataInApp("missing"))
    }

    @Test
    fun activityClassReadsOnlyActivityBundle() {
        assertEquals("activity", MetaDataUtils.getMetaDataInActivity(CatalogMetadataActivity::class.java, "scope"))
        assertEquals("null", MetaDataUtils.getMetaDataInActivity(CatalogMetadataActivity::class.java, "missing"))
    }

    @Test
    fun activityInstanceDelegatesToItsRegisteredClass() {
        assertEquals("activity", MetaDataUtils.getMetaDataInActivity(CatalogMetadataActivity(), "scope"))
        assertEquals("null", MetaDataUtils.getMetaDataInActivity(CatalogMetadataActivity(), "missing"))
    }

    @Test
    fun serviceClassReadsOnlyServiceBundle() {
        assertEquals("service", MetaDataUtils.getMetaDataInService(CatalogMetadataService::class.java, "scope"))
        assertEquals("null", MetaDataUtils.getMetaDataInService(CatalogMetadataService::class.java, "missing"))
    }

    @Test
    fun serviceInstanceDelegatesToItsRegisteredClass() {
        assertEquals("service", MetaDataUtils.getMetaDataInService(CatalogMetadataService(), "scope"))
        assertEquals("null", MetaDataUtils.getMetaDataInService(CatalogMetadataService(), "missing"))
    }

    @Test
    fun receiverClassReadsOnlyReceiverBundle() {
        assertEquals("receiver", MetaDataUtils.getMetaDataInReceiver(CatalogMetadataReceiver::class.java, "scope"))
        assertEquals("null", MetaDataUtils.getMetaDataInReceiver(CatalogMetadataReceiver::class.java, "missing"))
    }

    @Test
    fun receiverInstanceDelegatesToItsRegisteredClass() {
        assertEquals("receiver", MetaDataUtils.getMetaDataInReceiver(CatalogMetadataReceiver(), "scope"))
        assertEquals("null", MetaDataUtils.getMetaDataInReceiver(CatalogMetadataReceiver(), "missing"))
    }

    @Test
    fun absentComponentsReturnEmptyStringsForEveryClassAndInstanceEntry() {
        shadowOf(app.packageManager).removePackage(app.packageName)
        assertEquals("", MetaDataUtils.getMetaDataInApp("scope"))
        assertEquals("", MetaDataUtils.getMetaDataInActivity(CatalogMetadataActivity::class.java, "scope"))
        assertEquals("", MetaDataUtils.getMetaDataInActivity(CatalogMetadataActivity(), "scope"))
        assertEquals("", MetaDataUtils.getMetaDataInService(CatalogMetadataService::class.java, "scope"))
        assertEquals("", MetaDataUtils.getMetaDataInService(CatalogMetadataService(), "scope"))
        assertEquals("", MetaDataUtils.getMetaDataInReceiver(CatalogMetadataReceiver::class.java, "scope"))
        assertEquals("", MetaDataUtils.getMetaDataInReceiver(CatalogMetadataReceiver(), "scope"))
    }

    @Test
    fun absentBundleKeepsPublishedNullPointerBoundaryExplicit() {
        val pm = shadowOf(app.packageManager)
        pm.getInternalMutablePackageInfo(app.packageName).applicationInfo!!.metaData = null
        assertThrows(NullPointerException::class.java) { MetaDataUtils.getMetaDataInApp("scope") }
    }

    private fun metadata(scope: String) = Bundle().apply {
        putString("scope", scope)
        putInt("number", 42)
        putString("empty", "")
    }
}
