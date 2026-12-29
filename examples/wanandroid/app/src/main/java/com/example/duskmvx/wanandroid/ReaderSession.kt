/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 15:20
 * @version 2.11.3
 * @description 阅读会话的记录、恢复与阅读位置跟随
 *
 * 阅读页打开即登记「正在读哪篇」，网页滚动后保存「读到哪里」；进程被杀后重新启动时由
 * [rememberReaderRestore] 用这条记录回到原文章。会话只在所属阅读条目仍在返回栈时保留，
 * 返回或结束页面后清除，正常冷启动不会误恢复。
 */
package com.example.duskmvx.wanandroid

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.duskmvx.wanandroid.core.Article
import com.example.duskmvx.wanandroid.core.ReadingProgress
import com.example.duskmvx.wanandroid.core.ReadingReference as SavedReference
import com.example.duskmvx.wanandroid.core.ReadingSession
import com.example.duskmvx.wanandroid.core.WanStorage
import com.lzq.dusk.navigation.route.DuskRoute

/** 导航层的阅读引用转为持久化记录里的文章身份；文章地址无效时无法表示。 */
internal fun ReaderReference.toReading(): SavedReference? = fallback()?.let { SavedReference(it, source) }

/** 持久化记录里的文章身份还原为导航层的阅读引用。 */
internal fun SavedReference.toReader(): ReaderReference = ReaderReference(article, source)

/** 会话没有记录，或它的条目与当前文章都已不在返回栈里：没有保留的意义。 */
internal fun ReadingSession?.isOrphaned(stack: List<DuskRoute>): Boolean {
    val session = this ?: return true
    return stack.none { route ->
        when (route) {
            is ReaderReference -> route.owns(session.entry) || route.owns(session.current)
            is ReaderRoute -> route.readerReference()?.owns(session.entry) == true
            is ArticleRoute -> session.entry.source == null && session.entry.article.matchesWanArticleNumber(route.id)
            else -> false
        }
    }
}

internal fun ReaderRoute.readerReference(): ReaderReference? = WanRoutes.decodeReference(value)
    ?: WanRoutes.decodeReader(value)?.let { ReaderReference(it.article, null) }

private fun ReaderReference.owns(saved: SavedReference): Boolean = toReading()?.showsSamePage(saved) == true

/** 持久化记录里的两篇文章是否是阅读页里的同一页：来源页与地址相同即可，摘要字段变化不算换了一篇。 */
private fun SavedReference.showsSamePage(other: SavedReference): Boolean = article.link == other.article.link && source == other.source

/** 单个阅读条目的会话记录器：阅读页显示哪篇就记哪篇，进度变化时覆盖同一条记录。 */
internal class ReaderSessionRecorder(private val storage: WanStorage, private val entry: ReaderReference) {
    /** 阅读页开始展示某篇文章；返回这篇文章上次保存的进度，首次打开时在顶部。 */
    fun show(article: Article): ReadingProgress {
        val target = SavedReference(article, entry.source)
        val saved = storage.readingSession.value?.takeIf { it.current.showsSamePage(target) }?.progress ?: ReadingProgress()
        save(target, saved)
        return saved
    }

    /**
     * 保存某篇文章的滚动进度；多久保存一次由调用方负责。
     *
     * 切换到相邻文章后，上一篇迟到的滚动事件和节流中的补写不再代表正在阅读的内容：
     * 只有这篇文章仍是当前文章时才写入。
     */
    fun progress(article: Article, value: ReadingProgress) {
        val target = SavedReference(article, entry.source)
        val session = storage.readingSession.value ?: return
        if (!entry.owns(session.entry) || !session.current.showsSamePage(target)) return
        save(target, value)
    }

    private fun save(target: SavedReference, progress: ReadingProgress) {
        val owner = entry.toReading() ?: return
        storage.saveReadingSession(ReadingSession(owner, target, progress))
    }
}

/**
 * 记录读者是否正按着这片区域。
 *
 * 挂在承载网页的节点上，在初始传递里先于网页看到按下与抬起：只观察，不拦截也不消费事件，
 * 这样网页照常处理点击、滚动与手势。
 *
 * @param touching 按下期间为真，全部抬起或取消后为假。
 */
internal fun Modifier.trackReaderTouch(touching: MutableState<Boolean>): Modifier = pointerInput(touching) {
    awaitPointerEventScope {
        while (true) {
            val pressed = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed }
            if (touching.value != pressed) touching.value = pressed
        }
    }
}

/**
 * 为当前文章建立阅读位置跟踪。
 *
 * 登记在组合提交后进行，位置跟踪本身在登记之前就可以接收网页事件。
 */
@Composable
internal fun rememberReaderPosition(session: ReaderSessionRecorder?, article: Article): ReadingPosition? {
    val scope = rememberCoroutineScope()
    // 保存回调绑定这篇文章：切换文章后，旧的位置跟踪补写的进度不会记到新文章上。
    val position = remember(session, article) { session?.let { ReadingPosition(scope) { progress -> it.progress(article, progress) } } }
    LaunchedEffect(position) { if (position != null && session != null) position.arm(session.show(article)) }
    // 退到后台或离开组合时立即落盘，之后的进程被杀也不丢进度。
    LifecycleStartEffect(position) {
        onStopOrDispose { position?.flush() }
    }
    return position
}

/**
 * 冷启动时阅读页的恢复入口。
 *
 * 框架自己保存的返回栈优先：旋转、系统回收后重建都由它还原，这里给出的初始栈不会被使用。
 * 没有保存的返回栈时，持久化的阅读会话里若有文章，就把它放进初始返回栈，首帧直接落在阅读页；
 * 深链启动以深链为准，不恢复。
 *
 * @return 初始返回栈，从根到栈顶。
 */
@Composable
internal fun rememberReaderRestore(storage: WanStorage, deepLinked: Boolean): List<DuskRoute> {
    val session by storage.readingSession.collectAsStateWithLifecycle()
    return remember(session, deepLinked) {
        val reference = if (deepLinked) null else session?.current?.toReader()
        if (reference == null) listOf(MainRoute) else listOf(MainRoute, reference)
    }
}

/**
 * 阅读会话的存续。
 *
 * 所属的阅读条目还在返回栈里就保留；离开返回栈（返回、重置、被替换）后清除，之后的冷启动回到首页。
 * 深链启动时条目不在栈里，残留的会话同样被清掉。用户结束页面（例如在阅读页按返回键退出）时也清除；
 * 旋转与系统回收后的重建不算结束。系统直接回收进程、或从最近任务移除后进程被杀时没有结束回调，
 * 会话保留，下次启动回到阅读页，与「被杀后恢复」同口径。
 *
 * @param stack 当前返回栈快照，变化时重新判定。
 */
@Composable
internal fun ReaderSessionLifetime(storage: WanStorage, stack: List<DuskRoute>, liveStack: () -> List<DuskRoute> = { stack }) {
    val session by storage.readingSession.collectAsStateWithLifecycle()
    val retained = remember(stack, session) { !session.isOrphaned(stack) }
    LaunchedEffect(stack, retained) {
        // 判定到执行之间阅读页可能刚登记了新会话，清除前按执行时的会话与返回栈再确认一次。
        if (!retained && storage.readingSession.value.isOrphaned(liveStack())) storage.clearReadingSession()
    }
    val activity = LocalActivity.current
    DisposableEffect(storage, activity) {
        onDispose { if (activity?.isFinishing == true) storage.clearReadingSession() }
    }
}
