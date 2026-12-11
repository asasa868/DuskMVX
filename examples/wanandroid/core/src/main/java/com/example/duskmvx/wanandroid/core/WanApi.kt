/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 官方接口挂起契约
 *
 * 界面与模型只依赖这一层；生产实现把 Retrofit 声明出的请求交给 `DuskNetwork` 发出，
 * 测试可以直接实现或代理本接口，不接触 HTTP、信封与客户端配置。
 */
package com.example.duskmvx.wanandroid.core

import kotlinx.serialization.json.JsonElement

/** 官方接口挂起契约。 */
interface WanApi {
    /** 对应 [WanEndpoints.get]。 */
    suspend fun get(path: String): JsonElement
    /** 对应 [WanEndpoints.articles]。 */
    suspend fun articles(page: Int, cid: Int? = null, author: String? = null, order: Int? = null): JsonElement
    /** 对应 [WanEndpoints.banners]。 */
    suspend fun banners(): JsonElement
    /** 对应 [WanEndpoints.friends]。 */
    suspend fun friends(): JsonElement
    /** 对应 [WanEndpoints.hotkeys]。 */
    suspend fun hotkeys(): JsonElement
    /** 对应 [WanEndpoints.top]。 */
    suspend fun top(): JsonElement
    /** 对应 [WanEndpoints.tree]。 */
    suspend fun tree(): JsonElement
    /** 对应 [WanEndpoints.navigation]。 */
    suspend fun navigation(): JsonElement
    /** 对应 [WanEndpoints.projectTree]。 */
    suspend fun projectTree(): JsonElement
    /** 对应 [WanEndpoints.projects]。 */
    suspend fun projects(page: Int, cid: Int): JsonElement
    /** 对应 [WanEndpoints.login]。 */
    suspend fun login(username: String, password: String): JsonElement
    /** 对应 [WanEndpoints.register]。 */
    suspend fun register(username: String, password: String, repeated: String): JsonElement
    /** 对应 [WanEndpoints.logout]。 */
    suspend fun logout(): JsonElement?
    /** 对应 [WanEndpoints.collections]。 */
    suspend fun collections(page: Int): JsonElement
    /** 对应 [WanEndpoints.collect]。 */
    suspend fun collect(id: Int): JsonElement?
    /** 对应 [WanEndpoints.addCollection]。 */
    suspend fun addCollection(title: String, author: String, link: String): JsonElement
    /** 对应 [WanEndpoints.updateCollection]。 */
    suspend fun updateCollection(id: Int, title: String, author: String, link: String): JsonElement?
    /** 对应 [WanEndpoints.uncollectOrigin]。 */
    suspend fun uncollectOrigin(id: Int): JsonElement?
    /** 对应 [WanEndpoints.uncollect]。 */
    suspend fun uncollect(id: Int, originId: Int = -1): JsonElement?
    /** 对应 [WanEndpoints.userTools]。 */
    suspend fun userTools(): JsonElement
    /** 对应 [WanEndpoints.addTool]。 */
    suspend fun addTool(name: String, link: String): JsonElement
    /** 对应 [WanEndpoints.updateTool]。 */
    suspend fun updateTool(id: Int, name: String, link: String): JsonElement
    /** 对应 [WanEndpoints.deleteTool]。 */
    suspend fun deleteTool(id: Int): JsonElement?
    /** 对应 [WanEndpoints.search]。 */
    suspend fun search(page: Int, keyword: String): JsonElement
    /** 对应 [WanEndpoints.addTodo]。 */
    suspend fun addTodo(title: String, content: String, date: String, type: Int, priority: Int): JsonElement
    /** 对应 [WanEndpoints.updateTodo]。 */
    suspend fun updateTodo(id: Int, title: String, content: String, date: String, status: Int, type: Int, priority: Int): JsonElement
    /** 对应 [WanEndpoints.deleteTodo]。 */
    suspend fun deleteTodo(id: Int): JsonElement?
    /** 对应 [WanEndpoints.doneTodo]。 */
    suspend fun doneTodo(id: Int, status: Int): JsonElement
    /** 对应 [WanEndpoints.todos]。 */
    suspend fun todos(page: Int, status: Int? = null, type: Int? = null, priority: Int? = null, order: Int = 4): JsonElement
    /** 对应 [WanEndpoints.ranking]。 */
    suspend fun ranking(page: Int): JsonElement
    /** 对应 [WanEndpoints.coinInfo]。 */
    suspend fun coinInfo(): JsonElement
    /** 对应 [WanEndpoints.coins]。 */
    suspend fun coins(page: Int): JsonElement
    /** 对应 [WanEndpoints.square]。 */
    suspend fun square(page: Int): JsonElement
    /** 对应 [WanEndpoints.shares]。 */
    suspend fun shares(id: Int, page: Int): JsonElement
    /** 对应 [WanEndpoints.privateArticles]。 */
    suspend fun privateArticles(page: Int): JsonElement
    /** 对应 [WanEndpoints.deleteShare]。 */
    suspend fun deleteShare(id: Int): JsonElement?
    /** 对应 [WanEndpoints.addShare]。 */
    suspend fun addShare(title: String, link: String): JsonElement?
    /** 对应 [WanEndpoints.questions]。 */
    suspend fun questions(page: Int): JsonElement
    /** 对应 [WanEndpoints.comments]。 */
    suspend fun comments(id: Int): JsonElement
    /** 对应 [WanEndpoints.userInfo]。 */
    suspend fun userInfo(): JsonElement
    /** 对应 [WanEndpoints.unreadCount]。 */
    suspend fun unreadCount(): JsonElement
    /** 对应 [WanEndpoints.unread]。 */
    suspend fun unread(page: Int): JsonElement
    /** 对应 [WanEndpoints.read]。 */
    suspend fun read(page: Int): JsonElement
    /** 对应 [WanEndpoints.wxChapters]。 */
    suspend fun wxChapters(): JsonElement
    /** 对应 [WanEndpoints.wxArticles]。 */
    suspend fun wxArticles(id: Int, page: Int, keyword: String? = null): JsonElement
    /** 对应 [WanEndpoints.latestProjects]。 */
    suspend fun latestProjects(page: Int): JsonElement
    /** 对应 [WanEndpoints.tools]。 */
    suspend fun tools(): JsonElement
    /** 对应 [WanEndpoints.tutorials]。 */
    suspend fun tutorials(): JsonElement
    /** 对应 [WanEndpoints.harmony]。 */
    suspend fun harmony(): JsonElement
    /** 对应 [WanEndpoints.popularQuestions]。 */
    suspend fun popularQuestions(): JsonElement
    /** 对应 [WanEndpoints.columns]。 */
    suspend fun columns(): JsonElement
    /** 对应 [WanEndpoints.routes]。 */
    suspend fun routes(): JsonElement
    /** 对应 [WanEndpoints.mavenPackages]。 */
    suspend fun mavenPackages(): JsonElement
    /** 对应 [WanEndpoints.mavenSearch]。 */
    suspend fun mavenSearch(keyword: String): JsonElement
}
