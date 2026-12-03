pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        val candidateRepository = providers.gradleProperty("candidateRepository").orNull
        check(!providers.gradleProperty("candidateVersion").isPresent || candidateRepository != null) { "候选模式必须指定本地候选仓库" }
        if (candidateRepository != null) {
            check(file(candidateRepository).isDirectory) { "本地候选仓库不存在" }
            exclusiveContent {
                forRepository { maven { name = "isolatedCandidate"; url = uri(candidateRepository) } }
                filter { includeModule("io.github.asasa868", "Dusk") }
            }
        }
        exclusiveContent {
            forRepository { maven { name = "publicJitPack"; url = uri("https://jitpack.io") } }
            filter { includeModule("com.github.asasa868", "DuskMVX") }
        }
        google(); mavenCentral()
    }
}
rootProject.name = "DuskMVXPluginInitialization"
include(":app")
