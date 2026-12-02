package com.example.duskmvx.catalog.androidplatform

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.metaData.MetaDataUtils
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** 验证主代理合并的真实清单注册，不在测试中修改包管理器。 */
@RunWith(AndroidJUnit4::class)
class MetadataDeviceTest {
    @Test
    fun registeredApplicationAndComponentsExposeExactMetadata() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        DawnBridge.init(app)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            assertEquals("app", MetaDataUtils.getMetaDataInApp("catalog_android_platform_scope"))
            assertEquals("activity", MetaDataUtils.getMetaDataInActivity(CatalogMetadataActivity::class.java, "catalog_android_platform_scope"))
            assertEquals("activity", MetaDataUtils.getMetaDataInActivity(CatalogMetadataActivity(), "catalog_android_platform_scope"))
            assertEquals("service", MetaDataUtils.getMetaDataInService(CatalogMetadataService::class.java, "catalog_android_platform_scope"))
            assertEquals("service", MetaDataUtils.getMetaDataInService(CatalogMetadataService(), "catalog_android_platform_scope"))
            assertEquals("receiver", MetaDataUtils.getMetaDataInReceiver(CatalogMetadataReceiver::class.java, "catalog_android_platform_scope"))
            assertEquals("receiver", MetaDataUtils.getMetaDataInReceiver(CatalogMetadataReceiver(), "catalog_android_platform_scope"))
            assertEquals("null", MetaDataUtils.getMetaDataInApp("catalog_android_platform_missing"))
            assertEquals("null", MetaDataUtils.getMetaDataInActivity(CatalogMetadataActivity::class.java, "catalog_android_platform_missing"))
            assertEquals("null", MetaDataUtils.getMetaDataInService(CatalogMetadataService::class.java, "catalog_android_platform_missing"))
            assertEquals("null", MetaDataUtils.getMetaDataInReceiver(CatalogMetadataReceiver::class.java, "catalog_android_platform_missing"))
            assertEquals("", MetaDataUtils.getMetaDataInActivity(android.app.Activity::class.java, "catalog_android_platform_scope"))
            assertEquals("", MetaDataUtils.getMetaDataInService(android.app.Service::class.java, "catalog_android_platform_scope"))
            assertEquals("", MetaDataUtils.getMetaDataInReceiver(android.content.BroadcastReceiver::class.java, "catalog_android_platform_scope"))
        }
    }
}
