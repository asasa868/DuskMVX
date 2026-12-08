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
