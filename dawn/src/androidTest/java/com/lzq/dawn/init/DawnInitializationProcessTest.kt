package com.lzq.dawn.init

import android.app.Application
import android.app.Service
import android.content.*
import android.os.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lzq.dawn.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** 三个真实进程分别提交插件集合，不用静态字段重置模拟进程隔离。 */
@RunWith(AndroidJUnit4::class)
class DawnInitializationProcessTest {
    private class Channel(private val context: Context, type: Class<out Service>) : AutoCloseable {
        private val connected = CountDownLatch(1)
        private var remote: Messenger? = null
        private val responses = LinkedBlockingQueue<Bundle>()
        private val replies = Messenger(object : Handler(Looper.getMainLooper()) {
            override fun handleMessage(message: Message) { responses.offer(message.data) }
        })
        private val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) { remote = Messenger(binder); connected.countDown() }
            override fun onServiceDisconnected(name: ComponentName) { remote = null }
        }
        init { assertTrue(context.bindService(Intent(context, type), connection, Context.BIND_AUTO_CREATE)) }
        fun request(command: Int, debug: Boolean = false, log: Boolean = false): Bundle {
            assertTrue(connected.await(15, TimeUnit.SECONDS))
            remote!!.send(Message.obtain(null, command).apply {
                replyTo = replies
                data = Bundle().apply { putBoolean("debug", debug); putBoolean("log", log) }
            })
            return requireNotNull(responses.poll(15, TimeUnit.SECONDS)) { "secondary process timed out" }
        }
        override fun close() { context.unbindService(connection) }
    }

    @Test fun pluginSetsAreProcessLocalAndMissingLoggingNeverInitializesIt() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val host = context.applicationContext as Application
        assertEquals(DawnInitializationResult.APPLIED, DuskMVX.initialize(host) {
            install(Core) { debug = false }; install(Logging) { enabled = true }
        })
        val mainBefore = DuskMVX.snapshot()
        Channel(context, CoreOnlyProcessService::class.java).use { core ->
            Channel(context, InitializationProcessService::class.java).use { logging ->
                val freshCore = core.request(1)
                val freshLogging = logging.request(1)
                val pids = setOf(Process.myPid(), freshCore.getInt("pid"), freshLogging.getInt("pid"))
                assertEquals(3, pids.size)
                for (fresh in listOf(freshCore, freshLogging)) {
                    assertFalse(fresh.getBoolean("bound")); assertFalse(fresh.getBoolean("configured"))
                    assertFalse(fresh.getBoolean("actualKnown")); assertEquals("UNKNOWN", fresh.getString("role"))
                    assertTrue(fresh.getBoolean("sameHandler")); assertTrue(fresh.getBoolean("sameFiles")); assertTrue(fresh.getBoolean("sanitized"))
                }
                val coreApplied = core.request(3, debug = true)
                assertEquals("APPLIED", coreApplied.getString("result")); assertEquals("SECONDARY", coreApplied.getString("role"))
                assertEquals("CORE", coreApplied.getString("keys")); assertTrue(coreApplied.getBoolean("debug"))
                assertFalse(coreApplied.getBoolean("loggingInstalled")); assertFalse(coreApplied.getBoolean("actualKnown"))
                assertTrue(coreApplied.getBoolean("sameHandler")); assertTrue(coreApplied.getBoolean("sameFiles")); assertTrue(coreApplied.getBoolean("sanitized"))
                assertEquals("ALREADY_APPLIED", core.request(3, debug = true).getString("result"))
                val rejected = core.request(2, debug = true, log = false)
                assertEquals("CONFIGURATION_CONFLICT", rejected.getString("result"))
                assertFalse(rejected.getBoolean("loggingInstalled")); assertFalse(rejected.getBoolean("actualKnown"))
                val logApplied = logging.request(2, debug = true, log = false)
                assertEquals("APPLIED", logApplied.getString("result")); assertEquals("SECONDARY", logApplied.getString("role"))
                assertEquals("CORE,LOGGING", logApplied.getString("keys")); assertTrue(logApplied.getBoolean("loggingInstalled"))
                assertTrue(logApplied.getBoolean("actualKnown")); assertFalse(logApplied.getBoolean("actual"))
                assertTrue(logApplied.getBoolean("sameHandler")); assertTrue(logApplied.getBoolean("sanitized"))
                assertEquals("ALREADY_APPLIED", logging.request(2, true, false).getString("result"))
                assertEquals("CONFIGURATION_CONFLICT", logging.request(2, false, true).getString("result"))
                assertFalse(core.request(1).getBoolean("actualKnown"))
                assertEquals(mainBefore, DuskMVX.snapshot())
                assertEquals(DawnProcessRole.MAIN, mainBefore.processRole)
                assertEquals(true, mainBefore.currentLogEnabled)
                val token = InstrumentationRegistry.getArguments().getString("evidenceToken", "unset")
                android.util.Log.i("DUSK_PLUGIN11", "PASS token=" + token + " mainPid=" + Process.myPid() +
                    " coreOnlyPid=" + freshCore.getInt("pid") + " loggingPid=" + freshLogging.getInt("pid") +
                    " coreOnlyLog=unknown loggingInstalled=true actualLog=false freeze=pass idempotence=pass conflict=pass")
            }
        }
    }
}
