package com.example.duskmvx.migration

import com.example.main_compose.content.ContentListViewModel
import com.lzq.dawn.base.app.BaseApplicationLifecycle
import java.util.ServiceLoader

/** 包括压缩包启动在内，每次模型创建均实际调用语言桥并发现生成服务。 */
class BindingApplication : MigrationApplication() {
    override fun onModelCreated(model: ContentListViewModel) {
        JavaPageProbe.verify(model, model)
        val providers = ServiceLoader.load(BaseApplicationLifecycle::class.java).toList()
        check(providers.any { it.initForeground().singleOrNull()?.invoke() == "迁移消费者" }) { "服务发现未找到生成实现" }
    }
}
