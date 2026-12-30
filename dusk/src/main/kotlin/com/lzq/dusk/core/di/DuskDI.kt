/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 19:05
 * @version 2.0.0
 * @description: 零反射轻量依赖容器
 *
 * 以 `KClass` + 可选 tag 作为键，不依赖注解处理器、反射或类加载顺序；
 * 立即实例、懒单例与工厂三种注册方式语义清晰，重复注册时宿主后写实现直接覆盖默认实现。
 */
package com.lzq.dusk.core.di

import androidx.annotation.AnyThread
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.lzq.dusk.core.i18n.DuskErrorText
import java.util.concurrent.ConcurrentHashMap
import kotlin.jvm.javaObjectType
import kotlin.reflect.KClass

/**
 * 线程安全的零反射依赖容器。
 *
 * 键由「类型 + 可选 tag」组成，因此同一类型的多实例可通过 tag 区分；
 * 同键重复注册遵循「宿主优先」原则，后注册的绑定覆盖先注册的绑定。
 */
@AnyThread
class DuskDI {
    /** 绑定键：类型与可选标签共同定位一个实例。 */
    private data class Key(val type: KClass<*>, val tag: String?)

    /** 单个绑定的解析策略。 */
    private sealed interface Binding {
        class Instance(val value: Any, val scopeKey: String?) : Binding
        class LazyValue(val value: Lazy<Any>, val scopeKey: String?) : Binding
        class Factory(val create: () -> Any, val scopeKey: String?) : Binding
    }

    private val bindings = ConcurrentHashMap<Key, Binding>()

    /**
     * 注册一个已经创建好的实例。
     *
     * 同类型同 tag 重复注册时后写覆盖先写，用于宿主替换框架默认实现。
     */
    fun <T : Any> put(type: KClass<T>, instance: T, tag: String? = null) {
        bindings[Key(type, tag)] = Binding.Instance(instance, null)
    }

    /**
     * 注册懒单例，首次 [find] 时才创建实例，且全局只创建一次。
     *
     * @throws IllegalStateException 工厂返回空值时抛出。
     */
    fun <T : Any> lazyPut(type: KClass<T>, tag: String? = null, factory: () -> T) {
        val lazyValue = lazy(LazyThreadSafetyMode.SYNCHRONIZED) { factory() }
        bindings[Key(type, tag)] = Binding.LazyValue(lazyValue, null)
    }

    /** 注册工厂绑定，每次 [find] 都新建实例。 */
    fun <T : Any> factory(type: KClass<T>, tag: String? = null, factory: () -> T) {
        bindings[Key(type, tag)] = Binding.Factory(factory, null)
    }

    /**
     * 读取绑定，缺失时抛出带类型与 tag 的明确异常。
     *
     * @throws IllegalStateException 绑定不存在时抛出。
     */
    fun <T : Any> find(type: KClass<T>, tag: String? = null): T {
        val binding = bindings[Key(type, tag)]
            ?: throw IllegalStateException(
                DuskErrorText.resolveKey(
                    "dusk_error_di_dependency_binding_not_found_type_tag_register",
                    type.qualifiedName,
                    tag,
                ),
            )
        return resolve(binding, type, tag)
    }

    /** 读取绑定，缺失时返回空值。 */
    fun <T : Any> findOrNull(type: KClass<T>, tag: String? = null): T? =
        bindings[Key(type, tag)]?.let { resolve(it, type, tag) }

    /** 判断给定类型与 tag 是否存在绑定。 */
    fun contains(type: KClass<*>, tag: String? = null): Boolean = bindings.containsKey(Key(type, tag))

    /** 移除绑定，返回是否确实移除了某个绑定。 */
    fun remove(type: KClass<*>, tag: String? = null): Boolean = bindings.remove(Key(type, tag)) != null

    /** 返回当前全部绑定键的去标识化数量，供诊断使用。 */
    fun size(): Int = bindings.size

    /**
     * 返回全部绑定的脱敏快照。
     *
     * 只包含类型全名、tag 与绑定种类，绝不解析或读取实例值。
     */
    internal fun bindingSnapshot(): List<DuskDIBindingInfo> = bindings.entries
        .map { (key, binding) ->
            DuskDIBindingInfo(
                type = key.type.qualifiedName ?: key.type.java.name,
                tag = key.tag,
                kind = when (binding) {
                    is Binding.Instance -> "INSTANCE"
                    is Binding.LazyValue -> "LAZY"
                    is Binding.Factory -> "FACTORY"
                },
            )
        }
        .sortedWith(compareBy({ it.type }, { it.tag ?: "" }))

    /**
     * 清理某个作用域下的全部绑定。
     *
     * 作用域键由 [scopeKeyOf] 生成，页面销毁时自动回收，避免长生命周期容器持有页面对象。
     */
    fun clearScope(scopeKey: String) {
        bindings.entries.removeAll { (_, binding) -> binding.scopeKey() == scopeKey }
    }

    /** 清空全部绑定。 */
    fun clearAll() {
        bindings.clear()
    }

    /**
     * 注册与 [owner] 同生命周期的实例，[LifecycleOwner] 销毁时自动回收。
     *
     * 若 owner 已经处于 `DESTROYED` 状态，则立即回收，不再写入容器。
     */
    fun <T : Any> putScoped(owner: LifecycleOwner, type: KClass<T>, instance: T, tag: String? = null) {
        val key = scopeKeyOf(owner)
        if (owner.lifecycle.currentState == Lifecycle.State.DESTROYED) return
        bindings[Key(type, tag)] = Binding.Instance(instance, key)
        observeDestroy(owner, key)
    }

    /** 注册与 [owner] 同生命周期的懒单例，[LifecycleOwner] 销毁时自动回收。 */
    fun <T : Any> lazyPutScoped(
        owner: LifecycleOwner,
        type: KClass<T>,
        tag: String? = null,
        factory: () -> T,
    ) {
        val key = scopeKeyOf(owner)
        if (owner.lifecycle.currentState == Lifecycle.State.DESTROYED) return
        bindings[Key(type, tag)] = Binding.LazyValue(lazy(LazyThreadSafetyMode.SYNCHRONIZED) { factory() }, key)
        observeDestroy(owner, key)
    }

    /** 注册与 [owner] 同生命周期的工厂绑定，[LifecycleOwner] 销毁时自动回收。 */
    fun <T : Any> factoryScoped(
        owner: LifecycleOwner,
        type: KClass<T>,
        tag: String? = null,
        factory: () -> T,
    ) {
        val key = scopeKeyOf(owner)
        if (owner.lifecycle.currentState == Lifecycle.State.DESTROYED) return
        bindings[Key(type, tag)] = Binding.Factory(factory, key)
        observeDestroy(owner, key)
    }

    private fun observeDestroy(owner: LifecycleOwner, scopeKey: String) {
        owner.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                clearScope(scopeKey)
                owner.lifecycle.removeObserver(this)
            }
        })
    }

    private fun <T : Any> resolve(binding: Binding, type: KClass<T>, tag: String?): T {
        val value = when (binding) {
            is Binding.Instance -> binding.value
            is Binding.LazyValue -> binding.value.value
            is Binding.Factory -> binding.create()
        }
        return type.javaObjectType.cast(value)!!
    }

    private fun Binding.scopeKey(): String? = when (this) {
        is Binding.Instance -> scopeKey
        is Binding.LazyValue -> scopeKey
        is Binding.Factory -> scopeKey
    }

    companion object {
        /** 生成 [LifecycleOwner] 对应的作用域键，使用身份哈希避免覆写 equals 造成串台。 */
        fun scopeKeyOf(owner: LifecycleOwner): String =
            "${owner.javaClass.name}@${Integer.toHexString(System.identityHashCode(owner))}"
    }
}

/** 一条不含实例值的绑定快照，供调试内省使用。 */
internal data class DuskDIBindingInfo(
    val type: String,
    val tag: String?,
    val kind: String,
)

/** 以具体类型注册实例的便捷扩展。 */
@AnyThread
inline fun <reified T : Any> DuskDI.put(instance: T, tag: String? = null) = put(T::class, instance, tag)

/** 以具体类型注册懒单例的便捷扩展。 */
@AnyThread
inline fun <reified T : Any> DuskDI.lazyPut(tag: String? = null, noinline factory: () -> T) = lazyPut(T::class, tag, factory)

/** 以具体类型注册工厂绑定的便捷扩展。 */
@AnyThread
inline fun <reified T : Any> DuskDI.factory(tag: String? = null, noinline factory: () -> T) = factory(T::class, tag, factory)

/** 以具体类型读取依赖的便捷扩展。 */
@AnyThread
inline fun <reified T : Any> DuskDI.find(tag: String? = null): T = find(T::class, tag)

/** 以具体类型读取依赖、缺失返回空值的便捷扩展。 */
@AnyThread
inline fun <reified T : Any> DuskDI.findOrNull(tag: String? = null): T? = findOrNull(T::class, tag)
