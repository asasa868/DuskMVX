/**
 * @projectName DuskMVX.consumer-runtime-observe
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 10:50
 * @version 2.11.0
 * @description 运行观测独立消费宿主设置
 *
 * 只替换当前工作树主库，不消费界面库或示例。
 */
pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "DuskRuntimeObserveConsumer"
includeBuild("../../..") {
    dependencySubstitution {
        substitute(module("io.github.asasa868:Dusk")).using(project(":dusk"))
    }
}
