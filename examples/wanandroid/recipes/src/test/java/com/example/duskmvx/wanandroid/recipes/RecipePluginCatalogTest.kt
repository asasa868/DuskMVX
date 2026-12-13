/**
 * @projectName com.example.duskmvx.wanandroid.recipes
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 插件模板 SPI 合规性测试
 */
package com.example.duskmvx.wanandroid.recipes

import com.lzq.dusk.core.plugin.InitStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** 校验三个模板满足 DEFERRED、零依赖与 id 唯一。 */
class RecipePluginCatalogTest {
    @Test
    fun `模板全部是延迟阶段`() {
        RecipePluginCatalog.plugins.forEach { plugin ->
            assertEquals("${plugin.id} 必须延迟安装", InitStage.DEFERRED, plugin.stage)
        }
    }

    @Test
    fun `模板不依赖其它插件`() {
        RecipePluginCatalog.plugins.forEach { plugin ->
            assertTrue("${plugin.id} 不应声明依赖", plugin.dependencies.isEmpty())
        }
    }

    @Test
    fun `模板 id 唯一且不与内置冲突`() {
        val ids = RecipePluginCatalog.plugins.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        RecipePluginCatalog.requireNoBuiltInConflict()
    }

    @Test
    fun `每次创建独立配置`() {
        assertNotSame(LocationPlugin.createConfig(), LocationPlugin.createConfig())
        assertNotSame(SharePlugin.createConfig(), SharePlugin.createConfig())
        assertNotSame(PayPlugin.createConfig(), PayPlugin.createConfig())
    }
}
