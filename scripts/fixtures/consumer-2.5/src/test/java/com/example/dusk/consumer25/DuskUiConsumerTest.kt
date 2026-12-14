/**
 * @projectName com.example.dusk.consumer25
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14
 * @version 2.5.0
 * @description: 可选 UI 制品的外部消费单元测试
 *
 * 验证发布制品中的版本标记与令牌可实际加载，不依赖 Android 运行时。
 */
package com.example.dusk.consumer25

import com.lzq.dusk.ui.DuskUi
import com.lzq.dusk.ui.token.DuskMotion
import com.lzq.dusk.ui.token.DuskSpacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskUiConsumerTest {
    @Test
    fun uiArtifactVersionMatchesConsumerVersion() {
        val consumerVersion = requireNotNull(System.getProperty("duskVersion"))
        assertEquals(PublishedVersion.runtimeVersion(consumerVersion, "2.5.0"), DuskUi.VERSION)
    }

    @Test
    fun uiTokensAreUsableFromPublishedArtifact() {
        assertTrue(DuskSpacing.md.value > 0f)
        assertTrue(DuskMotion.SHORT > 0)
    }
}
