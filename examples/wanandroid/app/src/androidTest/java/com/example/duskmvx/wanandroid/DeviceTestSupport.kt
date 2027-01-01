package com.example.duskmvx.wanandroid

import android.app.Activity
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.uiautomator.UiDevice
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dusk.R as DuskR
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

/** 分别核对两种语言的固定文案，再按设备实际资源定位控件。 */
internal fun verifiedDuskText(@StringRes id: Int, chinese: String, english: String): String {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    fun text(locale: Locale) = context.createConfigurationContext(
        Configuration().apply { setLocale(locale) },
    ).getString(id)
    assertEquals(chinese, text(Locale.SIMPLIFIED_CHINESE))
    assertEquals(english, text(Locale.US))
    return context.getString(id)
}

/** 主文档错误按完整译文及状态码匹配，避免只检查数字。 */
internal fun sourceServerError(status: Int) = verifiedDuskText(
    DuskR.string.dusk_error_webview_source_server_returned_please_try_again,
    "原文服务器返回 %1\$s，请重试", "The source server returned %1\$s. Please try again.",
).format(status)

/** 截图偶发失败时重试；超大分辨率下 UiDevice 取不到时改用 UiAutomation 位图兜底。 */
internal fun captureScreenshot(device:UiDevice,file:File) {
    repeat(5) { if(device.takeScreenshot(file))return;SystemClock.sleep(200) }
    val bitmap=InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
    if(bitmap!=null) {
        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        bitmap.recycle()
        return
    }
    // 超大分辨率下两种位图接口都可能返回空，直接落盘 screencap 的 PNG 输出。
    val _ = runCatching {
        val descriptor=InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("screencap -p")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
    }
    assertTrue("截图失败：${file.name}",file.length()>0)
}

/** 持续重绘时主线程不会空闲，取证不能再向主线程同步请求。 */
internal object DeviceEvidence {
    @Volatile var testName="未知用例"
    @Volatile var testThread:Thread?=null
    @Volatile var armed=false
    fun dump(reason:String,elapsedMs:Long):File {
        val dir=File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),"v2-evidence").apply{mkdirs()}
        val name=(testName+"-"+reason).replace(Regex("[^a-zA-Z0-9一-龥._-]"),"_").take(180)
        val file=File(dir,"$name-${SystemClock.elapsedRealtimeNanos()}.txt")
        val stacks=Thread.getAllStackTraces();val main=Looper.getMainLooper().thread;val test=testThread
        val ordered=(listOfNotNull(main,test)+stacks.keys.sortedBy{it.name}).distinct()
        file.bufferedWriter().use{out->
            out.appendLine("用例：$testName；原因：$reason；已用时：$elapsedMs 毫秒")
            ordered.forEach{thread->out.appendLine("线程：${thread.name}；状态：${thread.state}");(stacks[thread]?:thread.stackTrace).forEach{out.appendLine("    at $it")};out.appendLine()}
        }
        return file
    }
}

/** 普通消息不要求主线程空闲，避免重绘与测试帧时钟互相等待；超时取消尚未执行的操作并留下线程证据。 */
internal fun <T> mainThreadAccess(timeoutMs:Long=10000,description:String="主线程读写",block:()->T):T {
    if(Looper.myLooper()==Looper.getMainLooper())return block()
    val task=FutureTask(block);val handler=Handler(Looper.getMainLooper());val started=SystemClock.elapsedRealtime()
    check(handler.post(task)){"无法投递：$description"}
    try{return task.get(timeoutMs,TimeUnit.MILLISECONDS)}
    catch(error:ExecutionException){throw error.cause?:error}
    catch(error:TimeoutException){
        task.cancel(false);handler.removeCallbacks(task)
        val file=DeviceEvidence.dump(description,SystemClock.elapsedRealtime()-started)
        throw AssertionError("等待 $description 超过 $timeoutMs 毫秒；线程证据：${file.absolutePath}",error)
    }catch(error:InterruptedException){task.cancel(false);handler.removeCallbacks(task);Thread.currentThread().interrupt();throw error}
}

/** 从生命周期监视器取得当前实例，重建后也不复用旧页面；不能先等待主线程空闲。 */
internal inline fun <reified A:Activity,T> ActivityScenario<A>.withActivity(timeoutMs:Long=10000,description:String="读取或更新页面",crossinline block:(A)->T):T=mainThreadAccess(timeoutMs,description){
    val monitor=ActivityLifecycleMonitorRegistry.getInstance()
    val activity=listOf(Stage.RESUMED,Stage.STARTED,Stage.CREATED,Stage.PAUSED,Stage.STOPPED).firstNotNullOfOrNull{stage->monitor.getActivitiesInStage(stage).filterIsInstance<A>().lastOrNull{!it.isDestroyed}}
    block(checkNotNull(activity){"未找到当前页面：${A::class.java.name}"})
}

/** 等待失败时保留异常类型并补充线程证据，条件自身抛错也必须能追查。 */
internal fun ComposeTestRule.waitUntilEvidence(timeoutMillis:Long=1000,description:String="界面等待条件",condition:()->Boolean) {
    val started=SystemClock.elapsedRealtime()
    try{this.waitUntil(timeoutMillis,condition)}catch(error:Throwable){
        val file=DeviceEvidence.dump(description,SystemClock.elapsedRealtime()-started)
        val message="${error.message}；$description；时限 $timeoutMillis 毫秒；线程证据：${file.absolutePath}"
        val enriched=runCatching{error.javaClass.getConstructor(String::class.java).newInstance(message).also{it.initCause(error)}}.getOrNull()
            ?:if(error.javaClass==AssertionError::class.java)AssertionError(message,error)else error.also{it.addSuppressed(AssertionError(message))}
        throw enriched
    }
}

/** 以提示条的关闭语义和图标按钮定位，避免系统语言改变关闭文案。 */
internal val snackbarCloseButton = hasAnyAncestor(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)) and
    hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)

/** 登录与注册共用同一个提交按钮，任一请求到达受控服务即算一次提交。 */
internal fun MockWanServer.loginAttempts()=paths.count{it.startsWith("/user/login")||it.startsWith("/user/register")}

/** 点击提交以后端结果为准：输入法顶起底部弹层时，按下与抬起之间按钮移位会让这一次点击落空，未生效时节流重点。
 *  提交节点随弹层关闭已经不存在时不再点击，只继续等结果；按钮在请求在途时禁用，重点不会重复发请求；超时仍由 waitUntilEvidence 抛出并留下线程证据。 */
internal fun ComposeTestRule.clickUntilEffect(node:SemanticsMatcher,timeoutMillis:Long=10000,throttleMillis:Long=500,effect:()->Boolean) {
    var nextClickAt=0L
    waitUntilEvidence(timeoutMillis,"提交生效") {
        val done=effect()
        val now=SystemClock.elapsedRealtime()
        val matches=if(done)emptyList()else onAllNodes(node).fetchSemanticsNodes()
        if(!done && now>=nextClickAt && matches.isNotEmpty() && !matches.last().config.contains(SemanticsProperties.Disabled)) {
            // 取到节点后弹层恰好关闭时会找不到节点；结果若已生效下一轮即返回，否则照常超时，所以只放过这一种断言错误。
            try{onNode(node).performClick()}catch(error:AssertionError){if(!error.message.orEmpty().let{it.startsWith("Failed to inject touch input.")&&it.contains("could not find any node")})throw error}
            nextClickAt=now+throttleMillis
        }
        done
    }
}

/** 行、弹层这些界面结果是应用自己的异步流程产出的，后端状态就绪不等于语义树就绪：点击下一步之前先等目标标签出现。 */
internal fun ComposeTestRule.awaitTag(tag:String,timeoutMillis:Long=10000,description:String="等待节点进入语义树") {
    waitUntilEvidence(timeoutMillis,description) { onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
}

/** 首页列表首帧只有头部和占位，等首篇数据进入列表语义后再滚动。横屏时首篇可能尚未组合，按行键也能确认它已就绪。 */
internal fun ComposeTestRule.awaitHomeArticle(timeoutMillis:Long,requested:()->Boolean={true}) {
    waitUntilEvidence(timeoutMillis,"等待首页首篇文章") {
        if(!requested())return@waitUntilEvidence false
        val list=onAllNodesWithTag(WanTestTags.LIST).fetchSemanticsNodes().singleOrNull()?:return@waitUntilEvidence false
        onAllNodesWithTag(WanTestTags.ARTICLE+1).fetchSemanticsNodes().isNotEmpty() ||
            (list.config.getOrNull(SemanticsProperties.IndexForKey)?.invoke("article:1")?:-1)>=0
    }
}

/** 与 awaitTag 对称：弹层关闭、行被移除这类「必须先消失」的界面变化，同样不能只等后端。 */
internal fun ComposeTestRule.awaitNoTag(tag:String,timeoutMillis:Long=10000,description:String="等待节点离开语义树") {
    waitUntilEvidence(timeoutMillis,description) { onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty() }
}

/** 收尾第一步推进的虚拟时间上限：只用来让挂起的有限动画跑完，与等待时限无关。 */
private const val CLOSE_FRAME_BUDGET_MS=1000L

/** 先推进固定一段虚拟时间释放动画，再结束并确认页面销毁，最后才走框架关闭；任何阶段失败都继续完成后续收尾。
 *  推进量不跟随等待时限：它只用来让挂起的有限动画跑完（下拉刷新的零时长动画加拉伸回弹，几百毫秒虚拟时间足够）；
 *  若照搬时限的 10 秒，页面里留着无限循环的动画时要跑约 600 帧，会拖慢每项用例的收尾，超过时限还会让本来通过的用例在收尾时报失败。 */
internal inline fun <reified A:Activity> closeScenario(compose:ComposeTestRule,scenario:ActivityScenario<A>?,timeoutMs:Long=10000)=closeScenarioInternal(compose,scenario,A::class.java,timeoutMs)

/** 依次尝试收尾的全部阶段，聚合失败而不提前退出。 */
internal fun <A:Activity> closeScenarioInternal(compose:ComposeTestRule,scenario:ActivityScenario<A>?,activityClass:Class<A>,timeoutMs:Long) {
    if(scenario==null)return
    var failure:Throwable?=null
    fun record(error:Throwable){if(failure==null)failure=error else failure.addSuppressed(error)}
    try {
        mainThreadAccess(timeoutMs,"推进收尾帧"){compose.mainClock.advanceTimeBy(CLOSE_FRAME_BUDGET_MS)}
    }catch(error:Throwable){record(error)}
    fun alivePages():List<Activity>{
        val monitor=ActivityLifecycleMonitorRegistry.getInstance()
        return listOf(Stage.RESUMED,Stage.STARTED,Stage.CREATED,Stage.PAUSED,Stage.STOPPED).flatMap{monitor.getActivitiesInStage(it)}.filter{activityClass.isInstance(it)}.distinct()
    }
    fun finishAlivePages()=mainThreadAccess(timeoutMs,"结束页面"){alivePages().filter{!it.isDestroyed&&!it.isFinishing}.forEach{it.finishAndRemoveTask()}}
    try {
        finishAlivePages()
        val started=SystemClock.elapsedRealtime()
        while(true){
            // 配置变更会在 finish 之后重建页面；每轮重新收集并结束新实例，避免收尾一直等不到销毁。
            val remaining=mainThreadAccess(timeoutMs,"确认页面销毁"){alivePages().filter{!it.isDestroyed}.also{list->list.filter{!it.isFinishing}.forEach{it.finishAndRemoveTask()}}}
            if(remaining.isEmpty())break
            val elapsed=SystemClock.elapsedRealtime()-started
            if(elapsed>=timeoutMs){
                val states=mainThreadAccess(timeoutMs,"读取页面状态"){
                    val monitor=ActivityLifecycleMonitorRegistry.getInstance()
                    alivePages().joinToString{page->
                        val stage=listOf(Stage.RESUMED,Stage.STARTED,Stage.CREATED,Stage.PAUSED,Stage.STOPPED).firstOrNull{monitor.getActivitiesInStage(it).contains(page)}
                        "${page.javaClass.simpleName}@${System.identityHashCode(page)} finishing=${page.isFinishing} changing=${page.isChangingConfigurations} destroyed=${page.isDestroyed} stage=$stage"
                    }
                }
                throw AssertionError("等待页面销毁超过 $timeoutMs 毫秒；页面=$states；线程证据：${DeviceEvidence.dump("页面销毁",timeoutMs)}")
            }
            SystemClock.sleep(10)
        }
    }catch(error:Throwable){record(error)}finally{
        try{scenario.close()}catch(error:Throwable){record(error)}
    }
    failure?.let{throw it}
}

/** 显式收尾替代隐式关闭，异常路径也先释放页面，保留原始失败。 */
internal inline fun <reified A:Activity,T> ActivityScenario<A>.useScenario(compose:ComposeTestRule,block:(ActivityScenario<A>)->T):T {
    var failure:Throwable?=null
    try{return block(this)}catch(error:Throwable){failure=error;throw error}finally{try{closeScenario(compose,this)}catch(error:Throwable){if(failure==null)throw error else failure.addSuppressed(error)}}
}

/** 超时核心不依赖界面线程和测试时钟，出口可注入以验证触发次数与守护线程释放。 */
internal class DeviceGuardCore(private val timeoutMs:Long,private val name:String,private val testThread:Thread=Thread.currentThread(),private val onTimeout:(String,File)->Unit):AutoCloseable {
    private val stopped=CountDownLatch(1)
    private val decided=AtomicBoolean(false)
    private val started=SystemClock.elapsedRealtime()
    val thread=Thread({
        if(!stopped.await(timeoutMs,TimeUnit.MILLISECONDS)&&decided.compareAndSet(false,true)){
            val elapsed=SystemClock.elapsedRealtime()-started
            val file=DeviceEvidence.dump("看门狗-$name",elapsed)
            onTimeout("设备测试超时：$name；已用 $elapsed 毫秒；时限 $timeoutMs 毫秒；线程证据：${file.absolutePath}",file)
        }
    },"device-guard-$name").apply{isDaemon=true;start()}
    override fun close(){decided.compareAndSet(false,true);stopped.countDown();if(Thread.currentThread()!=thread)thread.join(10000);check(!thread.isAlive){"看门狗守护线程未退出：$name"}}
}

/** 最外层规则覆盖建页与收尾；主线程无法空闲时由独立守护线程取证并结束整轮仪器化测试。 */
class DeviceGuardRule(private val timeoutMs:Long=300000):TestRule {
    override fun apply(base:Statement,description:Description)=object:Statement(){
        override fun evaluate(){
            DeviceEvidence.testName=description.className+"."+description.methodName;DeviceEvidence.testThread=Thread.currentThread();DeviceEvidence.armed=true
            val guard=DeviceGuardCore(timeoutMs,DeviceEvidence.testName){message,_->
                Log.e("DeviceGuard",message)
                Thread({SystemClock.sleep(10000);android.os.Process.killProcess(android.os.Process.myPid())},"device-guard-exit").apply{isDaemon=true;start()}
                InstrumentationRegistry.getInstrumentation().finish(Activity.RESULT_CANCELED,Bundle().apply{putString("stream","\n$message\n");putString("shortMsg",message);putString("longMsg",message)})
            }
            try{
                val app=InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as? WanApplication
                if(app!=null){
                    // 启动恢复改为异步后，用例依赖的存储与队列必须先进入确定状态。
                    when(val startup=runBlocking{app.startupCoordinator.awaitReady()}){
                        is WanStartupState.Failed->throw AssertionError("应用启动恢复失败："+startupFailureReason(startup.error),startup.error)
                        WanStartupState.Restoring->throw AssertionError("应用启动恢复未结束")
                        is WanStartupState.Ready->Unit
                    }
                }
                // 每个用例开始前清空离线收藏队列，避免上一轮任务在本轮的服务地址上重放。
                val _=runCatching{app?.resetFavoriteQueueForTest()}
                base.evaluate()
            }finally{guard.close();DeviceEvidence.armed=false;DeviceEvidence.testThread=null}
        }
    }
}
