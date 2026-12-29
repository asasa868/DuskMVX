/**
 * @projectName com.lzq.dusk.camera.capture
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 17:16"
 * @version 2.11.5
 * @description CameraX 用例绑定登记
 *
 * 只登记与解绑当前引擎自己绑定的用例，避免影响进程内其他相机实例。
 */
package com.lzq.dusk.camera.capture

import androidx.annotation.MainThread

/**
 * 按引擎实例记录已绑定的用例。
 *
 * `ProcessCameraProvider.unbindAll()` 会解绑整个进程在该 Provider 上的全部用例，
 * 两个 [com.lzq.dusk.camera.DuskCamera] 同时存在时互相关闭。这里只记住本次成功绑定的
 * 用例，解绑时只摘除自己的部分；没有绑定记录时不触发任何解绑。
 * 该登记由 [CameraXDuskCameraEngine] 在主线程独占访问，不提供跨线程同步。
 */
@MainThread
internal class DuskUseCaseBinding<T>(private val unbind: (List<T>) -> Unit) {
    private var bound: List<T> = emptyList()

    /** 记录一次成功绑定，覆盖上一次的登记。 */
    fun record(useCases: List<T>) {
        bound = useCases
    }

    /** 解绑当前登记的用例；无登记或重复调用都不会再次解绑。 */
    fun release() {
        if (bound.isEmpty()) return
        val own = bound
        bound = emptyList()
        unbind(own)
    }

    /** 当前登记的用例快照。 */
    fun current(): List<T> = bound
}
