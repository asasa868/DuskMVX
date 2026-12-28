/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date Created by Lzq on 2026/12/28 14:30
 * @version 2.11.5
 * @description 阅读翻页键与窗口原回调的分发回归
 */
package com.example.duskmvx.wanandroid

import android.app.Activity
import android.app.Application
import android.view.KeyEvent
import android.view.Window
import com.example.duskmvx.wanandroid.core.ReadingProgress
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ReaderPageKeyCallbackTest {
    @Test
    fun pageKeysMoveAndSaveInBothDirectionsWithoutDelegating() = runTest {
        val saves = mutableListOf<Int>()
        val viewport = TestViewport()
        val position = ReadingPosition(backgroundScope) { saves += it.y }
        position.attach(viewport)
        position.arm(ReadingProgress())
        position.pageReady()

        withWindow(position::handlePageKey) { window, delegated ->
            assertTrue(window.decorView.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PAGE_DOWN)))
            position.flush()
            assertEquals(800, viewport.position().y)
            assertTrue(window.decorView.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PAGE_UP)))
            position.flush()
            assertEquals(0, viewport.position().y)
            assertEquals(listOf(800, 0), saves)
            assertTrue(delegated.isEmpty())
        }
    }

    @Test
    fun ordinaryKeysReachOriginalExactlyOnceAndKeepItsResult() {
        withWindow({ error("普通按键不应交给阅读翻页") }) { window, delegated ->
            val accepted = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE)
            val rejected = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A)

            assertTrue(window.decorView.dispatchKeyEvent(accepted))
            assertFalse(window.decorView.dispatchKeyEvent(rejected))
            assertEquals(listOf(accepted, rejected), delegated)
        }
    }

    @Test
    fun pageKeysThatCannotTurnThePageAreDelegatedInOrderWithoutSaving() = runTest {
        val saves = mutableListOf<Int>()
        val viewport = TestViewport()
        val position = ReadingPosition(backgroundScope) { saves += it.y }
        position.attach(viewport)
        position.arm(ReadingProgress())

        withWindow(position::handlePageKey) { window, delegated ->
            val down = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PAGE_DOWN)
            val atTop = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PAGE_UP)
            val release = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PAGE_DOWN)
            val modified = KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PAGE_DOWN, 0, KeyEvent.META_SHIFT_ON)

            assertFalse(window.decorView.dispatchKeyEvent(down))
            position.pageReady()
            assertFalse(window.decorView.dispatchKeyEvent(atTop))
            assertFalse(window.decorView.dispatchKeyEvent(release))
            assertFalse(window.decorView.dispatchKeyEvent(modified))
            viewport.focused = false
            assertFalse(window.decorView.dispatchKeyEvent(down))
            position.flush()

            assertEquals(listOf(down, atTop, release, modified, down), delegated)
            assertEquals(0, viewport.position().y)
            assertTrue(saves.isEmpty())
        }
    }

    private fun withWindow(handlePageKey: (KeyEvent) -> Boolean, test: (Window, List<KeyEvent>) -> Unit) {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        try {
            val window = controller.get().window
            val delegated = mutableListOf<KeyEvent>()
            val original = object : Window.Callback by checkNotNull(window.callback) {
                override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                    delegated += event
                    return event.keyCode == KeyEvent.KEYCODE_SPACE
                }
            }
            window.callback = ReaderPageKeyCallback(original, handlePageKey)
            test(window, delegated)
        } finally {
            controller.pause().stop().destroy()
        }
    }

    private class TestViewport : ReadingViewport {
        var focused = true
        private var y = 0
        private var scrolled: (Boolean) -> Unit = {}

        override fun position() = ReadingProgress(y = y, height = 1_600)

        override fun scrollTo(x: Int, y: Int) {
            this.y = y
        }

        override fun hasKeyboardFocus() = focused

        override fun page(down: Boolean): Boolean {
            val target = (y + if (down) 800 else -800).coerceIn(0, 1_600)
            if (target == y) return false
            y = target
            scrolled(true)
            return true
        }

        override fun onScrolled(listener: (byUser: Boolean) -> Unit) {
            scrolled = listener
        }
    }
}
