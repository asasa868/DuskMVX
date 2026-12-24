/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 10:20
 * @version 2.3.1
 * @description: 启动器权限请求器并发行为测试
 *
 * 覆盖并发请求排队、结果按各自请求分发、并发的挂起请求都能拿到自己的结果，
 * 以及空闲时到达的多余回调被忽略。
 */
package com.lzq.dusk.core.system

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityOptionsCompat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ActivityResultPermissionRequesterTest {
    private val camera = "android.permission.CAMERA"
    private val audio = "android.permission.RECORD_AUDIO"

    @Test
    fun concurrentRequestsQueueAndEachCallbackReceivesItsOwnResult() {
        val harness = Harness()
        val first = mutableListOf<Map<String, PermissionStatus>>()
        val second = mutableListOf<Map<String, PermissionStatus>>()

        harness.requester.request(listOf(camera)) { first += it }
        harness.requester.request(listOf(audio)) { second += it }

        assertEquals("同一时刻只允许一个权限弹窗在途", 1, harness.registry.launches.size)
        assertEquals(listOf(camera), harness.registry.launches[0].permissions)

        harness.registry.complete(0, mapOf(camera to true))

        assertEquals("第一个请求必须收到自己的结果", listOf(mapOf(camera to PermissionStatus.GRANTED)), first)
        assertTrue("第二个请求在第一个返回前不得拿到结果", second.isEmpty())
        assertEquals("第一个请求返回后必须发起排队中的第二个", 2, harness.registry.launches.size)
        assertEquals(listOf(audio), harness.registry.launches[1].permissions)

        harness.registry.complete(1, mapOf(audio to false))

        assertEquals(
            "第二个请求必须收到自己的结果，而不是复用第一个的",
            listOf(mapOf(audio to PermissionStatus.PERMANENTLY_DENIED)),
            second,
        )
        assertEquals("两个请求各自只回调一次", 1, first.size)
        assertEquals(1, second.size)
    }

    @Test
    fun concurrentRequestAwaitBothResumeWithOwnResults() = runTest {
        val harness = Harness()

        val first = async { harness.requester.requestAwait(listOf(camera)) }
        runCurrent()
        val second = async { harness.requester.requestAwait(listOf(audio)) }
        runCurrent()
        assertEquals("第一个请求在途时第二个必须排队", 1, harness.registry.launches.size)

        harness.registry.complete(0, mapOf(camera to true))
        runCurrent()
        harness.registry.complete(1, mapOf(audio to true))
        runCurrent()

        assertEquals(mapOf(camera to PermissionStatus.GRANTED), first.await())
        assertEquals(mapOf(audio to PermissionStatus.GRANTED), second.await())
    }

    @Test
    fun callbackExceptionStillLaunchesQueuedRequest() {
        val harness = Harness()
        val second = mutableListOf<Map<String, PermissionStatus>>()
        harness.requester.request(listOf(camera)) { throw IllegalStateException("宿主回调失败") }
        harness.requester.request(listOf(audio)) { second += it }

        try {
            harness.registry.complete(0, mapOf(camera to true))
        } catch (_: Throwable) {
            // 宿主回调异常可能穿透注册表，这里只关心队列是否继续推进。
        }

        assertEquals("回调异常不得阻止下一个排队请求启动", 2, harness.registry.launches.size)
        assertEquals(listOf(audio), harness.registry.launches[1].permissions)
        harness.registry.complete(1, mapOf(audio to true))
        assertEquals(listOf(mapOf(audio to PermissionStatus.GRANTED)), second)
    }

    @Test
    fun lateResultWithoutInFlightRequestIsIgnored() {
        val harness = Harness()
        val first = mutableListOf<Map<String, PermissionStatus>>()

        harness.requester.request(listOf(camera)) { first += it }
        harness.registry.complete(0, mapOf(camera to true))
        harness.requester.onPermissionResult(mapOf(audio to true))

        assertEquals("没有在途请求时多余回调必须被忽略", 1, first.size)
        assertEquals("多余回调不得被当成下一次请求的结果", 0, harness.registry.launches.size - 1)
    }

    /** 用真实 [ActivityResultRegistry] 串起启动器与回调，测试里手动回灌系统结果。 */
    private class Harness {
        val registry = RecordingRegistry()
        val requester: ActivityResultPermissionRequester

        init {
            val holder = arrayOfNulls<ActivityResultPermissionRequester>(1)
            val launcher = registry.register(
                "dusk-permission-test",
                ActivityResultContracts.RequestMultiplePermissions(),
            ) { grants -> holder[0]?.onPermissionResult(grants) }
            // 拒绝后一律不再展示申请理由，便于断言永久拒绝分支。
            requester = ActivityResultPermissionRequester(launcher) { false }
            holder[0] = requester
        }
    }

    /** 记录启动请求并在需要时回灌结果。 */
    private class RecordingRegistry : ActivityResultRegistry() {
        data class Launch(val requestCode: Int, val permissions: List<String>)

        val launches = mutableListOf<Launch>()

        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?,
        ) {
            @Suppress("UNCHECKED_CAST")
            launches += Launch(requestCode, (input as Array<String>).toList())
        }

        /** 回灌第 [index] 次启动的授权结果，按 `RequestMultiplePermissions` 的结果格式组装。 */
        fun complete(index: Int, grants: Map<String, Boolean>) {
            val intent = Intent()
                .putExtra(EXTRA_PERMISSIONS, grants.keys.toTypedArray())
                .putExtra(
                    EXTRA_PERMISSION_GRANT_RESULTS,
                    grants.values
                        .map { granted -> if (granted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED }
                        .toIntArray(),
                )
            dispatchResult(launches[index].requestCode, Activity.RESULT_OK, intent)
        }

        private companion object {
            /** 与 `RequestMultiplePermissions` 约定的结果键保持一致。 */
            const val EXTRA_PERMISSIONS: String = "androidx.activity.result.contract.extra.PERMISSIONS"

            /** 与 `RequestMultiplePermissions` 约定的授权结果键保持一致。 */
            const val EXTRA_PERMISSION_GRANT_RESULTS: String = "androidx.activity.result.contract.extra.PERMISSION_GRANT_RESULTS"
        }
    }
}
