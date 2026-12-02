package com.example.duskmvx.catalog.io

/**
 * @projectName DuskMVX
 * @version 公开依赖零点零三十二
 * @description 专属类型保证格式化器注册与移除不影响其他消费者。
 */
internal class CatalogLogValue(val number: Int) {
    /** 提供移除自定义格式化器后的独立固定预期。 */
    override fun toString(): String = "原始值"
}
