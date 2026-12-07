pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        providers.gradleProperty("candidateRepository").orNull?.let { repository ->
            exclusiveContent {
                forRepository { maven { url = uri(repository) } }
                filter { includeModule("io.github.asasa868", "Dusk") }
            }
        }
        google(); mavenCentral(); maven("https://jitpack.io")
    }
    versionCatalogs { create("libs") { from(files("../../gradle/libs.versions.toml")) } }
}
rootProject.name = "DuskComposeMigrationConsumers"
include(":business", ":compose", ":viewbinding")
