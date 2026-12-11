// 2.0 外部消费夹具：只从单一坐标解析 DuskMVX，不使用复合构建或处理器分类器。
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
        // Dusk 单坐标只允许来自本地演练仓库或显式指定的候选仓库，防止被其他仓库的同名模块掩盖。
        exclusiveContent {
            forRepository {
                val repository = providers.gradleProperty("duskRepository").orNull
                if (repository.isNullOrBlank()) {
                    mavenLocal()
                } else {
                    maven { url = uri(repository) }
                }
            }
            filter { includeModule("com.github.asasa868", "DuskMVX") }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "DuskConsumer20"
