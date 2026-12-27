package com.example.duskmvx.wanandroid

import kotlinx.serialization.json.JsonPrimitive
import okhttp3.mockwebserver.*
import java.net.URLDecoder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/** 设备取证只需要可读 JSON，用轻量递归编码替代已移除的反射序列化库。 */
internal fun evidenceJson(value:Any?):String=when(value){
    null->"null"
    is String->JsonPrimitive(value).toString()
    is Number,is Boolean->value.toString()
    is Map<*,*>,is Iterable<*>,is Array<*>->when(value){
        is Map<*,*>->
            value.entries.joinToString(",", "{", "}") { (key, item) -> JsonPrimitive(key.toString()).toString() + ":" + evidenceJson(item) }
        is Iterable<*>->value.joinToString(",", "[", "]"){evidenceJson(it)}
        else->(value as Array<*>).joinToString(",", "[", "]"){evidenceJson(it)}
    }
    else->JsonPrimitive(value.toString()).toString()
}

/** 受控服务按官方信封提供可重复的设备场景，不向真实站点写测试数据。 */
class MockWanServer : AutoCloseable {
    val server=MockWebServer()
    val fail=AtomicBoolean(false)
    val imageFail=AtomicBoolean(false)
    val internalArticles=AtomicBoolean(false)
    val internalBanner=AtomicBoolean(false)
    val delay=AtomicLong(0)
    val webDelay=AtomicLong(0)
    val webStatus=java.util.concurrent.atomic.AtomicInteger(200)
    /** 受控原文页面；为空时返回默认的短文。 */
    val webBody=java.util.concurrent.atomic.AtomicReference<String?>(null)
    val paths=java.util.concurrent.CopyOnWriteArrayList<String>()
    val forms=java.util.concurrent.CopyOnWriteArrayList<Map<String,String>>()
    val failures=java.util.concurrent.ConcurrentHashMap<String,Pair<Int,String>>()
    val responseDelays=java.util.concurrent.ConcurrentHashMap<String,Long>()
    val todoRows=java.util.concurrent.CopyOnWriteArrayList<Map<String,Any>>()
    val collectionRows=java.util.concurrent.CopyOnWriteArrayList<Map<String,Any>>()
    val toolRows=java.util.concurrent.CopyOnWriteArrayList<Map<String,Any>>()
    val shareRows=java.util.concurrent.CopyOnWriteArrayList<Map<String,Any>>()
    private val sequence=java.util.concurrent.atomic.AtomicInteger(500)
    init { server.dispatcher=object:Dispatcher() { override fun dispatch(request: RecordedRequest):MockResponse {
        val path=request.requestUrl!!.encodedPath
        paths+=request.path.orEmpty()
        if(path.startsWith("/image/"))return if(imageFail.get())MockResponse().setResponseCode(503) else MockResponse().setHeader("Content-Type","image/png").setBody(okio.Buffer().write(java.util.Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=")))
        val form=request.body.clone().readUtf8().split("&").filter{it.contains("=")}.associate {part->val pair=part.split("=",limit=2);URLDecoder.decode(pair[0],"UTF-8") to URLDecoder.decode(pair[1],"UTF-8")}
        if(form.isNotEmpty())forms+=form
        failures[path]?.let{(code,message)->return MockResponse().setHeader("Content-Type","application/json; charset=utf-8").setBody(evidenceJson(mapOf("data" to null,"errorCode" to code,"errorMsg" to message)))}
        if(fail.get())return MockResponse().setResponseCode(503).setBody("暂时维护")
        if(path.startsWith("/web"))return MockResponse().setResponseCode(webStatus.get()).setHeadersDelay(webDelay.get(),TimeUnit.MILLISECONDS).setHeader("Content-Type","text/html; charset=utf-8").setBody(webBody.get()?: "<html><body><h1>受控阅读正文</h1><p>阅读成功</p><a href='/web/next'>下一段</a></body></html>")
        val page=Regex("/([0-9]+)/json").find(path)?.groupValues?.get(1)?.toIntOrNull()?:0
        fun article(id:Int)=mapOf("id" to id,"title" to "阅读文章 $id","link" to if(internalArticles.get())"https://wanandroid.com/blog/show/999" else server.url("/web/ok?id=$id").toString(),"author" to "暮光读者","shareUser" to "分享者","chapterId" to 60,"chapterName" to "移动开发","superChapterName" to "知识体系","niceDate" to "刚刚","userId" to 99,"collect" to false)
        fun pageData(rows:List<Any> = List(20){article(page*20+it+1)})=mapOf("datas" to rows,"over" to (page>=1),"curPage" to page+1,"total" to 40,"pageCount" to 2)
        val chapter=mapOf("id" to 60,"name" to "移动开发","children" to listOf(mapOf("id" to 60,"name" to "Android")),"articleList" to listOf(article(1)))
        val user=mapOf("id" to 99,"username" to "测试读者","nickname" to "暮光读者","collectIds" to emptyList<Int>())
        val coin=mapOf("coinCount" to 123,"level" to 2,"rank" to "42","userId" to 99,"username" to "暮光读者")
        val data:Any?=when {
            Regex("/lg/collect/[0-9]+/json").matches(path)->{val id=path.split("/")[3].toInt();collectionRows+=article(id)+mapOf("id" to sequence.incrementAndGet(),"originId" to id);null}
            path.startsWith("/lg/uncollect_originId/")->{val id=path.split("/")[3].toInt();collectionRows.removeAll{it["originId"]==id};null}
            path=="/lg/todo/add/json"->{val value=mapOf("id" to sequence.incrementAndGet(),"title" to form["title"].orEmpty(),"content" to form["content"].orEmpty(),"dateStr" to form["date"].orEmpty(),"type" to (form["type"]?.toIntOrNull()?:1),"priority" to (form["priority"]?.toIntOrNull()?:1),"status" to 0);todoRows+=value;value}
            // 单次更新一次发布，读取线程不能看到先删除再插入造成的临时空表。
            path.startsWith("/lg/todo/update/")->{val id=path.split("/")[4].toInt();val old=todoRows.first{it["id"]==id};val value=old+mapOf("title" to form["title"].orEmpty(),"content" to form["content"].orEmpty(),"dateStr" to form["date"].orEmpty(),"status" to (form["status"]?.toIntOrNull()?:0));todoRows.replaceAll{if(it["id"]==id)value else it};value}
            path.startsWith("/lg/todo/done/")->{val id=path.split("/")[4].toInt();val old=todoRows.first{it["id"]==id};val value=old+("status" to (form["status"]?.toIntOrNull()?:0));todoRows.replaceAll{if(it["id"]==id)value else it};value}
            path.startsWith("/lg/todo/delete/")->{val id=path.split("/")[4].toInt();todoRows.removeAll{it["id"]==id};null}
            path.startsWith("/lg/todo/v2/list/")->pageData(todoRows.filter{row->request.requestUrl!!.queryParameter("status")?.let{it.toInt()==row["status"]}?:true})+("over" to true)
            path=="/lg/collect/add/json"->{val value=mapOf("id" to sequence.incrementAndGet(),"title" to form["title"].orEmpty(),"author" to form["author"].orEmpty(),"link" to form["link"].orEmpty(),"originId" to -1);collectionRows+=value;value}
            path.startsWith("/lg/collect/user_article/update/")->{val id=path.split("/")[5].toInt();val old=collectionRows.first{it["id"]==id};val value=old+form;collectionRows.replaceAll{if(it["id"]==id)value else it};value}
            path.startsWith("/lg/uncollect/")->{val id=path.split("/")[3].toInt();collectionRows.removeAll{it["id"]==id};null}
            path.startsWith("/lg/collect/list/")->pageData(collectionRows.toList())+("over" to true)
            path=="/lg/collect/addtool/json"->{val value=mapOf("id" to sequence.incrementAndGet(),"name" to form["name"].orEmpty(),"link" to form["link"].orEmpty());toolRows+=value;value}
            path=="/lg/collect/updatetool/json"->{val id=form["id"]!!.toInt();val value=mapOf("id" to id,"name" to form["name"].orEmpty(),"link" to form["link"].orEmpty());toolRows.replaceAll{if(it["id"]==id)value else it};value}
            path=="/lg/collect/deletetool/json"->{val id=form["id"]!!.toInt();toolRows.removeAll{it["id"]==id};null}
            path=="/lg/collect/usertools/json"->toolRows.toList()
            path=="/lg/user_article/add/json"->{shareRows+=mapOf("id" to sequence.incrementAndGet(),"title" to form["title"].orEmpty(),"link" to form["link"].orEmpty());null}
            path.startsWith("/lg/user_article/delete/")->{val id=path.split("/")[4].toInt();shareRows.removeAll{it["id"]==id};null}
            path=="/user/login"||path=="/user/register"->user
            path=="/user/lg/userinfo/json"->mapOf("coinInfo" to coin,"userInfo" to user)
            path=="/lg/coin/userinfo/json"->coin
            path.contains("count_unread")->2
            path=="/banner/json"->(1..3).map{mapOf("id" to it,"title" to "发现值得读的好内容 $it","imagePath" to server.url("/image/$it.png").toString(),"url" to if(internalBanner.get())"https://www.wanandroid.com/navi" else server.url("/web/ok").toString())}
            path=="/article/top/json"||path=="/popular/wenda/json"->listOf(article(101))
            path=="/hotkey/json"->listOf(mapOf("id" to 1,"name" to "Compose"),mapOf("id" to 2,"name" to "Kotlin"))
            path=="/tree/json"||path=="/project/tree/json"||path.contains("/sublist/")->listOf(chapter)
            path=="/wxarticle/chapters/json"->listOf(mapOf("id" to 408,"name" to "鸿洋"),mapOf("id" to 409,"name" to "郭霖"))
            path=="/navi/json"->listOf(mapOf("cid" to 60,"name" to "开发工具","articles" to listOf(article(1),article(2))))
            path=="/friend/json"||path=="/tools/list/json"->listOf(mapOf("id" to 1,"name" to "开发者工具","link" to server.url("/web/ok").toString(),"category" to "开发","icon" to server.url("/image/site.png").toString(),"desc" to "让开发更轻松"))
            path=="/harmony/index/json"->mapOf("links" to chapter,"open_sources" to chapter,"tools" to chapter)
            path=="/popular/column/json"->listOf(chapter+("subChapterId" to 60))
            path=="/popular/route/json"->listOf(chapter+mapOf("subChapterId" to 60,"cover" to server.url("/image/route.png").toString()))
            path=="/maven_pom/package/json"->listOf("androidx.compose","androidx.lifecycle")
            path=="/maven_pom/search/json"->listOf(mapOf("groupName" to "androidx.compose","artifactMap" to mapOf("runtime" to listOf(mapOf("group" to "androidx.compose","artifact" to "runtime","version" to "1.13.0")))))
            path=="/user/99/share_articles/1/json"->mapOf("coinInfo" to coin,"shareArticles" to (pageData(shareRows.toList())+("over" to true)))
            path.contains("/share_articles/")||path.contains("/private_articles/")->mapOf("coinInfo" to coin,"shareArticles" to pageData())
            path.contains("/comments/")->pageData(listOf(mapOf("id" to 1,"userName" to "读者","content" to "很有帮助的解答","replyComments" to emptyList<Any>())))
            path.contains("/coin/rank/")->pageData(listOf(coin))
            path.contains("/lg/coin/list/")->pageData(listOf(mapOf("id" to 1,"coinCount" to 10,"reason" to "阅读分享","desc" to "分享文章奖励")))
            path.contains("message/lg/")->pageData(listOf(mapOf("id" to 1,"title" to "欢迎来到暮光阅读","content" to "收藏你喜欢的知识","niceDate" to "今天")))
            path.contains("/list/")||path.contains("/listproject/")||path.contains("/query/")->pageData()
            path=="/user/logout/json"->null
            else->emptyList<Any>()
        }
        return MockResponse().setHeader("Content-Type","application/json; charset=utf-8").setHeader("Set-Cookie","LOGINUserName=fixture; Path=/; HttpOnly").setBody(evidenceJson(mapOf("data" to data,"errorCode" to 0,"errorMsg" to ""))).setBodyDelay(responseDelays[path] ?: delay.get(),TimeUnit.MILLISECONDS)
    } }; server.start() }
    /** 本机回环地址用于调试启动参数。 */
    val base get()=server.url("/").toString()
    /** 释放测试监听端口。 */
    override fun close() { server.shutdown() }
}
