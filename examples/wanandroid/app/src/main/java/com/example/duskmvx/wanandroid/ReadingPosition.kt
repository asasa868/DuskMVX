/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 16:07"
 * @version 2.11.5
 * @description 阅读视口适配与阅读位置恢复
 *
 * 阅读进度读写的网页视口与单篇文章位置状态机；恢复、读者滚动识别和节流落盘保持原有时序与阈值。
 */
package com.example.duskmvx.wanandroid

import android.os.SystemClock
import android.view.KeyEvent
import android.webkit.WebView
import com.example.duskmvx.wanandroid.core.ReadingProgress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 阅读进度读写的网页视口，隔离 WebView 实现以便在单测里驱动。 */
internal interface ReadingViewport {
    /** 当前滚动位置与还能向下滚动多远的估计值，单位为像素。 */
    fun position(): ReadingProgress

    /** 滚动到指定位置。 */
    fun scrollTo(x: Int, y: Int)

    /** 由阅读器提供的翻页操作，辅助服务与触屏共用同一入口。 */
    fun page(down: Boolean): Boolean = false

    /** 正文持有当前窗口的键盘焦点。 */
    fun hasKeyboardFocus(): Boolean = false

    /** 订阅滚动；[byUser] 为真表示由读者的触摸、键盘或翻页操作引起。 */
    fun onScrolled(listener: (byUser: Boolean) -> Unit)
}

/**
 * 基于 WebView 的阅读视口。
 *
 * 可滚动距离没有公开的像素接口，这里用 CSS 像素内容高度乘屏幕密度再减去可视高度来估计：
 * 框架没有开启宽视口，页面缩放为 1 时它就是还能向下滚动的像素数，只用于把恢复位置限制在页面以内
 * 和判断排版是否已经稳定。
 *
 * 触摸、滚动键和阅读器的翻页操作标记读者意图；之后连续的滚动也算，直到滚动停顿超过
 * [FLING_WINDOW_MILLIS]。其余的滚动都来自网页自己（重排、旋转或内核重建后回到顶部）。
 *
 * @param web 正文网页。
 * @param touching 读者此刻是否按着网页，由承载网页的组合提供。
 */
internal class WebViewReadingViewport(private val web: WebView, private val touching: () -> Boolean) : ReadingViewport {
    private var scrolled: (byUser: Boolean) -> Unit = { }
    private var readerScrollUntil = 0L

    init {
        // 网页离开界面后内核在销毁过程中还会回报位置变化，这些变化不代表阅读进度。
        web.setOnScrollChangeListener { _, _, _, _, _ -> if (web.isAttachedToWindow) scrolled(byReader()) }
        // 普通滚动键交给网页处理，记录随后由内核产生的位移。
        web.setOnKeyListener { _, code, event ->
            if (event.action == KeyEvent.ACTION_DOWN && event.hasNoModifiers() && code in scrollKeys &&
                (web.canScrollVertically(1) || web.canScrollVertically(-1))) {
                markReaderScroll()
            }
            false
        }
    }

    override fun position(): ReadingProgress = ReadingProgress(
        x = web.scrollX,
        y = web.scrollY.coerceAtLeast(0),
        height = ((web.contentHeight * web.resources.displayMetrics.density).toInt() - web.height).coerceAtLeast(0),
    )

    override fun scrollTo(x: Int, y: Int) = web.scrollTo(x, y)

    override fun hasKeyboardFocus(): Boolean = web.hasWindowFocus() && web.hasFocus()

    override fun page(down: Boolean): Boolean {
        if (!web.isAttachedToWindow || web.height <= 0 || !web.canScrollVertically(if (down) 1 else -1)) return false
        val before = web.scrollY
        val step = (web.height - web.height / 10).coerceAtLeast(1)
        markReaderScroll()
        web.scrollBy(0, if (down) step else -step)
        return web.scrollY != before
    }

    override fun onScrolled(listener: (byUser: Boolean) -> Unit) {
        scrolled = listener
    }

    /** 记录滚动输入，并留出网页异步处理以及滑行的时间。 */
    private fun markReaderScroll() {
        readerScrollUntil = SystemClock.uptimeMillis() + FLING_WINDOW_MILLIS
    }

    /** 这次滚动是否由读者引起：正按着网页，或紧跟已识别的滚动输入。 */
    private fun byReader(): Boolean {
        val now = SystemClock.uptimeMillis()
        if (!touching() && now > readerScrollUntil) return false
        readerScrollUntil = now + FLING_WINDOW_MILLIS
        return true
    }

    private companion object {
        /** 抬手后连续的滚动事件都算滑行；间隔超过它就视为滚动停止，之后的位移归网页自己。 */
        const val FLING_WINDOW_MILLIS = 300L

        val scrollKeys = setOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_MOVE_HOME, KeyEvent.KEYCODE_MOVE_END,
        )
    }
}

/**
 * 单篇文章的阅读位置。
 *
 * 页面就绪后先把位置恢复到已保存的进度，再开始跟随滚动。恢复位置之后的短时间内可滚动距离还会变化
 * （图片、字体、评论晚到），所以按固定间隔重复施加，位置连续两次检查都稳定后提前结束；读者一旦动手立即停手，
 * 之后读者的滚动只更新内存里的进度，按 [PROGRESS_SAVE_DELAY_MILLIS] 的间隔落盘，恢复本身不产生进度。
 * 只有可归因于读者输入的滚动才算数：网页自己挪动位置（重排、旋转后回到顶部）
 * 不打断恢复，也不记成进度。
 *
 * @param scope 承载恢复与延迟保存的协程作用域，随阅读页离开而取消。
 * @param save 进度落盘回调，必须是普通函数，不能依赖 [scope]。
 */
internal class ReadingPosition(private val scope: CoroutineScope, private val save: (ReadingProgress) -> Unit) {
    private var viewport: ReadingViewport? = null
    private var restoring: Job? = null
    private var pending: Job? = null
    private var latest: ReadingProgress? = null
    private var persisted: ReadingProgress? = null
    private var dirty = false
    private var ready = false
    private var applying = false

    /**
     * 登记这篇文章的起始进度。
     *
     * 网页创建与加载完成可能早于登记，所以恢复要等到登记之后才开始；再次登记（同一网页换了文章）时
     * 以新的进度为准。
     */
    fun arm(saved: ReadingProgress) {
        latest = saved
        persisted = saved
        dirty = false
        if (ready) startRestoring()
    }

    /** 网页创建后挂接视口；换了一个网页就重新等待它的页面就绪。 */
    fun attach(viewport: ReadingViewport) {
        restoring?.cancel()
        restoring = null
        ready = false
        this.viewport = viewport
        viewport.onScrolled { byUser -> if (this.viewport === viewport) scrolled(byUser) }
    }

    /** 页面主文档加载完成后调用；同一个网页只处理第一次，页内跳转不重复恢复。 */
    fun pageReady() {
        if (ready) return
        ready = true
        startRestoring()
    }

    /** 向上一屏或下一屏；未加载的网页与边界处不修改进度。 */
    fun page(down: Boolean): Boolean {
        if (!ready || viewport?.page(down) != true) return false
        restoring?.cancel()
        return true
    }

    /** 翻页键先由活动分发，避免组合与内嵌网页之间的焦点转发吃掉按键。 */
    fun handlePageKey(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN || !event.hasNoModifiers() || viewport?.hasKeyboardFocus() != true) return false
        return when (event.keyCode) {
            KeyEvent.KEYCODE_PAGE_UP -> page(down = false)
            KeyEvent.KEYCODE_PAGE_DOWN -> page(down = true)
            else -> false
        }
    }

    /** 立即保存尚未落盘的进度；离开页面或退到后台时调用，不依赖 [scope] 仍然存活。 */
    fun flush() {
        pending?.cancel()
        pending = null
        if (!dirty) return
        dirty = false
        persisted = latest
        latest?.let(save)
    }

    private fun startRestoring() {
        val saved = latest ?: return
        restoring?.cancel()
        val target = viewport ?: return
        // 没有要恢复的位置时页面停在哪里由它自己决定：恢复只负责施加位置，不把网页自己的位移记成进度。
        if (saved.x != 0 || saved.y != 0) restoring = scope.launch { restore(target, saved) }
    }

    private suspend fun restore(viewport: ReadingViewport, saved: ReadingProgress) {
        var settledChecks = 0
        repeat(RESTORE_ATTEMPTS) {
            apply(viewport, saved)
            delay(RESTORE_INTERVAL_MILLIS)
            // 位置落到位、可滚动距离也不短于保存时，并且连续两次检查都如此：排版不再把它带走才收手。
            val current = viewport.position()
            settledChecks = if (current.y >= saved.targetY(current.height) && current.height >= saved.height) settledChecks + 1 else 0
            if (settledChecks >= SETTLED_CHECKS) return
        }
    }

    private fun apply(viewport: ReadingViewport, saved: ReadingProgress) {
        applying = true
        try {
            viewport.scrollTo(saved.x, saved.targetY(viewport.position().height))
        } finally {
            applying = false
        }
    }

    private fun scrolled(byUser: Boolean) {
        // 网页自己挪动位置（图片晚到的排版变化、旋转或内核重建后回到顶部）不是读者的意图：
        // 既不打断恢复，也不当作阅读进度，否则一次重排就会把保存的位置冲掉。
        if (applying || !byUser) return
        // 读者动手了：不再替他改动位置，从这一刻起跟随他的滚动。
        restoring?.cancel()
        restoring = null
        record()
    }

    private fun record() {
        // 会话登记之前收到的网页事件不代表阅读进度。
        val current = viewport?.position() ?: return
        if (latest == null) return
        latest = current
        // 内容高度的估计值随排版变化，只有位置本身变了才算新的阅读进度。
        val last = persisted
        if (last != null && last.x == current.x && last.y == current.y) return
        dirty = true
        if (pending?.isActive == true) return
        pending = scope.launch {
            delay(PROGRESS_SAVE_DELAY_MILLIS)
            pending = null
            if (dirty) {
                dirty = false
                persisted = latest
                latest?.let(save)
            }
        }
    }

    private companion object {
        /** 两次进度落盘之间的最短间隔：被系统杀掉时最多丢失这么长的滚动。 */
        const val PROGRESS_SAVE_DELAY_MILLIS = 1_000L

        /** 恢复位置的重复施加间隔与次数：覆盖页面加载完成后一上来的排版变化。 */
        const val RESTORE_INTERVAL_MILLIS = 150L
        const val RESTORE_ATTEMPTS = 12

        /** 连续多少次检查位置都在原处才认为排版已经稳定。 */
        const val SETTLED_CHECKS = 2
    }
}
