/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 22:10
 * @version 2.5.0
 * @description: 内置图标的镜像声明
 *
 * 只有方向性图标声明 autoMirror，RTL 下才由 DuskVectorIcon 水平翻转；
 * 搜索、更多这类无方向图标翻转后语义会变，必须保持关闭。
 */
package com.lzq.dusk.ui.icon

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskIconsTest {
    @Test
    fun directionalIconsDeclareAutoMirror() {
        assertTrue("返回图标必须在 RTL 下镜像", DuskIcons.ArrowBack.autoMirror)
        assertTrue("前进图标必须在 RTL 下镜像", DuskIcons.ArrowForward.autoMirror)
    }

    @Test
    fun symmetricIconsStayUnmirrored() {
        assertFalse(DuskIcons.Search.autoMirror)
        assertFalse(DuskIcons.MoreVert.autoMirror)
        assertFalse(DuskIcons.Check.autoMirror)
        assertFalse(DuskIcons.Close.autoMirror)
        assertFalse(DuskIcons.ArrowDown.autoMirror)
    }
}
