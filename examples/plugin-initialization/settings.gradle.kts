pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        val candidateRepository = providers.gradleProperty("candidateRepository").get()
        check(file(candidateRepository).isDirectory) { "必须指定本次独占的本地候选仓库" }
        exclusiveContent {
            forRepository { maven { name = "isolatedCandidate"; url = uri(candidateRepository) } }
            filter { includeModule("io.github.asasa868", "Dusk") }
        }
        google(); mavenCentral()
    }
}
rootProject.name = "DuskMVXPluginInitialization"
include(":app")
