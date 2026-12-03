package com.lzq.dawn

import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** 仅在准备/应用阶段访问副作用端口；属性读取必须为内存读取，不触发宿主回调。 */
internal interface InitializationBackend<H : Any> {
    val application: H?
    val debugEnabled: Boolean
    val logEnabled: Boolean?
    fun prepare(host: H, journal: InitializationJournal)
    fun apply(configuration: DawnConfiguration, journal: InitializationJournal)
    fun legacy(host: H, isDebug: Boolean)
    fun processRole(host: H): DawnProcessRole
}

/** 尝试独占的补偿栈；一项补偿失败仍继续其余项，不保留异常对象或消息。 */
internal class InitializationJournal {
    private val actions = ArrayList<() -> Unit>()
    fun onRollback(action: () -> Unit) { actions.add(action) }
    fun rollback(): Boolean {
        var successful = true
        for (index in actions.indices.reversed()) {
            try { actions[index]() } catch (_: Throwable) { successful = false }
        }
        return successful
    }
}

/**
 * @projectName DuskMVX
 * @description 进程内初始化协调；锁只保护状态，宿主、日志和补偿均在锁外执行。
 */
internal class DawnInitializationState<H : Any>(private val backend: InitializationBackend<H>) {
    private val lock = ReentrantLock()
    private val idle = lock.newCondition()
    private var owner: Thread? = null
    private var boundHost: H? = null
    private var source = DawnInitializationSource.NONE
    private var committed: DawnConfiguration? = null
    private var lifecycleRegistered: Boolean? = false
    private var role = DawnProcessRole.UNKNOWN
    private var lastResult: DawnInitializationResult? = null
    private var rollbackFailed = false
    private var stableDebug = backend.debugEnabled

    fun initialize(host: H, configuration: DawnConfiguration): DawnInitializationResult {
        lock.withLock {
            if (!awaitIdle()) return record(DawnInitializationResult.IN_PROGRESS)
            if (rollbackFailed) return record(DawnInitializationResult.ROLLBACK_FAILED)
            val existing = backend.application
            if (existing != null && existing !== host) return record(DawnInitializationResult.HOST_CONFLICT)
            committed?.let {
                return record(if (it == configuration) DawnInitializationResult.ALREADY_APPLIED
                    else DawnInitializationResult.CONFIGURATION_CONFLICT)
            }
            owner = Thread.currentThread()
        }
        val journal = InitializationJournal()
        try {
            backend.prepare(host, journal)
            backend.apply(configuration, journal)
            val resolvedRole = resolveRole(host)
            return lock.withLock {
                boundHost = host
                source = DawnInitializationSource.EXPLICIT
                committed = configuration
                lifecycleRegistered = true
                role = resolvedRole
                stableDebug = backend.debugEnabled
                finish(DawnInitializationResult.APPLIED)
            }
        } catch (failure: Throwable) {
            val restored = journal.rollback()
            val result = lock.withLock {
                rollbackFailed = !restored
                if (!restored) lifecycleRegistered = null
                stableDebug = backend.debugEnabled
                finish(if (restored) DawnInitializationResult.INITIALIZATION_FAILED
                    else DawnInitializationResult.ROLLBACK_FAILED)
            }
            if (failure is VirtualMachineError || failure is ThreadDeath) throw failure
            return result
        }
    }

    fun legacy(host: H, isDebug: Boolean, requestedSource: DawnInitializationSource) {
        lock.withLock {
            if (!awaitIdle()) { record(DawnInitializationResult.IN_PROGRESS); return }
            if (rollbackFailed) { record(DawnInitializationResult.ROLLBACK_FAILED); return }
            if (committed != null) {
                record(if (backend.application === host) DawnInitializationResult.ALREADY_APPLIED
                    else DawnInitializationResult.HOST_CONFLICT)
                return
            }
            owner = Thread.currentThread()
        }
        try {
            backend.legacy(host, isDebug)
            val resolvedRole = resolveRole(host)
            lock.withLock {
                if (boundHost !== backend.application || source == DawnInitializationSource.NONE) source = requestedSource
                boundHost = backend.application
                role = resolvedRole
                lifecycleRegistered = true
                stableDebug = backend.debugEnabled
                finish(DawnInitializationResult.APPLIED)
            }
        } catch (failure: Throwable) {
            lock.withLock {
                boundHost = backend.application
                lifecycleRegistered = null
                stableDebug = backend.debugEnabled
                finish(DawnInitializationResult.INITIALIZATION_FAILED)
            }
            // 旧入口原本会抛出的准备异常继续抛出，不改变既有异常契约。
            throw failure
        }
    }

    fun snapshot(): DawnInitializationSnapshot = lock.withLock {
        DawnInitializationSnapshot(
            boundHost != null, source, committed,
            if (owner == null) backend.debugEnabled else stableDebug,
            backend.logEnabled, lifecycleRegistered, role, lastResult, owner != null, rollbackFailed,
        )
    }

    private fun awaitIdle(): Boolean {
        while (owner != null) {
            if (owner === Thread.currentThread()) return false
            // 条件等待释放锁；中断标志保留，不能放弃一半的初始化事务。
            idle.awaitUninterruptibly()
        }
        return true
    }

    private fun resolveRole(host: H): DawnProcessRole = try { backend.processRole(host) }
        catch (_: Exception) { DawnProcessRole.UNKNOWN }

    private fun record(result: DawnInitializationResult): DawnInitializationResult {
        lastResult = result
        return result
    }

    private fun finish(result: DawnInitializationResult): DawnInitializationResult {
        record(result)
        owner = null
        idle.signalAll()
        return result
    }
}
