package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.network.http.DuskHttpResult
import kotlinx.serialization.json.JsonElement
import retrofit2.http.*

/**
 * 官方接口全集。挂起请求直接返回业务模型和统一失败分类。
 * 写入后无回传的接口使用可空类型，需在网络插件中启用空数据支持。
 */
interface WanEndpoints {
    /** 动态只读路径由调用者传入，响应结构无法预先确定，因此保留信封内的原始数据。 */
    @GET suspend fun get(@Url path: String): DuskHttpResult<JsonElement>
    /** 首页、章节、作者和教程共用文章分页入口。 */
    @GET("article/list/{page}/json") suspend fun articles(@Path("page") page: Int, @Query("cid") cid: Int? = null, @Query("author") author: String? = null, @Query("order_type") order: Int? = null): DuskHttpResult<PageBean<Article>>
    /** 读取首页轮播。 */
    @GET("banner/json") suspend fun banners(): DuskHttpResult<List<Banner>>
    /** 读取常用网站。 */
    @GET("friend/json") suspend fun friends(): DuskHttpResult<List<Friend>>
    /** 读取搜索热词。 */
    @GET("hotkey/json") suspend fun hotkeys(): DuskHttpResult<List<HotKey>>
    /** 读取置顶文章。 */
    @GET("article/top/json") suspend fun top(): DuskHttpResult<List<Article>>
    /** 读取知识体系。 */
    @GET("tree/json") suspend fun tree(): DuskHttpResult<List<Chapter>>
    /** 读取导航分组。 */
    @GET("navi/json") suspend fun navigation(): DuskHttpResult<List<NaviGroup>>
    /** 读取项目分类。 */
    @GET("project/tree/json") suspend fun projectTree(): DuskHttpResult<List<Chapter>>
    /** 项目页码从一开始。 */
    @GET("project/list/{page}/json") suspend fun projects(@Path("page") page: Int, @Query("cid") cid: Int): DuskHttpResult<PageBean<Article>>
    /** 登录后由会话容器保存响应凭据。 */
    @FormUrlEncoded @POST("user/login") suspend fun login(@Field("username") username: String, @Field("password") password: String): DuskHttpResult<User>
    /** 注册仅在用户提交表单时调用。 */
    @FormUrlEncoded @POST("user/register") suspend fun register(@Field("username") username: String, @Field("password") password: String, @Field("repassword") repeated: String): DuskHttpResult<User>
    /** 退出服务器会话。 */
    @GET("user/logout/json") suspend fun logout(): DuskHttpResult<Unit?>
    /** 收藏夹页码从零开始。 */
    @GET("lg/collect/list/{page}/json") suspend fun collections(@Path("page") page: Int): DuskHttpResult<PageBean<Article>>
    /** 收藏站内文章编号。 */
    @POST("lg/collect/{id}/json") suspend fun collect(@Path("id") id: Int): DuskHttpResult<Unit?>
    /** 添加站外收藏。 */
    @FormUrlEncoded @POST("lg/collect/add/json") suspend fun addCollection(@Field("title") title: String, @Field("author") author: String, @Field("link") link: String): DuskHttpResult<CollectionReceipt>
    /** 编辑自己添加的收藏。 */
    @FormUrlEncoded @POST("lg/collect/user_article/update/{id}/json") suspend fun updateCollection(@Path("id") id: Int, @Field("title") title: String, @Field("author") author: String, @Field("link") link: String): DuskHttpResult<CollectionReceipt?>
    /** 通过原文章编号取消收藏。 */
    @POST("lg/uncollect_originId/{id}/json") suspend fun uncollectOrigin(@Path("id") id: Int): DuskHttpResult<Unit?>
    /** 收藏夹条目编号与原文章编号必须分别传入。 */
    @FormUrlEncoded @POST("lg/uncollect/{id}/json") suspend fun uncollect(@Path("id") id: Int, @Field("originId") originId: Int = -1): DuskHttpResult<Unit?>
    /** 读取收藏网站。 */
    @GET("lg/collect/usertools/json") suspend fun userTools(): DuskHttpResult<List<Friend>>
    /** 新增收藏网站。 */
    @FormUrlEncoded @POST("lg/collect/addtool/json") suspend fun addTool(@Field("name") name: String, @Field("link") link: String): DuskHttpResult<Friend>
    /** 编辑收藏网站。 */
    @FormUrlEncoded @POST("lg/collect/updatetool/json") suspend fun updateTool(@Field("id") id: Int, @Field("name") name: String, @Field("link") link: String): DuskHttpResult<Friend>
    /** 删除收藏网站。 */
    @FormUrlEncoded @POST("lg/collect/deletetool/json") suspend fun deleteTool(@Field("id") id: Int): DuskHttpResult<Unit?>
    /** 全站搜索支持空格分隔多词。 */
    @FormUrlEncoded @POST("article/query/{page}/json") suspend fun search(@Path("page") page: Int, @Field("k") keyword: String): DuskHttpResult<PageBean<Article>>
    /** 新建待办，日期采用年月日格式。 */
    @FormUrlEncoded @POST("lg/todo/add/json") suspend fun addTodo(@Field("title") title: String, @Field("content") content: String, @Field("date") date: String, @Field("type") type: Int, @Field("priority") priority: Int): DuskHttpResult<Todo>
    /** 更新待办所有可编辑字段。 */
    @FormUrlEncoded @POST("lg/todo/update/{id}/json") suspend fun updateTodo(@Path("id") id: Int, @Field("title") title: String, @Field("content") content: String, @Field("date") date: String, @Field("status") status: Int, @Field("type") type: Int, @Field("priority") priority: Int): DuskHttpResult<Todo>
    /** 删除待办。 */
    @POST("lg/todo/delete/{id}/json") suspend fun deleteTodo(@Path("id") id: Int): DuskHttpResult<Unit?>
    /** 完成或恢复待办。 */
    @FormUrlEncoded @POST("lg/todo/done/{id}/json") suspend fun doneTodo(@Path("id") id: Int, @Field("status") status: Int): DuskHttpResult<Todo>
    /** 待办分页从一开始，筛选条件为空时不发送。 */
    @GET("lg/todo/v2/list/{page}/json") suspend fun todos(@Path("page") page: Int, @Query("status") status: Int? = null, @Query("type") type: Int? = null, @Query("priority") priority: Int? = null, @Query("orderby") order: Int = 4): DuskHttpResult<PageBean<Todo>>
    /** 读取公开积分排行。 */
    @GET("coin/rank/{page}/json") suspend fun ranking(@Path("page") page: Int): DuskHttpResult<PageBean<CoinInfo>>
    /** 读取自己的积分概况。 */
    @GET("lg/coin/userinfo/json") suspend fun coinInfo(): DuskHttpResult<CoinInfo>
    /** 读取积分明细。 */
    @GET("lg/coin/list/{page}/json") suspend fun coins(@Path("page") page: Int): DuskHttpResult<PageBean<CoinRecord>>
    /** 读取广场分享。 */
    @GET("user_article/list/{page}/json") suspend fun square(@Path("page") page: Int): DuskHttpResult<PageBean<Article>>
    /** 读取指定用户分享及积分概况。 */
    @GET("user/{id}/share_articles/{page}/json") suspend fun shares(@Path("id") id: Int, @Path("page") page: Int): DuskHttpResult<SharePage>
    /** 读取私密文章。 */
    @GET("user/lg/private_articles/{page}/json") suspend fun privateArticles(@Path("page") page: Int): DuskHttpResult<SharePage>
    /** 删除自己的分享。 */
    @POST("lg/user_article/delete/{id}/json") suspend fun deleteShare(@Path("id") id: Int): DuskHttpResult<Unit?>
    /** 发布分享文章。 */
    @FormUrlEncoded @POST("lg/user_article/add/json") suspend fun addShare(@Field("title") title: String, @Field("link") link: String): DuskHttpResult<Unit?>
    /** 读取问答。 */
    @GET("wenda/list/{page}/json") suspend fun questions(@Path("page") page: Int): DuskHttpResult<PageBean<Article>>
    /** 读取问答评论与嵌套回复。 */
    @GET("wenda/comments/{id}/json") suspend fun comments(@Path("id") id: Int): DuskHttpResult<PageBean<Comment>>
    /** 读取当前用户与收藏编号。 */
    @GET("user/lg/userinfo/json") suspend fun userInfo(): DuskHttpResult<UserInfo>
    /** 读取未读消息数。 */
    @GET("message/lg/count_unread/json") suspend fun unreadCount(): DuskHttpResult<Int>
    /** 访问未读列表后服务端会标记已读。 */
    @GET("message/lg/unread_list/{page}/json") suspend fun unread(@Path("page") page: Int): DuskHttpResult<PageBean<Message>>
    /** 读取已读消息。 */
    @GET("message/lg/readed_list/{page}/json") suspend fun read(@Path("page") page: Int): DuskHttpResult<PageBean<Message>>
    /** 读取公众号目录。 */
    @GET("wxarticle/chapters/json") suspend fun wxChapters(): DuskHttpResult<List<WxChapter>>
    /** 读取公众号文章并可在本号内搜索。 */
    @GET("wxarticle/list/{id}/{page}/json") suspend fun wxArticles(@Path("id") id: Int, @Path("page") page: Int, @Query("k") keyword: String? = null): DuskHttpResult<PageBean<Article>>
    /** 读取最新项目。 */
    @GET("article/listproject/{page}/json") suspend fun latestProjects(@Path("page") page: Int): DuskHttpResult<PageBean<Article>>
    /** 读取工具目录。 */
    @GET("tools/list/json") suspend fun tools(): DuskHttpResult<List<Tool>>
    /** 读取教程目录。 */
    @GET("chapter/547/sublist/json") suspend fun tutorials(): DuskHttpResult<List<Chapter>>
    /** 读取鸿蒙三组内容。 */
    @GET("harmony/index/json") suspend fun harmony(): DuskHttpResult<Harmony>
    /** 读取热门问答。 */
    @GET("popular/wenda/json") suspend fun popularQuestions(): DuskHttpResult<List<Article>>
    /** 读取热门专栏。 */
    @GET("popular/column/json") suspend fun columns(): DuskHttpResult<List<Chapter>>
    /** 读取学习路线。 */
    @GET("popular/route/json") suspend fun routes(): DuskHttpResult<List<Chapter>>
    /** 读取构件分类。 */
    @GET("maven_pom/package/json") suspend fun mavenPackages(): DuskHttpResult<List<String>>
    /** 查询构件与版本。 */
    @GET("maven_pom/search/json") suspend fun mavenSearch(@Query("k") keyword: String): DuskHttpResult<List<MavenArtifact>>
}
