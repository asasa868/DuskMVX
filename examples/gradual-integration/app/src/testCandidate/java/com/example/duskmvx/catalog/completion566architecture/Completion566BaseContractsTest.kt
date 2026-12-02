package com.example.duskmvx.catalog.completion566architecture

import com.lzq.dawn.base.app.BaseApplication
import com.lzq.dawn.base.controller.BaseRootViewModel
import com.lzq.dawn.base.model.BaseRootRepository
import com.lzq.dawn.mvi.view.m.BaseMviRepository
import com.example.duskmvx.gradual.ExistingApplication
import com.lzq.dawn.mvvm.m.BaseMvvmRepository
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 经公开构造器与外部子类直接调用核对 Application、控制器与仓库基类；未编译未执行。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = ExistingApplication::class)
class Completion566BaseContractsTest {

    private class Completion566RootRepository : BaseRootRepository()

    /**
     * 匿名外部子类的构造器直接调用 BaseApplication()，网络钩子可被重写并逐次收到实参。
     */
    @Test
    fun baseApplicationConstructorAndNetworkHookAreDirectlyCallable() {
        val application = object : BaseApplication() {
            val states = mutableListOf<Boolean>()

            override fun isNetWorkConnected(isConnected: Boolean) {
                states += isConnected
                super.isNetWorkConnected(isConnected)
            }
        }

        assertEquals(0, application.states.size)
        application.isNetWorkConnected(true)
        application.isNetWorkConnected(false)
        assertEquals(listOf(true, false), application.states)
    }

    /**
     * BaseRootViewModel 的公开构造器可被匿名子类直接调用，createModel 由子类返回自有仓库。
     */
    @Test
    fun baseRootViewModelConstructorOwnsItsRepository() {
        val repository = Completion566RootRepository()
        val model = object : BaseRootViewModel<Completion566RootRepository>() {
            override fun createModel(): Completion566RootRepository = repository
        }

        assertSame(repository, model.createModel())
    }

    /**
     * BaseRootRepository 的公开构造器可直接实例化，Flow 入口产出固定序列。
     */
    @Test
    fun baseRootRepositoryConstructorProvidesFlowEntry() = runBlocking {
        val repository = object : BaseRootRepository() {}

        val values = repository.requestToFlow<Int> {
            emit(5)
            emit(6)
        }.toList()

        assertEquals(listOf(5, 6), values)
    }

    /**
     * BaseMviRepository 可作为声明类型使用，匿名子类构造后仍具备仓库入口。
     */
    @Test
    fun baseMviRepositoryTypeAndConstructorAreUsable() {
        val repository: BaseMviRepository = object : BaseMviRepository() {}

        assertTrue(repository is BaseMviRepository)
        assertNotNull(repository.requestToFlow<Int> { emit(7) })
    }

    /**
     * BaseMvvmRepository 的公开构造器可被匿名子类直接调用，Flow 入口产出固定值。
     */
    @Test
    fun baseMvvmRepositoryConstructorProvidesFlowEntry() = runBlocking {
        val repository = object : BaseMvvmRepository() {}

        val values = repository.requestToFlow<Int> { emit(8) }.toList()

        assertEquals(listOf(8), values)
    }
}
