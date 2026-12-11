/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 官方接口的网关实现
 *
 * 每个方法只做一件事：把声明式请求交给统一网关执行并返回业务数据；
 * 信封解析、业务码分类与失败语义全部由 `DuskHttpResult` 承担。
 */
package com.example.duskmvx.wanandroid.core

import kotlinx.serialization.json.JsonElement

/**
 * 基于统一网关的官方接口实现。
 *
 * @param gateway 统一请求网关。
 */
class WanEndpointApi(private val gateway: WanGateway) : WanApi {
    private val endpoints: WanEndpoints
        get() = gateway.endpoints

    override suspend fun get(path: String): JsonElement = gateway.required(endpoints.get(path))
    override suspend fun articles(page: Int, cid: Int?, author: String?, order: Int?): JsonElement = gateway.required(endpoints.articles(page, cid, author, order))
    override suspend fun banners(): JsonElement = gateway.required(endpoints.banners())
    override suspend fun friends(): JsonElement = gateway.required(endpoints.friends())
    override suspend fun hotkeys(): JsonElement = gateway.required(endpoints.hotkeys())
    override suspend fun top(): JsonElement = gateway.required(endpoints.top())
    override suspend fun tree(): JsonElement = gateway.required(endpoints.tree())
    override suspend fun navigation(): JsonElement = gateway.required(endpoints.navigation())
    override suspend fun projectTree(): JsonElement = gateway.required(endpoints.projectTree())
    override suspend fun projects(page: Int, cid: Int): JsonElement = gateway.required(endpoints.projects(page, cid))
    override suspend fun login(username: String, password: String): JsonElement = gateway.required(endpoints.login(username, password))
    override suspend fun register(username: String, password: String, repeated: String): JsonElement = gateway.required(endpoints.register(username, password, repeated))
    override suspend fun logout(): JsonElement? = gateway.optional(endpoints.logout())
    override suspend fun collections(page: Int): JsonElement = gateway.required(endpoints.collections(page))
    override suspend fun collect(id: Int): JsonElement? = gateway.optional(endpoints.collect(id))
    override suspend fun addCollection(title: String, author: String, link: String): JsonElement = gateway.required(endpoints.addCollection(title, author, link))
    override suspend fun updateCollection(id: Int, title: String, author: String, link: String): JsonElement? = gateway.optional(endpoints.updateCollection(id, title, author, link))
    override suspend fun uncollectOrigin(id: Int): JsonElement? = gateway.optional(endpoints.uncollectOrigin(id))
    override suspend fun uncollect(id: Int, originId: Int): JsonElement? = gateway.optional(endpoints.uncollect(id, originId))
    override suspend fun userTools(): JsonElement = gateway.required(endpoints.userTools())
    override suspend fun addTool(name: String, link: String): JsonElement = gateway.required(endpoints.addTool(name, link))
    override suspend fun updateTool(id: Int, name: String, link: String): JsonElement = gateway.required(endpoints.updateTool(id, name, link))
    override suspend fun deleteTool(id: Int): JsonElement? = gateway.optional(endpoints.deleteTool(id))
    override suspend fun search(page: Int, keyword: String): JsonElement = gateway.required(endpoints.search(page, keyword))
    override suspend fun addTodo(title: String, content: String, date: String, type: Int, priority: Int): JsonElement = gateway.required(endpoints.addTodo(title, content, date, type, priority))
    override suspend fun updateTodo(id: Int, title: String, content: String, date: String, status: Int, type: Int, priority: Int): JsonElement = gateway.required(endpoints.updateTodo(id, title, content, date, status, type, priority))
    override suspend fun deleteTodo(id: Int): JsonElement? = gateway.optional(endpoints.deleteTodo(id))
    override suspend fun doneTodo(id: Int, status: Int): JsonElement = gateway.required(endpoints.doneTodo(id, status))
    override suspend fun todos(page: Int, status: Int?, type: Int?, priority: Int?, order: Int): JsonElement = gateway.required(endpoints.todos(page, status, type, priority, order))
    override suspend fun ranking(page: Int): JsonElement = gateway.required(endpoints.ranking(page))
    override suspend fun coinInfo(): JsonElement = gateway.required(endpoints.coinInfo())
    override suspend fun coins(page: Int): JsonElement = gateway.required(endpoints.coins(page))
    override suspend fun square(page: Int): JsonElement = gateway.required(endpoints.square(page))
    override suspend fun shares(id: Int, page: Int): JsonElement = gateway.required(endpoints.shares(id, page))
    override suspend fun privateArticles(page: Int): JsonElement = gateway.required(endpoints.privateArticles(page))
    override suspend fun deleteShare(id: Int): JsonElement? = gateway.optional(endpoints.deleteShare(id))
    override suspend fun addShare(title: String, link: String): JsonElement? = gateway.optional(endpoints.addShare(title, link))
    override suspend fun questions(page: Int): JsonElement = gateway.required(endpoints.questions(page))
    override suspend fun comments(id: Int): JsonElement = gateway.required(endpoints.comments(id))
    override suspend fun userInfo(): JsonElement = gateway.required(endpoints.userInfo())
    override suspend fun unreadCount(): JsonElement = gateway.required(endpoints.unreadCount())
    override suspend fun unread(page: Int): JsonElement = gateway.required(endpoints.unread(page))
    override suspend fun read(page: Int): JsonElement = gateway.required(endpoints.read(page))
    override suspend fun wxChapters(): JsonElement = gateway.required(endpoints.wxChapters())
    override suspend fun wxArticles(id: Int, page: Int, keyword: String?): JsonElement = gateway.required(endpoints.wxArticles(id, page, keyword))
    override suspend fun latestProjects(page: Int): JsonElement = gateway.required(endpoints.latestProjects(page))
    override suspend fun tools(): JsonElement = gateway.required(endpoints.tools())
    override suspend fun tutorials(): JsonElement = gateway.required(endpoints.tutorials())
    override suspend fun harmony(): JsonElement = gateway.required(endpoints.harmony())
    override suspend fun popularQuestions(): JsonElement = gateway.required(endpoints.popularQuestions())
    override suspend fun columns(): JsonElement = gateway.required(endpoints.columns())
    override suspend fun routes(): JsonElement = gateway.required(endpoints.routes())
    override suspend fun mavenPackages(): JsonElement = gateway.required(endpoints.mavenPackages())
    override suspend fun mavenSearch(keyword: String): JsonElement = gateway.required(endpoints.mavenSearch(keyword))
}
