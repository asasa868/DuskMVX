/**
 * @projectName DuskMVX.consumer-ui-studio
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 12:20"
 * @version 2.11.0
 * @description 设计令牌与主题预览工作台的独立工程设置
 *
 * 仅通过复合构建替换当前工作树的 dusk-ui，不解析已发布版本或示例内部模块。
 */
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "DuskConsumerUiStudio"

// 只替换当前仓库的 dusk-ui；它通过 api(project(":dusk")) 传递当前工作树的主库。
includeBuild("../../..") {
    dependencySubstitution {
        substitute(module("io.github.asasa868:Dusk-ui")).using(project(":dusk-ui"))
    }
}
