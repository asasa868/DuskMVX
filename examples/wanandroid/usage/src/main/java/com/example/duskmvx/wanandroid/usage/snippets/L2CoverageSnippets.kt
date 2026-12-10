/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 14:07
 * @version 1.7.0
 * @description: L2 工具覆盖示例
 *
 * 覆盖路径、转换、编码、正则与时间常量等 L2 工具成员。
 */
package com.example.duskmvx.wanandroid.usage.snippets

import com.lzq.dawn.DawnConstants
import com.lzq.dawn.util.convert.ConvertUtils
import com.lzq.dawn.util.encode.EncodeUtils
import com.lzq.dawn.util.file.PathUtils
import com.lzq.dawn.util.regex.RegexUtils
import com.lzq.dawn.util.time.TimeConstants
import java.io.ByteArrayInputStream

/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 15:20
 * @version 1.7.0
 * @description: 按需工具补充片段：路径清单、转换、编码、正则与时间常量
 *
 * 这些入口在特定业务中才用到，因此集中为一组只读调用，便于按需执行；
 * 访问路径属性会创建对应目录，执行时需保证应用已初始化。
 */

// region snippet:coverage.paths
/** 全部公开目录入口；外部优先项在外部存储不可用时回落到内部目录。 */
fun pathCatalogSurface(): List<String> = listOf(
    PathUtils.internalAppDataPath,
    PathUtils.internalAppCodeCacheDir,
    PathUtils.internalAppDbsPath,
    PathUtils.internalAppSpPath,
    PathUtils.internalAppNoBackupFilesPath,
    PathUtils.externalAppDataPath,
    PathUtils.externalAppMusicPath,
    PathUtils.externalAppPodcastsPath,
    PathUtils.externalAppRingtonesPath,
    PathUtils.externalAppAlarmsPath,
    PathUtils.externalAppNotificationsPath,
    PathUtils.externalAppPicturesPath,
    PathUtils.externalAppMoviesPath,
    PathUtils.externalAppDownloadPath,
    PathUtils.externalAppDcimPath,
    PathUtils.externalAppDocumentsPath,
    PathUtils.externalAppObbPath,
    PathUtils.rootPathExternalFirst,
    PathUtils.appDataPathExternalFirst,
    PathUtils.filesPathExternalFirst,
    PathUtils.cachePathExternalFirst,
)
// endregion snippet:coverage.paths

// region snippet:coverage.convert
/** 字节、字符串、流、容量、时长与尺寸之间的公开转换。 */
fun convertSurface(): String {
    val bytes = ConvertUtils.string2Bytes("暮光")
    val text = ConvertUtils.bytes2String(byteArrayOf(1, 2))
    val hex = ConvertUtils.hexString2Bytes("0A0B")
    val stream = ConvertUtils.string2InputStream("暮光", "UTF-8")
    val backBytes = ConvertUtils.inputStream2Bytes(ByteArrayInputStream(byteArrayOf(1)))
    val backText = ConvertUtils.inputStream2String(ByteArrayInputStream(byteArrayOf(1)), "UTF-8")
    val memory = ConvertUtils.memorySize2Byte(1, DawnConstants.MemoryConstants.KB)
    val sizeText = ConvertUtils.byte2FitMemorySize(1536)
    val span = ConvertUtils.timeSpan2Millis(2, TimeConstants.SEC)
    val spanText = ConvertUtils.millis2FitTimeSpan(1200, 2)
    val dp = ConvertUtils.px2dp(16f)
    val sp = ConvertUtils.px2sp(16f)
    val px = ConvertUtils.sp2px(16f)
    check(bytes != null && text != null && hex.isNotEmpty() && stream != null)
    check(backBytes != null && backText.isNotEmpty() && memory == 1024L)
    check(sizeText.isNotEmpty() && span == 2000L && spanText != null)
    check(dp >= 0 && sp >= 0 && px >= 0)
    return "转换工具调用完成"
}
// endregion snippet:coverage.convert

// region snippet:coverage.encode-regex
/** URL、Base64、HTML 与二进制的编码解码。 */
fun encodeSurface(): String {
    val base64 = EncodeUtils.base64Encode("暮光")
    val url = EncodeUtils.urlEncode("暮光 阅读")
    val urlBack = EncodeUtils.urlDecode(url)
    val html = EncodeUtils.htmlEncode("<b>暮光</b>")
    val htmlBack = EncodeUtils.htmlDecode(html)
    val binary = EncodeUtils.binaryEncode("A")
    val binaryBack = EncodeUtils.binaryDecode(binary)
    check(base64.isNotEmpty() && urlBack == "暮光 阅读")
    check(htmlBack.toString().contains("暮光") && binaryBack == "A")
    return "编码工具调用完成"
}

/** 常用校验与批量匹配替换。 */
fun regexSurface(): String {
    check(RegexUtils.isMatch("\\d+", "123"))
    check(RegexUtils.getMatches("\\d+", "a1b2").size == 2)
    check(RegexUtils.getReplaceAll("a1b2", "\\d", "#") == "a#b#")
    check(RegexUtils.isMobileSimple("13800138000"))
    check(RegexUtils.isMobileExact("13800138000"))
    check(RegexUtils.isIDCard18Exact("11010519491231002X"))
    check(RegexUtils.isIP("127.0.0.1"))
    check(RegexUtils.isURL("https://example.com"))
    return "正则工具调用完成"
}
// endregion snippet:coverage.encode-regex

// region snippet:coverage.time-constants
/** 时间单位常量可直接用于换算，避免魔法数字。 */
fun timeConstantsSurface(): Int =
    TimeConstants.MSEC + TimeConstants.SEC + TimeConstants.MIN + TimeConstants.HOUR + TimeConstants.DAY
// endregion snippet:coverage.time-constants
