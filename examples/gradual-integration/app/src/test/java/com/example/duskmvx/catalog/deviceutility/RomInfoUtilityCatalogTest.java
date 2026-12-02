package com.example.duskmvx.catalog.deviceutility;

import com.lzq.dawn.util.device.RomInfo;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * @projectName DuskMVX
 * @author Codex
 * @date 2026-11-30 03:53:10
 * @version 1.0
 * @description 补充品牌信息模型构造、可空属性写入与字符串格式，读取既有示例另行复用
 */
public class RomInfoUtilityCatalogTest {
    /** 默认构造只产生自有模型，不依赖品牌缓存或系统环境。 */
    @Test public void constructorStartsWithNullPropertiesAndDoesNotShareInstanceState() {
        RomInfo first = new RomInfo();
        RomInfo second = new RomInfo();
        assertNull(first.getName());
        assertNull(first.getVersion());
        first.setName("草稿甲");
        assertNull(second.getName());
        assertNull(second.getVersion());
    }

    /** 完整覆盖公开读写访问器，两个字段使用不同固定值，并保留空串与空值。 */
    @Test public void nullableNameAndVersionKeepIndependentValuesThroughBothAccessors() {
        RomInfo actual = new RomInfo();
        actual.setName("vendor-27");
        actual.setVersion("release-42");
        assertEquals("vendor-27", actual.getName());
        assertEquals("release-42", actual.getVersion());
        actual.setName("");
        actual.setVersion(null);
        assertEquals("", actual.getName());
        assertNull(actual.getVersion());
        actual.setName(null);
        actual.setVersion("");
        assertNull(actual.getName());
        assertEquals("", actual.getVersion());
    }

    /** 格式预期为独立固定字符串，不拼接被测字段来计算同一个答案。 */
    @Test public void stringRepresentationRetainsBothLabelsAndNullableValues() {
        RomInfo actual = new RomInfo();
        assertEquals("RomInfo{name=null, version=null}", actual.toString());
        actual.setName("vendor-27");
        actual.setVersion("release-42");
        assertEquals("RomInfo{name=vendor-27, version=release-42}", actual.toString());
        actual.setVersion(null);
        assertEquals("RomInfo{name=vendor-27, version=null}", actual.toString());
    }
}
