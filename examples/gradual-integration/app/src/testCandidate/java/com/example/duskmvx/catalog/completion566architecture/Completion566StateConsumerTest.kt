package com.example.duskmvx.catalog.completion566architecture

import com.lzq.dawn.base.state.BaseViewState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 经公开单例直接调用核对 equals 与 hashCode 的固定契约；未编译未执行。
 */
class Completion566StateConsumerTest {

    /**
     * Default 为公开单例，只与自身相等，哈希值在同一实例上保持稳定。
     */
    @Test
    fun defaultEqualsRejectsOtherSubtypesAndHashCodeStaysStable() {
        val hash = BaseViewState.Default.hashCode()

        assertTrue(BaseViewState.Default.equals(BaseViewState.Default))
        assertFalse(BaseViewState.Default.equals(BaseViewState.Loading))
        assertFalse(BaseViewState.Default.equals(null))
        assertEquals(hash, BaseViewState.Default.hashCode())
    }

    /**
     * Loading 单例与 Default 互不相等，同一实例的哈希值可重复读取。
     */
    @Test
    fun loadingEqualsRejectsOtherSubtypesAndHashCodeStaysStable() {
        val hash = BaseViewState.Loading.hashCode()

        assertTrue(BaseViewState.Loading.equals(BaseViewState.Loading))
        assertFalse(BaseViewState.Loading.equals(BaseViewState.Default))
        assertFalse(BaseViewState.Loading.equals(null))
        assertEquals(hash, BaseViewState.Loading.hashCode())
    }

    /**
     * Success 单例与 Empty 互不相等，同一实例的哈希值可重复读取。
     */
    @Test
    fun successEqualsRejectsOtherSubtypesAndHashCodeStaysStable() {
        val hash = BaseViewState.Success.hashCode()

        assertTrue(BaseViewState.Success.equals(BaseViewState.Success))
        assertFalse(BaseViewState.Success.equals(BaseViewState.Empty))
        assertFalse(BaseViewState.Success.equals(null))
        assertEquals(hash, BaseViewState.Success.hashCode())
    }

    /**
     * Empty 单例与 Result 互不相等，同一实例的哈希值可重复读取。
     */
    @Test
    fun emptyEqualsRejectsOtherSubtypesAndHashCodeStaysStable() {
        val hash = BaseViewState.Empty.hashCode()

        assertTrue(BaseViewState.Empty.equals(BaseViewState.Empty))
        assertFalse(BaseViewState.Empty.equals(BaseViewState.Result))
        assertFalse(BaseViewState.Empty.equals(null))
        assertEquals(hash, BaseViewState.Empty.hashCode())
    }

    /**
     * Result 单例与 Success 互不相等，载荷可变不影响单例身份与哈希稳定性。
     */
    @Test
    fun resultEqualsRejectsOtherSubtypesAndHashCodeStaysStable() {
        val hash = BaseViewState.Result.hashCode()

        assertTrue(BaseViewState.Result.equals(BaseViewState.Result))
        assertFalse(BaseViewState.Result.equals(BaseViewState.Success))
        assertFalse(BaseViewState.Result.equals(null))
        assertEquals(hash, BaseViewState.Result.hashCode())
    }
}
