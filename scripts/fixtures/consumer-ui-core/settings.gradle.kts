/**
 * @projectName DuskMVX.consumer-ui-core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 14:20
 * @version 2.10.0
 * @description: 非阅读 UI 核心消费夹具的独立工程设置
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

rootProject.name = "DuskConsumerUiCore"

// 只替换当前仓库的 dusk-ui；它通过 api(project(":dusk")) 传递当前工作树的主库。
includeBuild("../../..") {
    dependencySubstitution {
        substitute(module("io.github.asasa868:Dusk-ui")).using(project(":dusk-ui"))
    }
}
