/*
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12
 * @version 2.3.0
 * @description: 媒体验证页设备用例
 *
 * 以 MockWebServer 提供带 Range 的纯音频样本（AAC in M4A，无视频轨），
 * 覆盖状态机、位置前进、断网错误映射与重试、音频焦点抢占、SimpleCache 命中，
 * 以及媒体实验室页面的 DuskPlayerSurface 容器与状态验证。
 *
 * 说明：`ACTION_AUDIO_BECOMING_NOISY` 属于 Android 受保护广播，仅 system/root
 * 进程可发送，非 root 真机与 CI 模拟器均禁止应用或 shell 自发；因此拔耳机暂停分支由
 * `:dusk` 模块 Robolectric 单元测试 `DuskAudioFocusControllerTest.becomingNoisyBroadcastInterruptsPlayback`
 * 持续覆盖，不在设备层保留必跳过用例。
 */
package com.example.duskmvx.wanandroid

import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.SystemClock
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dusk.Dusk
import com.lzq.dusk.media.player.DuskMediaError
import com.lzq.dusk.media.player.DuskMediaItem
import com.lzq.dusk.media.player.DuskPlaybackState
import com.lzq.dusk.media.player.DuskPlayer
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 支持 Range 的纯音频分发器：Media3 的边播边缓会发分段请求，必须返回 206。 */
private class AudioRangeDispatcher(private val body: ByteArray) : Dispatcher() {
    /** 已下发的响应字节数，用于判断二次准备是否命中缓存。 */
    val servedBytes = AtomicLong()

    override fun dispatch(request: RecordedRequest): MockResponse {
        // 服务不可用场景：媒体请求直接 503，映射为 NETWORK。
        if (request.path?.contains("down") == true) {
            return MockResponse().setResponseCode(503)
        }
        val range = request.getHeader("Range")
        if (range == null) {
            servedBytes.addAndGet(body.size.toLong())
            return MockResponse().setResponseCode(200)
                .setHeader("Content-Type", "audio/mp4")
                .setHeader("Accept-Ranges", "bytes")
                .setBody(Buffer().write(body))
        }
        val spec = range.removePrefix("bytes=")
        val start = spec.substringBefore('-').toIntOrNull() ?: 0
        if (start < 0 || start >= body.size) {
            return MockResponse().setResponseCode(416)
                .setHeader("Content-Range", "bytes */${body.size}")
        }
        val end = minOf(spec.substringAfter('-').toIntOrNull() ?: (body.size - 1), body.size - 1)
        if (end < start) {
            return MockResponse().setResponseCode(416)
                .setHeader("Content-Range", "bytes */${body.size}")
        }
        val slice = body.copyOfRange(start, end + 1)
        servedBytes.addAndGet(slice.size.toLong())
        return MockResponse().setResponseCode(206)
            .setHeader("Content-Type", "audio/mp4")
            .setHeader("Accept-Ranges", "bytes")
            .setHeader("Content-Range", "bytes $start-$end/${body.size}")
            .setBody(Buffer().write(slice))
    }
}

/**
 * 媒体验证页设备回归。
 *
 * 采用纯音频样本避免软件渲染模拟器上的 h264 解码不稳；
 * 受保护广播 `ACTION_AUDIO_BECOMING_NOISY` 改由 Robolectric 单元测试覆盖，本类零跳过。
 */
@RunWith(AndroidJUnit4::class)
class MediaLabDeviceTest {
    @get:Rule(order = 0)
    val guard = DeviceGuardRule()

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private lateinit var server: MockWebServer
    private var player: DuskPlayer? = null
    private var scenario: ActivityScenario<MainActivity>? = null

    private fun assetBytes(): ByteArray =
        instrumentation.context.assets.open("sample-audio.m4a").use { it.readBytes() }

    private fun startServer(): MockWebServer =
        MockWebServer().apply { dispatcher = AudioRangeDispatcher(assetBytes()); start() }

    /** ExoPlayer 绑定主线程，设备用例统一经主线程访问播放器。 */
    private fun <T> onMain(block: () -> T): T {
        val holder = arrayOfNulls<Any?>(1)
        val failure = arrayOfNulls<Throwable>(1)
        instrumentation.runOnMainSync {
            try {
                holder[0] = block()
            } catch (error: Throwable) {
                failure[0] = error
            }
        }
        failure[0]?.let { throw it }
        @Suppress("UNCHECKED_CAST")
        return holder[0] as T
    }

    private fun newPlayer(): DuskPlayer = onMain { Dusk.media().createPlayer() }.also { player = it }

    private fun servedBytes(): Long = (server.dispatcher as AudioRangeDispatcher).servedBytes.get()

    /** 清空待读取请求，避免上一阶段的分段请求影响下一阶段判定。 */
    private fun drainRequests() {
        while (server.takeRequest(50, TimeUnit.MILLISECONDS) != null) { }
    }

    private fun cacheBytes(): Long {
        val dir = File(context.cacheDir, "dusk-media")
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun await(timeoutMs: Long = 15000, description: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            if (condition()) return
            SystemClock.sleep(100)
        }
        throw AssertionError("等待超时：$description")
    }

    private fun stateOf(player: DuskPlayer): DuskPlaybackState = player.snapshot.value.state

    @Before
    fun setup() {
        File(context.cacheDir, "dusk-media").deleteRecursively()
        server = startServer()
        WanLinks.mediaUrl = server.url("/sample-audio.m4a").toString()
        // 让测试进程稳定保持在前台，防止上一个测试销毁 Activity 后 ProcessLifecycleOwner
        // 延迟 700ms 派发 ON_STOP 误触发 DuskPlayer.pauseOnBackground 暂停播放。
        scenario = ActivityScenario.launch(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        scenario!!.onActivity { }
    }

    @After
    fun cleanup() {
        player?.let { released -> onMain { released.release() } }
        player = null
        closeScenario(compose, scenario)
        scenario = null
        val _ = runCatching { server.shutdown() }
        WanLinks.mediaUrl = null
    }

    @Test
    fun stateMachinePlaysSeeksEndsAndCacheHit() {
        val current = newPlayer()
        val url = WanLinks.mediaUrl!!
        onMain { current.prepare(DuskMediaItem(url, "样例音频")) }
        await(15000, "进入 READY") { stateOf(current) == DuskPlaybackState.Ready }
        onMain { current.play() }
        await(10000, "开始播放") { current.snapshot.value.isPlaying }
        val startPosition = current.snapshot.value.positionMs
        await(10000, "播放进度前进") { current.snapshot.value.positionMs > startPosition }
        onMain { current.seekTo(2000L) }
        await(10000, "跳转生效") { current.snapshot.value.positionMs >= 1800L }
        onMain { current.pause() }
        await(10000, "暂停生效") { !current.snapshot.value.isPlaying }
        onMain { current.play() }
        await(20000, "自然播放结束") { stateOf(current) == DuskPlaybackState.Ended }
        assertTrue("位置应接近结尾", current.snapshot.value.positionMs >= 2000L)
        SystemClock.sleep(500L)
        drainRequests()
        val firstCache = cacheBytes()
        assertTrue("首次播放应写入 SimpleCache，实际 $firstCache 字节", firstCache > 0L)
        val beforeSecond = servedBytes()
        onMain { current.stop() }
        onMain { current.prepare(DuskMediaItem(url, "样例音频")) }
        await(15000, "缓存后再次 READY") { stateOf(current) == DuskPlaybackState.Ready }
        SystemClock.sleep(500L)
        val secondServed = servedBytes() - beforeSecond
        assertTrue("缓存命中后二次准备不应重新下发整个文件，实际 $secondServed 字节", secondServed < assetBytes().size.toLong())
        assertTrue("二次准备后缓存应保留", cacheBytes() >= firstCache)
    }

    @Test
    fun networkErrorMapsAndRetryRecovers() {
        val current = newPlayer()
        // 先正常准备，证明同一播放器与同一服务端可用，再切到不可用源验证错误映射。
        onMain { current.prepare(DuskMediaItem(server.url("/sample-audio.m4a").toString(), "样例音频")) }
        await(15000, "正常源 READY") { stateOf(current) == DuskPlaybackState.Ready }
        onMain { current.prepare(DuskMediaItem(server.url("/down.m4a").toString(), "断网样例")) }
        onMain { current.play() }
        await(30000, "断网映射为 NETWORK，当前 " + stateOf(current) + "，请求数 " + server.requestCount) {
            (stateOf(current) as? DuskPlaybackState.Error)?.error == DuskMediaError.NETWORK
        }
        onMain { current.stop() }
        onMain { current.prepare(DuskMediaItem(server.url("/sample-audio.m4a").toString(), "样例音频")) }
        await(15000, "恢复后重试 READY") { stateOf(current) == DuskPlaybackState.Ready }
    }

    @Test
    fun audioFocusStealPausesAndReleaseResumes() {
        val current = newPlayer()
        onMain { current.prepare(DuskMediaItem(WanLinks.mediaUrl!!, "样例音频")) }
        await(15000, "READY") { stateOf(current) == DuskPlaybackState.Ready }
        onMain { current.play() }
        await(10000, "开始播放") { current.snapshot.value.isPlaying }
        val manager = context.getSystemService(AudioManager::class.java)
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build(),
            )
            .build()
        assertEquals(AudioManager.AUDIOFOCUS_REQUEST_GRANTED, manager.requestAudioFocus(request))
        await(10000, "焦点被抢占后自动暂停") { !current.snapshot.value.isPlaying }
        manager.abandonAudioFocusRequest(request)
        onMain { current.play() }
        await(10000, "释放焦点后恢复播放") { current.snapshot.value.isPlaying }
    }

    @Test
    fun mediaLabPageOpensFromMenu() {
        compose.waitUntilEvidence(15000) {
            compose.onAllNodesWithTag(WanTestTags.NAV + 0).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("更多").performClick()
        compose.onNodeWithText("媒体实验室").performClick()
        compose.waitUntilEvidence(15000) {
            compose.onAllNodesWithTag(WanTestTags.MEDIA_STATE).fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodesWithTag(WanTestTags.MEDIA_SURFACE).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(WanTestTags.MEDIA_PREPARE).performClick()
        compose.waitUntilEvidence(20000) {
            compose.onAllNodesWithText("状态：READY").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(
            "媒体实验室 DuskPlayerSurface 容器应保持挂载",
            compose.onAllNodesWithTag(WanTestTags.MEDIA_SURFACE).fetchSemanticsNodes().isNotEmpty(),
        )
    }
}
