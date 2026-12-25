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

/** 直接委托给网关装配的强类型接口，保留原有注入入口。 */
class WanEndpointApi(gateway: WanGateway) : WanApi by gateway.endpoints
