/**
 * @projectName com.example.dusk.consumer27
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15
 * @version 2.7.0
 * @description: 2.7 公开契约的外部消费示例
 *
 * 覆盖表单校验、品牌配色与分页恢复游标，代表 2.7 宿主的既有调用方式。
 */
package com.example.dusk.consumer27

import androidx.compose.ui.graphics.Color
import com.lzq.dusk.ui.component.action.DuskAction
import com.lzq.dusk.ui.form.DuskFormController
import com.lzq.dusk.ui.form.DuskFormRule
import com.lzq.dusk.ui.theme.DuskBrandPalette

/** 2.7 宿主的表单与主题调用，不依赖 2.7 新增模块。 */
object Runtime27Sample {
    /** 创建带必填与长度校验的标题表单。 */
    fun noteForm(): DuskFormController = DuskFormController().apply {
        register("title", "", DuskFormRule.required("请输入标题"), DuskFormRule.matches(Regex(".{2,40}"), "标题需要二至四十字"))
        register("body", "", DuskFormRule.required("请输入正文"))
    }

    /** 使用品牌种子色生成亮暗两套配色。 */
    fun palette(seed: Color = Color(0xFF146C63)): DuskBrandPalette = DuskBrandPalette(seed)

    /** 2.7 的菜单操作默认可用，禁用项由业务状态设置。 */
    fun actions() = listOf(DuskAction("保存") {}, DuskAction("归档", enabled = false) {})
}
