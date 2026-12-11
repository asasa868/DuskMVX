package com.example.duskmvx.wanandroid.core

import kotlinx.serialization.json.JsonElement
import retrofit2.Call
import retrofit2.http.*

/**
 * 官方接口全集（Retrofit 声明层）。
 *
 * 2.0 只保留 Retrofit 的声明式请求构建：每个方法返回尚未执行的 [Call]，
 * 由 [WanGateway] 通过 `DuskNetwork.execute` 统一发出，信封解析、业务码分类与
 * 失败语义全部走 `DuskHttpResult`，示例不再自建请求栈或响应适配器。
 */
interface WanEndpoints {
    /** 兼容能力演示中的动态只读请求。 */
    @GET fun get(@Url path: String): Call<JsonElement>
    /** 首页、章节、作者和教程共用文章分页入口。 */
    @GET("article/list/{page}/json") fun articles(@Path("page") page: Int, @Query("cid") cid: Int? = null, @Query("author") author: String? = null, @Query("order_type") order: Int? = null): Call<JsonElement>
    /** 读取首页轮播。 */
    @GET("banner/json") fun banners(): Call<JsonElement>
    /** 读取常用网站。 */
    @GET("friend/json") fun friends(): Call<JsonElement>
    /** 读取搜索热词。 */
    @GET("hotkey/json") fun hotkeys(): Call<JsonElement>
    /** 读取置顶文章。 */
    @GET("article/top/json") fun top(): Call<JsonElement>
    /** 读取知识体系。 */
    @GET("tree/json") fun tree(): Call<JsonElement>
    /** 读取导航分组。 */
    @GET("navi/json") fun navigation(): Call<JsonElement>
    /** 读取项目分类。 */
    @GET("project/tree/json") fun projectTree(): Call<JsonElement>
    /** 项目页码从一开始。 */
    @GET("project/list/{page}/json") fun projects(@Path("page") page: Int, @Query("cid") cid: Int): Call<JsonElement>
    /** 登录后由会话容器保存响应凭据。 */
    @FormUrlEncoded @POST("user/login") fun login(@Field("username") username: String, @Field("password") password: String): Call<JsonElement>
    /** 注册仅在用户提交表单时调用。 */
    @FormUrlEncoded @POST("user/register") fun register(@Field("username") username: String, @Field("password") password: String, @Field("repassword") repeated: String): Call<JsonElement>
    /** 退出服务器会话。 */
    @GET("user/logout/json") fun logout(): Call<JsonElement>
    /** 收藏夹页码从零开始。 */
    @GET("lg/collect/list/{page}/json") fun collections(@Path("page") page: Int): Call<JsonElement>
    /** 收藏站内文章编号。 */
    @POST("lg/collect/{id}/json") fun collect(@Path("id") id: Int): Call<JsonElement>
    /** 添加站外收藏。 */
    @FormUrlEncoded @POST("lg/collect/add/json") fun addCollection(@Field("title") title: String, @Field("author") author: String, @Field("link") link: String): Call<JsonElement>
    /** 编辑自己添加的收藏。 */
    @FormUrlEncoded @POST("lg/collect/user_article/update/{id}/json") fun updateCollection(@Path("id") id: Int, @Field("title") title: String, @Field("author") author: String, @Field("link") link: String): Call<JsonElement>
    /** 通过原文章编号取消收藏。 */
    @POST("lg/uncollect_originId/{id}/json") fun uncollectOrigin(@Path("id") id: Int): Call<JsonElement>
    /** 收藏夹条目编号与原文章编号必须分别传入。 */
    @FormUrlEncoded @POST("lg/uncollect/{id}/json") fun uncollect(@Path("id") id: Int, @Field("originId") originId: Int = -1): Call<JsonElement>
    /** 读取收藏网站。 */
    @GET("lg/collect/usertools/json") fun userTools(): Call<JsonElement>
    /** 新增收藏网站。 */
    @FormUrlEncoded @POST("lg/collect/addtool/json") fun addTool(@Field("name") name: String, @Field("link") link: String): Call<JsonElement>
    /** 编辑收藏网站。 */
    @FormUrlEncoded @POST("lg/collect/updatetool/json") fun updateTool(@Field("id") id: Int, @Field("name") name: String, @Field("link") link: String): Call<JsonElement>
    /** 删除收藏网站。 */
    @FormUrlEncoded @POST("lg/collect/deletetool/json") fun deleteTool(@Field("id") id: Int): Call<JsonElement>
    /** 全站搜索支持空格分隔多词。 */
    @FormUrlEncoded @POST("article/query/{page}/json") fun search(@Path("page") page: Int, @Field("k") keyword: String): Call<JsonElement>
    /** 新建待办，日期采用年月日格式。 */
    @FormUrlEncoded @POST("lg/todo/add/json") fun addTodo(@Field("title") title: String, @Field("content") content: String, @Field("date") date: String, @Field("type") type: Int, @Field("priority") priority: Int): Call<JsonElement>
    /** 更新待办所有可编辑字段。 */
    @FormUrlEncoded @POST("lg/todo/update/{id}/json") fun updateTodo(@Path("id") id: Int, @Field("title") title: String, @Field("content") content: String, @Field("date") date: String, @Field("status") status: Int, @Field("type") type: Int, @Field("priority") priority: Int): Call<JsonElement>
    /** 删除待办。 */
    @POST("lg/todo/delete/{id}/json") fun deleteTodo(@Path("id") id: Int): Call<JsonElement>
    /** 完成或恢复待办。 */
    @FormUrlEncoded @POST("lg/todo/done/{id}/json") fun doneTodo(@Path("id") id: Int, @Field("status") status: Int): Call<JsonElement>
    /** 待办分页从一开始，筛选条件为空时不发送。 */
    @GET("lg/todo/v2/list/{page}/json") fun todos(@Path("page") page: Int, @Query("status") status: Int? = null, @Query("type") type: Int? = null, @Query("priority") priority: Int? = null, @Query("orderby") order: Int = 4): Call<JsonElement>
    /** 读取公开积分排行。 */
    @GET("coin/rank/{page}/json") fun ranking(@Path("page") page: Int): Call<JsonElement>
    /** 读取自己的积分概况。 */
    @GET("lg/coin/userinfo/json") fun coinInfo(): Call<JsonElement>
    /** 读取积分明细。 */
    @GET("lg/coin/list/{page}/json") fun coins(@Path("page") page: Int): Call<JsonElement>
    /** 读取广场分享。 */
    @GET("user_article/list/{page}/json") fun square(@Path("page") page: Int): Call<JsonElement>
    /** 读取指定用户分享及积分概况。 */
    @GET("user/{id}/share_articles/{page}/json") fun shares(@Path("id") id: Int, @Path("page") page: Int): Call<JsonElement>
    /** 读取私密文章。 */
    @GET("user/lg/private_articles/{page}/json") fun privateArticles(@Path("page") page: Int): Call<JsonElement>
    /** 删除自己的分享。 */
    @POST("lg/user_article/delete/{id}/json") fun deleteShare(@Path("id") id: Int): Call<JsonElement>
    /** 发布分享文章。 */
    @FormUrlEncoded @POST("lg/user_article/add/json") fun addShare(@Field("title") title: String, @Field("link") link: String): Call<JsonElement>
    /** 读取问答。 */
    @GET("wenda/list/{page}/json") fun questions(@Path("page") page: Int): Call<JsonElement>
    /** 读取问答评论与嵌套回复。 */
    @GET("wenda/comments/{id}/json") fun comments(@Path("id") id: Int): Call<JsonElement>
    /** 读取当前用户与收藏编号。 */
    @GET("user/lg/userinfo/json") fun userInfo(): Call<JsonElement>
    /** 读取未读消息数。 */
    @GET("message/lg/count_unread/json") fun unreadCount(): Call<JsonElement>
    /** 访问未读列表后服务端会标记已读。 */
    @GET("message/lg/unread_list/{page}/json") fun unread(@Path("page") page: Int): Call<JsonElement>
    /** 读取已读消息。 */
    @GET("message/lg/readed_list/{page}/json") fun read(@Path("page") page: Int): Call<JsonElement>
    /** 读取公众号目录。 */
    @GET("wxarticle/chapters/json") fun wxChapters(): Call<JsonElement>
    /** 读取公众号文章并可在本号内搜索。 */
    @GET("wxarticle/list/{id}/{page}/json") fun wxArticles(@Path("id") id: Int, @Path("page") page: Int, @Query("k") keyword: String? = null): Call<JsonElement>
    /** 读取最新项目。 */
    @GET("article/listproject/{page}/json") fun latestProjects(@Path("page") page: Int): Call<JsonElement>
    /** 读取工具目录。 */
    @GET("tools/list/json") fun tools(): Call<JsonElement>
    /** 读取教程目录。 */
    @GET("chapter/547/sublist/json") fun tutorials(): Call<JsonElement>
    /** 读取鸿蒙三组内容。 */
    @GET("harmony/index/json") fun harmony(): Call<JsonElement>
    /** 读取热门问答。 */
    @GET("popular/wenda/json") fun popularQuestions(): Call<JsonElement>
    /** 读取热门专栏。 */
    @GET("popular/column/json") fun columns(): Call<JsonElement>
    /** 读取学习路线。 */
    @GET("popular/route/json") fun routes(): Call<JsonElement>
    /** 读取构件分类。 */
    @GET("maven_pom/package/json") fun mavenPackages(): Call<JsonElement>
    /** 查询构件与版本。 */
    @GET("maven_pom/search/json") fun mavenSearch(@Query("k") keyword: String): Call<JsonElement>
}
