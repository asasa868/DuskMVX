pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal(); maven { setUrl("https://jitpack.io") } } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google(); mavenCentral()
        exclusiveContent {
            forRepository { maven { name = "duskPublished"; url = uri("https://jitpack.io") } }
            filter {
                // 2.5 起 JitPack 多模块仓库把主库与 UI 发布成模块坐标，仓库级坐标只剩聚合 POM。
                includeModule("com.github.asasa868", "DuskMVX")
                includeModule("com.github.asasa868.DuskMVX", "dusk")
                includeModule("com.github.asasa868.DuskMVX", "ui")
            }
        }
    }
}
rootProject.name = "DuskWanAndroid"
include(":app", ":core", ":benchmark", ":hilt-demo", ":recipes")

// 2.0 依赖切换点：与 gradle.properties 的 duskPublicCoordinate 配套。
// 留空 -> 用仓库内 :dusk 复合构建；填写公开坐标 -> 直接解析公开归档，不再挂复合构建。
val duskPublicCoordinate = providers.gradleProperty("duskPublicCoordinate").orNull.orEmpty()
if (duskPublicCoordinate.isBlank()) {
    val localCoordinate = providers.gradleProperty("duskLocalCoordinate").get()
    includeBuild("../..") {
        dependencySubstitution {
            substitute(module(localCoordinate)).using(project(":dusk"))
        }
    }
}
