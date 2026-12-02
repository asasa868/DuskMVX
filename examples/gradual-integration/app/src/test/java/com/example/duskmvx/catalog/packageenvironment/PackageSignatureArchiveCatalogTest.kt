package com.example.duskmvx.catalog.packageenvironment

import android.app.Application
import android.content.pm.Signature
import android.graphics.drawable.ColorDrawable
import com.lzq.dawn.util.app.AppInfo
import com.lzq.dawn.util.app.AppUtils
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** 使用固定签名字节和内存归档演示签名、摘要和归档信息查询。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 33], application = Application::class)
class PackageSignatureArchiveCatalogTest : PackageEnvironmentFixture() {
    @Test
    fun currentAndNamedSignaturesReturnFixedBytes() {
        assertSignatureBytes(AppUtils.appSignatures, byteArrayOf(97, 98, 99))
        assertSignatureBytes(AppUtils.getAppSignatures(HOST), byteArrayOf(97, 98, 99))
        assertSignatureBytes(AppUtils.getAppSignatures(GUEST), byteArrayOf(97, 98, 99))
    }

    @Test
    fun digestPropertiesMatchIndependentKnownAnswerVectors() {
        assertEquals(listOf("A9:99:3E:36:47:06:81:6A:BA:3E:25:71:78:50:C2:6C:9C:D0:D8:9D"), AppUtils.appSignaturesSHA1)
        assertEquals(listOf("BA:78:16:BF:8F:01:CF:EA:41:41:40:DE:5D:AE:22:23:B0:03:61:A3:96:17:7A:9C:B4:10:FF:61:F2:00:15:AD"), AppUtils.appSignaturesSHA256)
        assertEquals(listOf("90:01:50:98:3C:D2:4F:B0:D6:96:3F:7D:28:E1:7F:72"), AppUtils.appSignaturesMD5)
    }

    @Test
    fun namedDigestsMatchIndependentKnownAnswerVectors() {
        assertEquals(listOf("A9:99:3E:36:47:06:81:6A:BA:3E:25:71:78:50:C2:6C:9C:D0:D8:9D"), AppUtils.getAppSignaturesSHA1(GUEST))
        assertEquals(listOf("BA:78:16:BF:8F:01:CF:EA:41:41:40:DE:5D:AE:22:23:B0:03:61:A3:96:17:7A:9C:B4:10:FF:61:F2:00:15:AD"), AppUtils.getAppSignaturesSHA256(GUEST))
        assertEquals(listOf("90:01:50:98:3C:D2:4F:B0:D6:96:3F:7D:28:E1:7F:72"), AppUtils.getAppSignaturesMD5(GUEST))
    }

    @Test
    fun multipleCurrentSignersAndRotationHistoryUseTheirRespectiveBranches() {
        guest.signingInfo = signingInfo(arrayOf(Signature(byteArrayOf(1, 2)), Signature(byteArrayOf(3, 4))))
        packages.installPackage(guest)

        assertSignatureBytes(AppUtils.getAppSignatures(GUEST), byteArrayOf(1, 2), byteArrayOf(3, 4))

        guest.signingInfo = signingInfo(arrayOf(Signature(byteArrayOf(5, 6))),
            arrayOf(Signature(byteArrayOf(7, 8)), Signature(byteArrayOf(5, 6))))
        packages.installPackage(guest)

        assertSignatureBytes(AppUtils.getAppSignatures(GUEST), byteArrayOf(7, 8), byteArrayOf(5, 6))
    }

    @Test
    fun nullBlankAndAbsentSignatureQueriesReturnEmptyResults() {
        for (name in listOf(null, "", " \t\n", MISSING)) {
            assertNull(AppUtils.getAppSignatures(name as String?))
        }
        for (name in listOf("", " \t\n", MISSING)) {
            assertEquals(emptyList<String>(), AppUtils.getAppSignaturesSHA1(name))
            assertEquals(emptyList<String>(), AppUtils.getAppSignaturesSHA256(name))
            assertEquals(emptyList<String>(), AppUtils.getAppSignaturesMD5(name))
        }
        assertNull(AppUtils.getAppSignatures(null as File?))
        assertNull(AppUtils.getAppSignatures(File("task27-package-environment/absent.apk")))
    }

    @Test
    fun emptySigningHistoryReturnsEmptyDigestLists() {
        guest.signingInfo = signingInfo(emptyArray())
        packages.installPackage(guest)

        assertSignatureBytes(AppUtils.getAppSignatures(GUEST))
        assertEquals(emptyList<String>(), AppUtils.getAppSignaturesSHA1(GUEST))
        assertEquals(emptyList<String>(), AppUtils.getAppSignaturesSHA256(GUEST))
        assertEquals(emptyList<String>(), AppUtils.getAppSignaturesMD5(GUEST))
    }

    @Test
    fun archiveFileSignaturesReturnFixedBytesAndBothSigningBranches() {
        val info = packageInfo(GUEST, "只读归档", "/task27-owned/archive-original.apk", "7.3.0",
            730, 10730, 0, 0xff765432.toInt())
        packages.setPackageArchiveInfo(archive.absolutePath, info)

        val archiveSignatures = requireNotNull(AppUtils.getAppSignatures(archive))
        assertEquals(1, archiveSignatures.size)
        assertArrayEquals(byteArrayOf(97, 98, 99), archiveSignatures[0].toByteArray())

        info.signingInfo = signingInfo(arrayOf(Signature(byteArrayOf(11)), Signature(byteArrayOf(12))))
        val multipleArchiveSignatures = requireNotNull(AppUtils.getAppSignatures(archive))
        assertEquals(2, multipleArchiveSignatures.size)
        assertArrayEquals(byteArrayOf(11), multipleArchiveSignatures[0].toByteArray())
        assertArrayEquals(byteArrayOf(12), multipleArchiveSignatures[1].toByteArray())

        info.signingInfo = signingInfo(arrayOf(Signature(byteArrayOf(13))),
            arrayOf(Signature(byteArrayOf(14)), Signature(byteArrayOf(13))))
        val rotatedArchiveSignatures = requireNotNull(AppUtils.getAppSignatures(archive))
        assertEquals(2, rotatedArchiveSignatures.size)
        assertArrayEquals(byteArrayOf(14), rotatedArchiveSignatures[0].toByteArray())
        assertArrayEquals(byteArrayOf(13), rotatedArchiveSignatures[1].toByteArray())
    }

    @Test
    fun archiveStringQueryReturnsFixedPackageMetadata() {
        prepareArchive()

        val actual = AppUtils.getApkInfo(archive.absolutePath)

        assertNotNull(actual)
        assertEquals("com.example.task27.readonly.guest", requireNotNull(actual).packageName)
        assertEquals("只读归档", requireNotNull(actual).name)
        assertEquals("7.3.0", requireNotNull(actual).versionName)
        assertEquals(730, requireNotNull(actual).versionCode)
        assertEquals(archive.absolutePath, requireNotNull(actual).packagePath)
        assertFalse(requireNotNull(actual).isSystem)
        assertEquals(0xff765432.toInt(), (requireNotNull(actual).icon as ColorDrawable).color)
    }

    @Test
    fun archiveFileQueryReturnsFixedPackageMetadata() {
        prepareArchive()

        val actual = AppUtils.getApkInfo(archive)

        assertNotNull(actual)
        assertEquals("com.example.task27.readonly.guest", requireNotNull(actual).packageName)
        assertEquals("只读归档", requireNotNull(actual).name)
        assertEquals("7.3.0", requireNotNull(actual).versionName)
        assertEquals(730, requireNotNull(actual).versionCode)
        assertEquals(archive.absolutePath, requireNotNull(actual).packagePath)
        assertFalse(requireNotNull(actual).isSystem)
        assertEquals(0xff765432.toInt(), (requireNotNull(actual).icon as ColorDrawable).color)
    }

    @Test
    fun nullBlankUnknownAndNonFileArchivesReturnNull() {
        assertNull(AppUtils.getApkInfo(null as String?))
        assertNull(AppUtils.getApkInfo(""))
        assertNull(AppUtils.getApkInfo(" \t\n"))
        assertNull(AppUtils.getApkInfo("task27-package-environment/absent.apk"))
        assertNull(AppUtils.getApkInfo(null as File?))
        assertNull(AppUtils.getApkInfo(ControlledArchiveFile(false)))
        assertNull(AppUtils.getApkInfo(archive))
    }

    private fun prepareArchive() {
        packages.setPackageArchiveInfo(archive.absolutePath, packageInfo(GUEST, "只读归档",
            "/task27-owned/archive-original.apk", "7.3.0", 730, 10730, 0, 0xff765432.toInt()))
    }

    private fun assertArchiveInfo(value: AppInfo?) {
        val actual = requireNotNull(value)
        assertEquals("com.example.task27.readonly.guest", actual.packageName)
        assertEquals("只读归档", actual.name)
        assertEquals("7.3.0", actual.versionName)
        assertEquals(730, actual.versionCode)
        assertEquals(archive.absolutePath, actual.packagePath)
        assertFalse(actual.isSystem)
        assertEquals(0xff765432.toInt(), (actual.icon as ColorDrawable).color)
    }

    private fun assertSignatureBytes(actual: Array<Signature>?, vararg expected: ByteArray) {
        requireNotNull(actual)
        assertEquals(expected.size, actual.size)
        expected.forEachIndexed { index, bytes -> assertArrayEquals(bytes, actual[index].toByteArray()) }
    }
}
