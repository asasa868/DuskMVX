pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google(); mavenCentral()
        exclusiveContent {
            forRepository { maven { name = "dawnPublished"; url = uri("https://jitpack.io") } }
            filter { includeModule("com.github.asasa868", "DuskMVX") }
        }
    }
}
rootProject.name = "DuskWanAndroid"
include(":app", ":core", ":usage")
if (providers.gradleProperty("duskLocalDev").orNull == "true") {
    // 1.6.0 开发期临时复合构建开关，仅显式传参启用，不作为默认路径，1.6.0 发布后移除。
    includeBuild("../..") {
        dependencySubstitution {
            substitute(module("io.github.asasa868:dusk-local-dawn")).using(project(":dawn"))
            substitute(module("io.github.asasa868:dusk-local-ksp")).using(project(":auto-service-ksp"))
        }
    }
}
