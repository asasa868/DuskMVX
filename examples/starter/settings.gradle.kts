/**
 * @projectName com.example.dusk.starter
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:06
 * @version 2.7.0
 * @description: 启动模板工程
 *
 * 模板自带业务模块副本；仓库内默认联调源码，独立使用时按属性解析公开坐标。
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
// 模板自带阅读业务模块副本，复制模板目录即可独立构建，不依赖示例目录。
include(":ui-modules")
if (providers.gradleProperty("duskVersion").orNull.isNullOrBlank()) {
    includeBuild("../..") {
        dependencySubstitution {
            substitute(module("io.github.asasa868:Dusk")).using(project(":dusk"))
            substitute(module("io.github.asasa868:Dusk-ui")).using(project(":dusk-ui"))
        }
    }
}
