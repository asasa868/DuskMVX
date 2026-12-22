/**
 * @projectName com.example.dusk.starter
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:06
 * @version 2.7.0
 * @description: 启动模板工程
 *
 * 仓库内默认联调源码，独立使用时按属性解析公开坐标。
 */
pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        exclusiveContent {
            forRepository { maven { url = uri("https://jitpack.io") } }
            filter {
                includeModule("com.github.asasa868.DuskMVX", "dusk")
                includeModule("com.github.asasa868.DuskMVX", "ui")
            }
        }
    }
}
rootProject.name = "DuskStarter"
include(":app")
// 2.10 起阅读业务不再进入 dusk-ui；仓库内模板直接复用暮光示例中的内部模块。
include(":ui-modules")
project(":ui-modules").projectDir = file("../wanandroid/ui-modules")
if (providers.gradleProperty("duskVersion").orNull.isNullOrBlank()) {
    includeBuild("../..") {
        dependencySubstitution {
            substitute(module("io.github.asasa868:Dusk")).using(project(":dusk"))
            substitute(module("io.github.asasa868:Dusk-ui")).using(project(":dusk-ui"))
        }
    }
}
