pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        val candidateRepository = providers.gradleProperty("candidateRepository").orNull
        if (candidateRepository != null) {
            exclusiveContent {
                forRepository { maven { name = "candidate"; url = uri(candidateRepository) } }
                filter { includeModule("io.github.asasa868", "Dusk") }
            }
        }
        google(); mavenCentral(); maven("https://jitpack.io")
    }
}
rootProject.name = "DuskMVXGradualIntegration"
include(":app")
