plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.ksp) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    id("androidx.room") version "2.8.5" apply false
    alias(libs.plugins.kotlin.jvm) apply false
}

// 根构建目录进入系统回收站而不是永久删除；回收不可用时任务失败并保留目录。
// 目录在配置阶段解析为普通文件对象再交给任务动作；动作只捕获局部值与静态类，
// 不引用脚本或 Project，否则配置缓存会拒绝序列化该任务。
tasks.register("clean") {
    val directory = rootProject.layout.buildDirectory.get().asFile
    description = "将根构建目录送入系统回收站"
    doLast { BuildRecycle.send(directory) }
}
