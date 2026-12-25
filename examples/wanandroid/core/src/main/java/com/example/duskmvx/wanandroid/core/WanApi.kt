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

/** 生产和测试共用同一份挂起接口声明，避免重复维护方法签名和默认参数。 */
typealias WanApi = WanEndpoints
